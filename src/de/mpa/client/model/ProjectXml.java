package de.mpa.client.model;

import com.thoughtworks.xstream.XStream;
import com.thoughtworks.xstream.converters.ConversionException;
import com.thoughtworks.xstream.converters.UnmarshallingContext;
import com.thoughtworks.xstream.converters.collections.CollectionConverter;
import com.thoughtworks.xstream.io.HierarchicalStreamReader;
import com.thoughtworks.xstream.mapper.Mapper;
import de.mpa.analysis.UniProtUtilities.TaxonomyRank;
import de.mpa.analysis.taxonomy.TaxonomyNode;
import de.mpa.client.model.dbsearch.DbSearchResult;
import de.mpa.client.model.dbsearch.MetaProteinHit;
import de.mpa.client.model.dbsearch.PeptideHit;
import de.mpa.client.model.dbsearch.PeptideSpectrumMatch;
import de.mpa.client.model.dbsearch.ProteinHit;
import de.mpa.client.model.dbsearch.ProteinHitList;
import de.mpa.client.model.dbsearch.ReducedUniProtEntry;
import de.mpa.client.model.dbsearch.SearchEngineType;
import de.mpa.io.parser.comet.CometHit;
import de.mpa.io.parser.msgf.MSGFHit;
import de.mpa.io.parser.mzid.MzidHit;
import de.mpa.io.parser.xtandem.XTandemHit;

public final class ProjectXml {
	private ProjectXml() {
	}

	public static XStream create() {
		XStream xstream = new XStream();
		xstream.allowTypes(new Class<?>[] {
				FileProject.class, FileExperiment.class, TaxonomyNode.class, TaxonomyRank.class,
				DbSearchResult.class, ProteinHitList.class, ProteinHit.class, MetaProteinHit.class,
				PeptideHit.class, SpectrumMatch.class, PeptideSpectrumMatch.class,
				ReducedUniProtEntry.class, SearchEngineType.class,
				CometHit.class, MSGFHit.class, MzidHit.class, XTandemHit.class
		});
		xstream.registerConverter(new ProteinHitListConverter(xstream.getMapper()));
		return xstream;
	}

	private static class ProteinHitListConverter extends CollectionConverter {
		ProteinHitListConverter(Mapper mapper) {
			super(mapper, ProteinHitList.class);
		}

		@Override
		public Object unmarshal(HierarchicalStreamReader reader, UnmarshallingContext context) {
			if (!"custom".equals(reader.getAttribute("serialization"))) {
				return super.unmarshal(reader, context);
			}
			ProteinHitList result = new ProteinHitList();
			boolean foundList = false;
			while (reader.hasMoreChildren()) {
				reader.moveDown();
				String name = reader.getNodeName();
				if ("list".equals(name) && !foundList) {
					readLegacyList(reader, context, result);
					foundList = true;
				} else if (!"unserializable-parents".equals(name)
						&& !ProteinHitList.class.getName().equals(name)) {
					throw new ConversionException("Unexpected legacy protein list element: " + name);
				}
				reader.moveUp();
			}
			if (!foundList) {
				throw new ConversionException("Missing legacy protein list contents");
			}
			return result;
		}

		private void readLegacyList(HierarchicalStreamReader reader, UnmarshallingContext context,
				ProteinHitList result) {
			int expectedSize = -1;
			while (reader.hasMoreChildren()) {
				reader.moveDown();
				String name = reader.getNodeName();
				if ("int".equals(name) && expectedSize < 0) {
					expectedSize = Integer.parseInt(reader.getValue());
				} else if (!"default".equals(name)) {
					Object item = readItem(reader, context, result);
					if (!(item instanceof ProteinHit)) {
						throw new ConversionException("Invalid legacy protein list item");
					}
					result.add((ProteinHit) item);
				}
				reader.moveUp();
			}
			if (expectedSize < 0 || expectedSize != result.size()) {
				throw new ConversionException("Invalid legacy protein list size");
			}
			// Cached sets are derived from the list and are regenerated on demand.
		}
	}
}
