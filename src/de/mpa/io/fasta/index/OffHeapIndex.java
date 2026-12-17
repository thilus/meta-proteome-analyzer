package de.mpa.io.fasta.index;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.Closeable;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.NavigableSet;
import java.util.PriorityQueue;

import org.mapdb.BTreeMap;
import org.mapdb.DB;
import org.mapdb.DBException;
import org.mapdb.DBMaker;
import org.mapdb.Serializer;
import org.mapdb.serializer.SerializerArrayTuple;

import com.compomics.util.protein.Header;

import de.mpa.client.Client;

/**
 * The OffHeapIndex constructs a file-based mapping database and stores
 * peptide string entries together with its respective protein accessions. 
 * 
 * @author Thilo Muth
 *
 */
public class OffHeapIndex extends StandardIndex implements DatabaseIndex {
	
	/**
	 * Default number of buffered peptide entries which triggers a sorted spill to a temporary run file.
	 */
	private static final int DEFAULT_FLUSH_THRESHOLD = 500000;
	
	/**
	 * Name of the peptide-to-proteins collection inside the database.
	 */
	private static final String PEPTIDE_INDEX_NAME = "peptideToProteins";
	
	/**
	 * Number of buffered peptide entries which triggers a sorted spill to a temporary run file.
	 */
	private final int flushThreshold;
	
	/**
	 * Sorted temporary files holding the spilled peptide entries.
	 */
	private final List<File> peptideRuns = new ArrayList<File>();
	
	/**
	 * Orders (key, accession) entries the same way the B-tree does.
	 */
	private static final Comparator<Object[]> ENTRY_COMPARATOR = new Comparator<Object[]>() {
		@Override
		public int compare(Object[] a, Object[] b) {
			int result = compareNullSafe(a[0], b[0]);
			return (result != 0) ? result : compareNullSafe(a[1], b[1]);
		}
	};
	
	/**
	 * The DB instance.
	 */
	private DB mapDb;
	
	/**
	 * The peptide string index is based on lock-free concurrent B-Linked-Tree.
	 */
	private NavigableSet<Object[]> peptideIndex;
	
	/**
	 * The species index maps from species to protein accessions. 
	 */
	private NavigableSet<Object[]> speciesIndex;
	
	/**
	 * Constructs an off-heap index on the basis of peptide strings mapping to sets of protein accessions.
	 * 
 	 * @param fastaFile 		the FASTA database file
	 * @param nMissedCleavages 	the number of missed cleavages
	 * @throws IOException
	 */
	public OffHeapIndex(File fastaFile, int missedCleavages) throws IOException {
		this(fastaFile, missedCleavages, DEFAULT_FLUSH_THRESHOLD);
	}
	
	OffHeapIndex(File fastaFile, int missedCleavages, int flushThreshold) throws IOException {
		super(fastaFile, missedCleavages);
		this.flushThreshold = flushThreshold;
		this.setupDatabase();
	}
	
	/**
	 * This method contructs the file-based database, which holds peptide strings as keys and a string array of proteins accessions as values. 
	 * @throws IOException 
	 */
	private void setupDatabase() throws IOException {
		File file = new File(fastaFile.getAbsolutePath() + ".db");
		mapDb = DBMaker.fileDB(file)
				.fileMmapEnable()
				.allocateStartSize(16L * 1024 * 1024)
				.allocateIncrement(16L * 1024 * 1024)
				.closeOnJvmShutdown()
				.make();
		
		speciesIndex = mapDb.treeSet("speciesToProteins").serializer(newTupleSerializer()).createOrOpen();
		
		// The peptide index is only registered once it is completely built, so an interrupted build is redone.
		if (mapDb.exists(PEPTIDE_INDEX_NAME)) {
			peptideIndex = openPeptideIndex();
		} else {
			generateIndex();
			mapDb.commit();
		}
	}
	
	private static SerializerArrayTuple newTupleSerializer() {
		return new SerializerArrayTuple(Serializer.STRING, Serializer.STRING);
	}
	
