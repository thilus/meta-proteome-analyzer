package de.mpa.algorithms.fragmentation;

import java.util.Map;

import org.junit.Test;

import de.mpa.analysis.Masses;
import de.mpa.algorithms.fragmentation.Ion.IonType;
import junit.framework.TestCase;

public class FragmentizerTest extends TestCase {

	@Test
	public void testFragmentMassesForMultipleCharges() {
		Map<String, Double> masses = Masses.getInstance();
		Fragmentizer fragmentizer = new Fragmentizer("AG", masses, 2);

		FragmentIon[] bIons = fragmentizer.getTheoreticalIons(IonType.B_ION);
		FragmentIon[] yIons = fragmentizer.getTheoreticalIons(IonType.Y_ION);
		double hydrogen = Masses.Hydrogen;
		double cTerm = masses.get("C_term");
		double peptideMass = masses.get("A") + masses.get("G");

		assertEquals(masses.get("A") + hydrogen, bIons[0].getMZ(), 1e-10);
		assertEquals((masses.get("A") + 2.0 * hydrogen) / 2.0, bIons[2].getMZ(), 1e-10);
		assertEquals(masses.get("G") + cTerm + 2.0 * hydrogen, yIons[0].getMZ(), 1e-10);
		assertEquals((masses.get("G") + cTerm + 3.0 * hydrogen) / 2.0, yIons[2].getMZ(), 1e-10);
		assertEquals(peptideMass + cTerm + 2.0 * hydrogen, yIons[1].getMZ(), 1e-10);
	}
}
