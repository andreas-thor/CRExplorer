package cre.format.importer;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.Test;

import cre.store.mm.CRType_MM;
import cre.store.mm.PubType_MM;

public class ScopusTest {

	@Test
	public void parsesLegacyReferenceFormat() {
		CRType_MM cr = Scopus.parseCR(
				"Bornmann, L., Daniel, H.-D., Convergent validation of peer review decisions "
				+ "using the h index (2007) Journal of Informetrics, 1 (3), pp. 204-213");

		assertEquals("Bornmann", cr.getAU_L());
		assertEquals("Bornmann, L.; Daniel, H.-D.", cr.getAU_A());
		assertEquals(Integer.valueOf(2007), cr.getRPY());
		assertEquals("Convergent validation of peer review decisions using the h index", cr.getTI().trim());
		assertEquals("Journal of Informetrics", cr.getJ_N());
		assertEquals("1", cr.getVOL());
		assertEquals("204", cr.getPAG());
	}

	@Test
	public void parsesCurrentReferenceFormat() {
		CRType_MM cr = Scopus.parseCR(
				"Bornmann L., Devarakonda S., Tekles A., Chacko G., Are disruption index indicators "
				+ "convergently valid? The comparison of several indicator variants with assessments "
				+ "by peers, Quant Sci Stud, 1, 3, pp. 1242-1259, (2020)");

		assertEquals("Bornmann", cr.getAU_L());
		assertEquals("Bornmann,L.; Devarakonda,S.; Tekles,A.; Chacko,G.", cr.getAU_A());
		assertEquals(Integer.valueOf(2020), cr.getRPY());
		assertEquals(
				"Are disruption index indicators convergently valid? The comparison of several "
				+ "indicator variants with assessments by peers",
				cr.getTI());
		assertEquals("Quant Sci Stud", cr.getJ_N());
		assertEquals("QSS", cr.getJ_S());
		assertEquals("1", cr.getVOL());
		assertEquals("1242", cr.getPAG());
	}

	@Test
	public void parsesCurrentAuthorsWithoutDotsAndEtAl() {
		CRType_MM cr = Scopus.parseCR(
				"Huang C., Et al., Clinical features of patients infected with 2019 novel coronavirus "
				+ "in Wuhan, China, Lancet, 395, pp. 497-506, (2020)");

		assertEquals("Huang", cr.getAU_L());
		assertEquals("Huang,C.", cr.getAU_A());
		assertEquals("Clinical features of patients infected with 2019 novel coronavirus in Wuhan, China", cr.getTI());
		assertEquals("Lancet", cr.getJ_N());
		assertEquals("395", cr.getVOL());
		assertEquals("497", cr.getPAG());
	}

	@Test
	public void parsesPublicationAuthorsFromBothExportFormats() throws Exception {
		String csv = "\"Authors\",\"Title\",\"Year\"\n"
				+ "\"Wray K.B.; Bornmann L.\",\"Current\",\"2024\"\n"
				+ "\"Bornmann, L., Wagner, C.\",\"Legacy\",\"2014\"\n";

		try (Scopus reader = new Scopus()) {
			reader.init(new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)));

			PubType_MM current = reader.next();
			PubType_MM legacy = reader.next();

			assertEquals(List.of("Wray,KB", "Bornmann,L"),
					current.getAU().collect(Collectors.toList()));
			assertEquals(List.of("Bornmann,L", "Wagner,C"),
					legacy.getAU().collect(Collectors.toList()));
		}
	}
}