	/**
	 * Opens an existing peptide index, which is either a bulk-loaded map or a legacy tree set.
	 */
	private NavigableSet<Object[]> openPeptideIndex() {
		try {
			BTreeMap<Object[], Boolean> map = mapDb.treeMap(PEPTIDE_INDEX_NAME)
					.keySerializer(newTupleSerializer())
					.valueSerializer(Serializer.BOOLEAN)
					.open();
			return map.navigableKeySet();
		} catch (DBException.WrongConfiguration e) {
			return mapDb.treeSet(PEPTIDE_INDEX_NAME).serializer(newTupleSerializer()).open();
		}
	}
	
	/**
	 * Indexes the FASTA file by retrieving every entry and creating an off-heap collection (using MapDB) of tags mapping to protein accessions.
	 * @throws IOException 
	 */
	public void generateIndex() throws IOException {
		List<Object[]> peptideBuffer = new ArrayList<Object[]>();
		List<Object[]> speciesBuffer = new ArrayList<Object[]>();
		int count = 0;
		try {
			try (BufferedReader reader = new BufferedReader(new FileReader(fastaFile))) {
				String nextLine = null;
				String header = null;
				StringBuilder builder = new StringBuilder();
				while ((nextLine = reader.readLine()) != null) {
					if (!nextLine.isEmpty() && nextLine.charAt(0) == '>') {
						if (header != null) {
							digestProtein(header, builder.toString(), peptideBuffer, speciesBuffer);
							count++;
							if (count % 1000 == 0) {
								System.out.println(count + " proteins digested.");
								if (Client.getInstance() != null)
									Client.getInstance().firePropertyChange("new message", null, count + " PROTEINS DIGESTED FOR PEPTIDE INDEX...");
							}
							if (peptideBuffer.size() >= flushThreshold) {
								flush(peptideBuffer, speciesBuffer);
							}
							builder.setLength(0);
						}
						header = nextLine.trim();
					} else {
						builder.append(nextLine.trim());
					}
				}
				if (header != null) {
					digestProtein(header, builder.toString(), peptideBuffer, speciesBuffer);
				}
			}
			flush(peptideBuffer, speciesBuffer);
			peptideIndex = mergeRunsIntoIndex();
		} finally {
			for (File run : peptideRuns) {
				run.delete();
			}
			peptideRuns.clear();
		}
	}
	
	/**
	 * Digests a protein and collects its peptide and species entries in the given buffers.
	 * @param header	Protein	header
	 * @param sequence	Protein	sequence
	 * @param peptideBuffer	Buffer for (peptide, accession) entries
	 * @param speciesBuffer	Buffer for (species, accession) entries
	 */
	private void digestProtein(String header, String sequence, List<Object[]> peptideBuffer, List<Object[]> speciesBuffer) {
		Header parsedHeader = Header.parseFromFASTA(header);
		String accession = parsedHeader.getAccession();
		String species = parsedHeader.getTaxonomy();
		for (String peptideSequence : performTrypticCleavage(sequence, 6, 40)) {
			peptideBuffer.add(new Object[]{peptideSequence, accession});
		}
		speciesBuffer.add(new Object[]{species, accession});
		nProteins++;
	}
	
	/**
	 * Spills the buffered peptide entries to a sorted temporary run file, writes the species entries
	 * to the index in sorted order and clears the buffers.
	 * @param peptideBuffer	Buffer for (peptide, accession) entries
	 * @param speciesBuffer	Buffer for (species, accession) entries
	 */
	private void flush(List<Object[]> peptideBuffer, List<Object[]> speciesBuffer) throws IOException {
		if (Client.getInstance() != null)
			Client.getInstance().firePropertyChange("new message", null, "SORTING " + peptideBuffer.size() + " PEPTIDES FOR PEPTIDE INDEX...");
		writeRun(peptideBuffer);
		insertSorted(speciesIndex, speciesBuffer);
	}
	
