package de.mpa.client.ui.panels;

import java.io.File;
import java.io.IOException;

import org.junit.Test;

import junit.framework.TestCase;

public class DatabaseSearchSettingsPanelTest extends TestCase {

	@Test
	public void testSearchReadinessWaitsForBothIndexes() throws IOException {
		File fastaFile = File.createTempFile("search-readiness", ".fasta");
		File indexFile = File.createTempFile("search-readiness", ".fb");
		try {
			assertFalse(DatabaseSearchSettingsPanel.isSearchReady(fastaFile, indexFile, false, false));
			assertTrue(DatabaseSearchSettingsPanel.isSearchReady(fastaFile, indexFile, true, false));
			assertFalse(DatabaseSearchSettingsPanel.isSearchReady(fastaFile, indexFile, true, true));

			indexFile.delete();
			assertFalse(DatabaseSearchSettingsPanel.isSearchReady(fastaFile, indexFile, true, false));
		} finally {
			fastaFile.delete();
			indexFile.delete();
		}
	}
}
