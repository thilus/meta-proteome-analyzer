package de.mpa.io;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import de.mpa.io.MascotGenericFileReader.LoadMode;

public class MascotGenericFileReaderTest {
	@Rule
	public TemporaryFolder temporaryFolder = new TemporaryFolder();

	/** Verifies that indexed offsets and titles agree with fully parsed spectra. */
	private static void assertIndexIsConsistent(File file, int expectedCount) throws Exception {
		MascotGenericFileReader reader = new MascotGenericFileReader(file, LoadMode.NONE);
		try {
			reader.index();
			List<Long> positions = reader.getSpectrumPositions();
			List<String> titles = reader.getSpectrumTitles();
			assertFalse(positions.isEmpty());
			assertEquals(expectedCount, positions.size());
			assertEquals(positions.size(), titles.size());
			for (int i = 0; i < positions.size(); i++) {
				long end = (i + 1 < positions.size()) ? positions.get(i + 1) : file.length();
				MascotGenericFile mgf = reader.loadSpectrum(i + 1, positions.get(i), end);
				assertEquals(mgf.getTitle(), titles.get(i));
			}
		} finally {
			reader.close();
		}
	}

	@Test
	public void indexesBundledFile() throws Exception {
		assertIndexIsConsistent(new File("test/de/mpa/resources/Test3000_9MM.mgf"), 3000);
	}

	@Test
	public void indexesWindowsLineBreaksWithoutTrailingNewline() throws Exception {
		String mgf = "BEGIN IONS\r\nTITLE= first \r\nPEPMASS=500.5 10\r\nCHARGE=2+\r\n100.1 5\r\n200.2 6\r\nEND IONS\r\n\r\n"
				+ "BEGIN IONS\r\nPEPMASS=600.5\r\n300.3 7\r\nEND IONS\r\n"
				+ "BEGIN IONS\r\nTITLE=last\r\nPEPMASS=700.5\r\n400.4 8\r\nEND IONS";
		File file = temporaryFolder.newFile("crlf.mgf");
		Files.write(file.toPath(), mgf.getBytes(StandardCharsets.ISO_8859_1));
		assertIndexIsConsistent(file, 3);
	}
}
