package de.mpa.io.fasta;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.Test;

import com.compomics.util.protein.Protein;

import junit.framework.TestCase;

public class FastaLoaderTest extends TestCase {

	@Test
	public void testBufferedIndexingPreservesProteinOffsets() throws IOException {
		File fastaFile = File.createTempFile("fasta-loader", ".fasta");
		try {
			String fasta = ">sp|P00001|ONE first\r\nMPEP\r\nTIDEK\r\n"
					+ ">sp|P00002|TWO second\rACDE\r"
					+ ">sp|P00003|THREE third\nFGHI";
			try (FileOutputStream output = new FileOutputStream(fastaFile)) {
				output.write(fasta.getBytes(StandardCharsets.ISO_8859_1));
			}

			FastaLoader loader = FastaLoader.getInstance();
			loader.setFastaFile(fastaFile);
			loader.loadFastaFile();

			Protein first = loader.getProteinFromFasta("P00001");
			Protein second = loader.getProteinFromFasta("P00002");
			Protein third = loader.getProteinFromFasta("P00003");
			assertEquals("MPEPTIDEK", first.getSequence().getSequence());
			assertEquals("ACDE", second.getSequence().getSequence());
			assertEquals("FGHI", third.getSequence().getSequence());
		} finally {
			fastaFile.delete();
		}
	}
}
