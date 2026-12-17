package de.mpa.io.fasta;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import org.apache.log4j.Logger;

import com.compomics.util.protein.Header;
import com.compomics.util.protein.Protein;

import gnu.trove.map.TObjectLongMap;
import gnu.trove.map.hash.TObjectLongHashMap;
import uk.ac.ebi.kraken.interfaces.uniprot.ProteinDescription;
import uk.ac.ebi.kraken.interfaces.uniprot.UniProtEntry;
import uk.ac.ebi.kraken.interfaces.uniprot.UniProtEntryType;
import uk.ac.ebi.kraken.interfaces.uniprot.description.FieldType;
import uk.ac.ebi.kraken.interfaces.uniprot.description.Name;
import uk.ac.ebi.uniprot.dataservice.client.Client;
import uk.ac.ebi.uniprot.dataservice.client.ServiceFactory;
import uk.ac.ebi.uniprot.dataservice.client.exception.ServiceException;
import uk.ac.ebi.uniprot.dataservice.client.uniprot.UniProtService;

/**
 * Singleton class providing FASTA read/write capabilities via random access
 * file. 
 * Important: The main method is used for the indexfasta.jar executable.
 * 
 * @author Thilo Muth
 */
public class FastaLoader {
	
	/**
	 * The accession-to-position map.
	 */
	private TObjectLongMap<String> acc2pos;
	
	/**
	 * The random access file instance.
	 */
	private RandomAccessFile raf;

	/**
	 * The FASTA file instance.
	 */
	private File file;
	
	/**
	 * The index file.
	 */
	private File indexFile;
	
	/**
	 * Flag variable to state whether the index file has been changed.
	 */
	private boolean hasChanged;
	
	/**
	 * Singleton object instance of the FastaLoader class.
	 */
	private static FastaLoader instance;

	private Logger log;

	/**
	 * Private constructor as FastaLoader is a singleton object.
	 */
	private FastaLoader() {
		log = Logger.getLogger(getClass());
	}

	/**
	 * Returns the singleton object of the FastaLoader.
	 * 
	 * @return FastaLoader object instance.
	 */
	public static FastaLoader getInstance() {
		// Lazy instantation
		if (instance == null) {
			instance = new FastaLoader();
		}
		return instance;
	}

	
	/**
	 * Returns a protein object queried by the UniProt webservice (if no indexed FASTA is available.
	 * @param accession Protein accession.
	 * @return Protein object containing header + sequence.
	 * @throws ServiceException 
	 */
	public Protein getProteinFromWebService(String accession) throws ServiceException {
	    ServiceFactory serviceFactoryInstance = Client.getServiceFactoryInstance();

	    // UniProtService
	    UniProtService uniprotService = serviceFactoryInstance.getUniProtQueryService();
	    uniprotService.start();
		
		// Retrieve UniProt entry by its accession number
		UniProtEntry entry = (UniProtEntry) uniprotService.getEntry(accession);
		String header = ">";
		if(entry.getType() == UniProtEntryType.TREMBL) {
			header += "tr|";
		} else if(entry.getType() == UniProtEntryType.SWISSPROT) {
			header += "sw|";
		}
		header += accession + "|";
		
		header += getProteinName(entry.getProteinDescription());
		String sequence = entry.getSequence().getValue();
		return new Protein(header, sequence);
	}
	
	/**
	 * Returns the protein name(s) as formatted string
	 * @param desc ProteinDescription object.
	 * @return Protein name(s) as formatted string.
	 */
	public String getProteinName(ProteinDescription desc) {
		Name name = null;
		
		if (desc.hasRecommendedName()) {
			name = desc.getRecommendedName();
		} else if (desc.hasAlternativeNames()) {
			name = desc.getAlternativeNames().get(0);
		} else if (desc.hasSubNames()) {
			name = desc.getSubNames().get(0);
		}
		return (name == null) ? "unknown" : name.getFieldsByType(FieldType.FULL).get(0).getValue();
	}
	
	/**
	 * Returns a specific protein from the FASTA file.
	 * 
	 * @param id The protein identifier. May be the UniProt identifier or accession number.
	 * @return The Protein object.
	 * @throws IOException 
	 * @throws ServiceException 
	 */
	public Protein getProteinFromFasta(String id) throws IOException {
		// No mapping provided.
		if (acc2pos == null) {
			// No index file given.
			if ((indexFile == null) || (file == null)) {
				try {
					return getProteinFromWebService(id);
				} catch (ServiceException e) {
					e.printStackTrace();
				}
			} else {
				try {
					readIndexFile();
				} catch (ClassNotFoundException e) {
					e.printStackTrace();
					return null;
				}
			}
		}
		//  
		Long pos = acc2pos.get(id);
		if (pos == null || !acc2pos.containsKey(id))  {
			log.error("Provided string does not match any protein entry: " + id);
			throw new IOException("Provided string does not match any protein entry: " + id);
		}
		
		if (raf == null) {
			raf = new RandomAccessFile(file, "r");
		}

		raf.seek(pos);
		String line = "";
		String sequence = "";

		String header = "";
		while ((line = raf.readLine()) != null) {
			line = line.trim();
			if (line.startsWith(">")) {
				if (!sequence.equals("")) {
					break;
				}
				header = line;
			} else {
				sequence += line;
			}
		}
		return new Protein(header, sequence);
	}
	
