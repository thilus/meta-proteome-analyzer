package de.mpa.io.fasta.index;

import java.io.File;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import org.junit.Test;

import junit.framework.TestCase;

public class StandardIndexTest extends TestCase {

	@Test
	public void testTrypticCleavageAndMissedCleavagePeptides() {
		StandardIndex index = new StandardIndex(new File("unused.fasta"), 1);
		Set<String> peptides = new HashSet<String>(
				index.performTrypticCleavage("MABCDEFGKAAARPEPTIDER", 1, 100));

		assertEquals(new HashSet<String>(Arrays.asList(
				"MABCDEFGK", "AAARPEPTIDER", "ABCDEFGK",
				"MABCDEFGKAAARPEPTIDER", "AAARPEPTIDERABCDEFGK",
				"ABCDEFGKAAARPEPTIDER")), peptides);
	}

	@Test
	public void testDoesNotCleavageBeforeProline() {
		StandardIndex index = new StandardIndex(new File("unused.fasta"), 0);
		Set<String> peptides = new HashSet<String>(
				index.performTrypticCleavage("MABCDEFGKPQAST", 1, 100));

		assertEquals(new HashSet<String>(Arrays.asList("MABCDEFGKPQAST", "ABCDEFGKPQAST")), peptides);
	}
}
