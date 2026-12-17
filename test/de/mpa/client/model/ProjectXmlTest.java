package de.mpa.client.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import org.junit.Test;

import com.thoughtworks.xstream.converters.ConversionException;
import com.thoughtworks.xstream.security.ForbiddenClassException;

import de.mpa.client.model.dbsearch.DbSearchResult;
import de.mpa.client.model.dbsearch.ProteinHit;
import de.mpa.client.model.dbsearch.ProteinHitList;

public class ProjectXmlTest {
	@Test
	public void roundTripsProjectAndExperiment() {
		FileProject project = new FileProject(1L, "Project", new Date(0), null, null);
		project.getProperties().put("description", "Example");
		FileExperiment experiment = new FileExperiment(2L, "Experiment", new Date(0), project);
		experiment.setResultFile(new File("result.mpa"));
		DbSearchResult result = new DbSearchResult("Project", "Experiment", "database.fasta");
		result.getMetaProteins().add(new ProteinHit("ACC", "description", "SEQ", null, null, null, 1));
		experiment.setSearchResult(result);
		project.getExperiments().add(experiment);
		List<FileProject> projects = new ArrayList<FileProject>();
		projects.add(project);

		String xml = ProjectXml.create().toXML(projects);
		@SuppressWarnings("unchecked")
		List<FileProject> restored = (List<FileProject>) ProjectXml.create().fromXML(xml);
		FileProject restoredProject = restored.get(0);
		assertEquals("Project", restoredProject.getTitle());
		assertEquals("Example", restoredProject.getProperties().get("description"));
		assertEquals(new File("result.mpa"), restoredProject.getExperiments().get(0).getResultFile());
		assertSame(restoredProject, restoredProject.getExperiments().get(0).getProject());
		assertEquals("ACC", restoredProject.getExperiments().get(0).getSearchResult()
				.getMetaProteins().get(0).getAccession());
	}

	@Test
	public void readsLegacyProjectXml() {
		String xml = "<list><de.mpa.client.model.FileProject>"
				+ "<id>1</id><title>Old project</title><creationDate>1970-01-01 00:00:00.0 UTC</creationDate>"
				+ "<properties class=\"linked-hash-map\"/><experiments/>"
				+ "</de.mpa.client.model.FileProject></list>";
		@SuppressWarnings("unchecked")
		List<FileProject> projects = (List<FileProject>) ProjectXml.create().fromXML(xml);
		assertEquals("Old project", projects.get(0).getTitle());
	}

	@Test
	public void readsLegacyProteinHitList() {
		String xml = "<de.mpa.client.model.dbsearch.ProteinHitList serialization=\"custom\">"
				+ "<unserializable-parents/><list><default><size>1</size></default><int>1</int>"
				+ "<de.mpa.client.model.dbsearch.ProteinHit><accession>ACC</accession>"
				+ "<peptideHits class=\"linked-hash-map\"/><experimentIDs/></de.mpa.client.model.dbsearch.ProteinHit>"
				+ "</list><de.mpa.client.model.dbsearch.ProteinHitList><default>"
				+ "<hasChanged>false</hasChanged></default></de.mpa.client.model.dbsearch.ProteinHitList>"
				+ "</de.mpa.client.model.dbsearch.ProteinHitList>";
		ProteinHitList result = (ProteinHitList) ProjectXml.create().fromXML(xml);
		assertEquals("ACC", result.get(0).getAccession());
		assertTrue(result.getProteinSet().contains(result.get(0)));
	}

	@Test
	public void readsLegacyProjectWithCachedResults() {
		@SuppressWarnings("unchecked")
		List<FileProject> projects = (List<FileProject>) ProjectXml.create().fromXML(
				new File("test/de/mpa/resources/legacy-projects.xml"));
		FileProject project = projects.get(0);
		FileExperiment experiment = project.getExperiments().get(0);
		assertSame(project, experiment.getProject());
		ProteinHitList proteins = experiment.getSearchResult().getMetaProteins();
		assertEquals("ACC", proteins.get(0).getAccession());
		assertTrue(proteins.getProteinSet().contains(proteins.get(0)));
	}

	@Test(expected = ConversionException.class)
	public void rejectsIncompleteLegacyProteinList() {
		ProjectXml.create().fromXML("<de.mpa.client.model.dbsearch.ProteinHitList serialization=\"custom\">"
				+ "<list><default><size>1</size></default><int>1</int></list>"
				+ "</de.mpa.client.model.dbsearch.ProteinHitList>");
	}

	@Test
	public void rejectsUnrelatedTypes() {
		try {
			ProjectXml.create().fromXML("<de.mpa.client.model.ProjectXmlTest/>");
			fail("Expected unrelated types to be rejected");
		} catch (ForbiddenClassException expected) {
			assertEquals(ProjectXmlTest.class.getName(), expected.getMessage());
		}
	}
}