	/**
	 * Writes the FASTA index file to the disk.
	 * @throws FileNotFoundException
	 * @throws IOException
	 * @throws ClassNotFoundException 
	 */
	public void writeIndexFile() throws FileNotFoundException, IOException, ClassNotFoundException {
		indexFile = new File(file.getAbsolutePath() + ".fb");
		
		if (indexFile.exists()) {
			FileInputStream fis = new FileInputStream(indexFile);
			ObjectInputStream ois = new ObjectInputStream(fis);
			@SuppressWarnings("unchecked")
			TObjectLongHashMap<String> tempMap = (TObjectLongHashMap<String>) ois.readObject();
			fis.close();
			ois.close();
			
			// Add entries of old map
			acc2pos.putAll(tempMap);
			tempMap.clear();
		}		
		ObjectOutputStream oos = new ObjectOutputStream(new FileOutputStream(indexFile));
		oos.writeObject(acc2pos);
		oos.flush();
		oos.close();
		acc2pos.clear();
	}
	
	/**
	 * Read the FASTA index file and stores its contents to memory.
	 * @throws IOException
	 * @throws ClassNotFoundException
	 */
	@SuppressWarnings("unchecked")
	public void readIndexFile() throws IOException, ClassNotFoundException {
		if (hasChanged) {
			FileInputStream fis = new FileInputStream(indexFile);
			ObjectInputStream ois = new ObjectInputStream(fis);
			
			acc2pos = (TObjectLongHashMap<String>) ois.readObject();
			fis.close();
			ois.close();
		}
	
	}

	/**
	 * Loads the FASTA file by random access and maps accessions of found 
	 * protein blocks to their respective byte positions in the file.
	 * 
	 * @param file The FASTA file.
	 * @throws FileNotFoundException
	 *             when the file could not be found.
	 */
	public void loadFastaFile() throws FileNotFoundException {
		try {
			// Initialize index maps
			acc2pos = new TObjectLongHashMap<String>();
			int count = 0;
			// Iterate over buffered bytes to retain exact offsets for random access.
			long lineStart = 0L;
			long position = 0L;
			int lineLength = 0;
			boolean previousWasCarriageReturn = false;
			byte[] lineBuffer = new byte[8192];
			try (BufferedInputStream input = new BufferedInputStream(new FileInputStream(file))) {
				int value;
				while ((value = input.read()) != -1) {
					position++;
					if (value == '\n') {
						if (!previousWasCarriageReturn) {
							count = indexFastaHeader(lineBuffer, lineLength, lineStart, count);
						}
						lineLength = 0;
						lineStart = position;
						previousWasCarriageReturn = false;
					} else if (value == '\r') {
						count = indexFastaHeader(lineBuffer, lineLength, lineStart, count);
						lineLength = 0;
						lineStart = position;
						previousWasCarriageReturn = true;
					} else {
						previousWasCarriageReturn = false;
						if (lineLength == lineBuffer.length) {
							lineBuffer = Arrays.copyOf(lineBuffer, lineBuffer.length * 2);
						}
						lineBuffer[lineLength++] = (byte) value;
					}
				}
				if (lineLength > 0) {
					count = indexFastaHeader(lineBuffer, lineLength, lineStart, count);
				}
			}
			raf = null;
			hasChanged = true;
		} catch (IOException e) {
			e.printStackTrace();
		} catch (ClassNotFoundException e) {
			e.printStackTrace();
		} 
		
	}

	private int indexFastaHeader(byte[] line, int length, long position, int count)
			throws IOException, ClassNotFoundException {
		if (length == 0 || line[0] != '>') {
			return count;
		}

		String headerLine = new String(line, 0, length, StandardCharsets.ISO_8859_1);
		Header header = Header.parseFromFASTA(headerLine);
		acc2pos.put(header.getAccession(), position);
		count++;
		if (count % 1000 == 0) {
			de.mpa.client.Client client = de.mpa.client.Client.getInstance();
			if (client != null) {
				client.firePropertyChange("new message", null, count + " PROTEIN SEQUENCES INDEXED...");
			}
		}
		if (count % 1000000 == 0) {
			writeIndexFile();
		}
		return count;
	}

	/**
	 * Returns the accession-to-position index map.
	 * @return indexMap The index map. 
	 */
	public TObjectLongMap<String> getIndexMap() {
		return acc2pos;
	}

	/**
	 * Sets the FASTA file.
	 * @param file The FASTA file
	 */
	public void setFastaFile(File file) {
		this.file = file;
		// reset map on change of FASTA file
		this.acc2pos = null;
	}
	
	
	/**
	 * Returns the current index file instance.
	 * @return indexFile
	 */
	public File getIndexFile() {
		return indexFile;
	}
	
	/**
	 * Sets the current index file instance.
	 * @param indexFile The current index file.
	 */
	public void setIndexFile(File indexFile) {
		// Compare two file paths
		if (!indexFile.equals(this.indexFile)) {
			this.indexFile = indexFile;
			hasChanged = true;
			
			// reset map on change of index file
			this.acc2pos = null;
		}
	}
	
	/**
	 * Returns the number of protein entries in the FASTA database. 
	 * @return Number of protein entries in the database
	 */
	public int getNumberOfEntries() {
		return acc2pos.size();
	}

	/**
	 * Utility method to load a specified FASTA file by hand.
	 * 
	 * @param args String argument containing the path pointing to a FASTA file.
	 */
	public static void main(String[] args) {
		if (args.length < 1) {
			System.err.println("No file provided.");
		} else {
			File file = new File(args[0]);
			FastaLoader fastaLoader = FastaLoader.getInstance();
			fastaLoader.setFastaFile(file);
			try {
				System.out.print("Loading file... ");
				fastaLoader.loadFastaFile();
				System.out.print(" done.\nWriting final output... ");
				fastaLoader.writeIndexFile();
				System.out.println("done.");
			} catch (Exception e) {
				System.err.println("aborted.");
				e.printStackTrace();
			}
		}
	}
}
