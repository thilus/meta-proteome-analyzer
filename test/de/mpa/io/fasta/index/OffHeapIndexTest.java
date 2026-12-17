package de.mpa.io.fasta.index;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.util.HashSet;
import java.util.NavigableSet;
import java.util.Set;
import java.util.SortedSet;

import org.mapdb.DB;
import org.mapdb.DBMaker;
import org.mapdb.Serializer;
import org.mapdb.serializer.SerializerArrayTuple;

import junit.framework.TestCase;

public class OffHeapIndexTest extends TestCase {
	
	private File fastaFile;
	private OffHeapIndex index;
	
	@Override
	protected void setUp() throws IOException {
		fastaFile = File.createTempFile("offheap", ".fasta");
		try (FileWriter writer = new FileWriter(fastaFile)) {
			writer.write(">sp|P00001|ONE_TEST One OS=Test species OX=1\n");
			writer.write("MAAAAAAKPAAAAAAAKGGGGGGGGR\n");
			writer.write(">sp|P00002|TWO_TEST Two OS=Test species OX=1\n");
			writer.write("MCCCCCCCCCCKGGGGGGGGR\n");
		}
	}
	
	@Override
	protected void tearDown() {
		if (index != null) {
			index.close();
		}
		fastaFile.delete();
		new File(fastaFile.getAbsolutePath() + ".db").delete();
	}
	
	private Set<String> accessionsOf(String peptide) {
		SortedSet<Object[]> subSet = index.getPeptideIndex().subSet(new Object[]{peptide}, new Object[]{peptide, null});
		Set<String> accessions = new HashSet<String>();
		for (Object[] entry : subSet) {
			accessions.add((String) entry[1]);
		}
		return accessions;
	}
	
	public void testProteinsAreIndexed() throws IOException {
		index = new OffHeapIndex(fastaFile, 0);
		assertEquals(2, index.getNumberOfIndexedProteins());
		assertEquals(1, accessionsOf("MAAAAAAKPAAAAAAAK").size());
		assertEquals(2, accessionsOf("GGGGGGGGR").size());
	}
	
	public void testNoCleavageBeforeProline() throws IOException {
		index = new OffHeapIndex(fastaFile, 0);
		assertTrue(accessionsOf("MAAAAAAK").isEmpty());
	}
	
	public void testMergesMultipleSpilledRunsAndReopens() throws IOException {
		index = new OffHeapIndex(fastaFile, 0, 1);
		
		assertEquals(2, index.getNumberOfIndexedProteins());
		assertEquals(1, accessionsOf("MAAAAAAKPAAAAAAAK").size());
		assertEquals(2, accessionsOf("GGGGGGGGR").size());
		File[] leftovers = fastaFile.getAbsoluteFile().getParentFile().listFiles(new java.io.FilenameFilter() {
			@Override
			public boolean accept(File dir, String name) {
				return name.startsWith("peptide-run") && name.endsWith(".tmp");
			}
		});
		assertEquals(0, leftovers.length);
		
		index.close();
		index = new OffHeapIndex(fastaFile, 0);
		assertEquals(0, index.getNumberOfIndexedProteins());
		assertEquals(2, accessionsOf("GGGGGGGGR").size());
	}
	
	public void testIndexWithoutPeptidesInRange() throws IOException {
		try (FileWriter writer = new FileWriter(fastaFile)) {
			writer.write(">sp|P00003|SHORT_TEST Short OS=Test species OX=1\n");
			writer.write("MAK\n");
		}
		index = new OffHeapIndex(fastaFile, 0);
		assertEquals(1, index.getNumberOfIndexedProteins());
		assertTrue(index.getPeptideIndex().isEmpty());
	}
	
	public void testOpensLegacyTreeSetIndex() throws IOException {
		File dbFile = new File(fastaFile.getAbsolutePath() + ".db");
		DB db = DBMaker.fileDB(dbFile).make();
		NavigableSet<Object[]> legacy = db.treeSet("peptideToProteins")
				.serializer(new SerializerArrayTuple(Serializer.STRING, Serializer.STRING)).create();
		legacy.add(new Object[]{"LEGACYPEPTIDE", "P00009"});
		db.commit();
		db.close();
		
		index = new OffHeapIndex(fastaFile, 0);
		assertEquals(1, accessionsOf("LEGACYPEPTIDE").size());
		assertTrue(accessionsOf("GGGGGGGGR").isEmpty());
	}
}
