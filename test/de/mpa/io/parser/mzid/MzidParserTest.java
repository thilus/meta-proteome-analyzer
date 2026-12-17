package de.mpa.io.parser.mzid;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import de.mpa.client.model.SearchHit;
import de.mpa.client.model.dbsearch.ReducedUniProtEntry;
import de.mpa.io.GenericContainer;

public class MzidParserTest {
	@Rule
	public TemporaryFolder temporaryFolder = new TemporaryFolder();

	@Test
	public void parsesMzIdentMlWithUpdatedPrideLibraries() throws Exception {
		File input = new File(temporaryFolder.getRoot(), "example.mzid");
		Files.copy(new File("test/de/mpa/resources/Mascot_MSMS_example.mzid").toPath(), input.toPath());
		List<SearchHit> previousHits = GenericContainer.SearchHits;
		Map<String, ReducedUniProtEntry> previousProteins = GenericContainer.UniprotQueryProteins;
		try {
			GenericContainer.SearchHits = new ArrayList<SearchHit>();
			GenericContainer.UniprotQueryProteins = new HashMap<String, ReducedUniProtEntry>();
			MzidParser parser = new MzidParser(input);
			parser.parse();
			assertTrue(parser.getNumberOfHits() > 0);
			assertFalse(GenericContainer.SearchHits.isEmpty());
			assertFalse(GenericContainer.UniprotQueryProteins.isEmpty());
		} finally {
			GenericContainer.SearchHits = previousHits;
			GenericContainer.UniprotQueryProteins = previousProteins;
		}
	}
}