	private void writeRun(List<Object[]> buffer) throws IOException {
		if (buffer.isEmpty()) {
			return;
		}
		Collections.sort(buffer, ENTRY_COMPARATOR);
		File run = File.createTempFile("peptide-run", ".tmp", fastaFile.getAbsoluteFile().getParentFile());
		peptideRuns.add(run);
		try (BufferedWriter writer = new BufferedWriter(
				new OutputStreamWriter(new FileOutputStream(run), StandardCharsets.UTF_8), 1 << 16)) {
			Object[] previous = null;
			for (Object[] entry : buffer) {
				if (previous == null || ENTRY_COMPARATOR.compare(previous, entry) != 0) {
					writer.write((String) entry[0]);
					writer.write('\t');
					writer.write(entry[1] == null ? "" : (String) entry[1]);
					writer.write('\n');
				}
				previous = entry;
			}
		}
		buffer.clear();
	}
	
	/**
	 * Merges the sorted run files into the peptide index using MapDB's bulk loader,
	 * which is far faster than inserting entries one by one.
	 */
	private NavigableSet<Object[]> mergeRunsIntoIndex() throws IOException {
		if (Client.getInstance() != null)
			Client.getInstance().firePropertyChange("new message", null, "WRITING PEPTIDE INDEX...");
		DB.TreeMapSink<Object[], Boolean> sink = mapDb.treeMap(PEPTIDE_INDEX_NAME)
				.keySerializer(newTupleSerializer())
				.valueSerializer(Serializer.BOOLEAN)
				.createFromSink();
		
		List<RunReader> readers = new ArrayList<RunReader>();
		try {
			PriorityQueue<RunReader> queue = new PriorityQueue<RunReader>(Math.max(1, peptideRuns.size()), new Comparator<RunReader>() {
				@Override
				public int compare(RunReader a, RunReader b) {
					int result = a.peptide.compareTo(b.peptide);
					return (result != 0) ? result : a.accession.compareTo(b.accession);
				}
			});
			for (File run : peptideRuns) {
				RunReader reader = new RunReader(run);
				readers.add(reader);
				if (reader.advance()) {
					queue.add(reader);
				}
			}
			
			String lastPeptide = null;
			String lastAccession = null;
			while (!queue.isEmpty()) {
				RunReader reader = queue.poll();
				if (!reader.peptide.equals(lastPeptide) || !reader.accession.equals(lastAccession)) {
					lastPeptide = reader.peptide;
					lastAccession = reader.accession;
					sink.put(new Object[]{lastPeptide, lastAccession}, Boolean.TRUE);
				}
				if (reader.advance()) {
					queue.add(reader);
				}
			}
		} finally {
			for (RunReader reader : readers) {
				reader.close();
			}
		}
		return sink.create().navigableKeySet();
	}
	
	/**
	 * Reads the (peptide, accession) lines of one sorted run file.
	 */
	private static final class RunReader implements Closeable {
		private final BufferedReader reader;
		private String peptide;
		private String accession;
		
		RunReader(File run) throws IOException {
			reader = new BufferedReader(new InputStreamReader(new FileInputStream(run), StandardCharsets.UTF_8), 1 << 16);
		}
		
		boolean advance() throws IOException {
			String line = reader.readLine();
			if (line == null) {
				return false;
			}
			int tab = line.indexOf('\t');
			peptide = line.substring(0, tab);
			accession = line.substring(tab + 1);
			return true;
		}
		
		@Override
		public void close() throws IOException {
			reader.close();
		}
	}
	
	private static void insertSorted(NavigableSet<Object[]> index, List<Object[]> buffer) {
		Collections.sort(buffer, ENTRY_COMPARATOR);
		Object[] previous = null;
		for (Object[] entry : buffer) {
			if (previous == null || ENTRY_COMPARATOR.compare(previous, entry) != 0) {
				index.add(entry);
			}
			previous = entry;
		}
		buffer.clear();
	}
	
	private static int compareNullSafe(Object a, Object b) {
		if (a == null) return (b == null) ? 0 : -1;
		if (b == null) return 1;
		return ((String) a).compareTo((String) b);
	}
	
	
	/**
	 * Returns the peptide-to-proteins index (based on a multi map). 
	 * @return The peptide index
	 */
	public NavigableSet<Object[]> getPeptideIndex() {
		return peptideIndex;
	}
	
	/**
	 * Returns the protein-to-species index (based on a tree map). 
	 * @return The species index
	 */
	public NavigableSet<Object[]> getSpeciesIndex() {
		return speciesIndex;
	}
	
	public void close() {
		mapDb.close();
	}
}
