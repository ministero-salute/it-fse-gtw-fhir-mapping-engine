package it.finanze.sanita.fse2.gtwfhirmappingenginems.validator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.bson.Document;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import ca.uhn.fhir.context.FhirContext;
import it.finanze.sanita.fse2.gtwfhirmappingenginems.dto.FhirValidationDTO;
import it.finanze.sanita.fse2.gtwfhirmappingenginems.dto.ValidationIssueDTO;
import it.finanze.sanita.fse2.gtwfhirmappingenginems.dto.ValidationResultDTO;
import it.finanze.sanita.fse2.gtwfhirmappingenginems.enums.ValidationType;
import it.finanze.sanita.fse2.gtwfhirmappingenginems.service.impl.ValidateSRV;

/**
 * FHIR Diretto: document Bundle conforming to the Italian lab-report IG (no DocumentReference).
 */
class ItalianIgValidationTest {

	private static final String FIXTURE = "lab-report-it-ig-document.json";
	private static final FhirContext CONTEXT = FhirContext.forR4();
	private static ValidateSRV service;
	private static NormativeR4ValidationRule coreOnly;

	@BeforeAll
	static void setUp() {
		NormativeR4IgValidationRule withIg = new NormativeR4IgValidationRule(CONTEXT);
		withIg.initialize();
		assertTrue(withIg.isInitialized());
		coreOnly = new NormativeR4ValidationRule(CONTEXT);
		coreOnly.initialize();
		service = new ValidateSRV(CONTEXT, List.of(coreOnly, withIg, new TraversabilityValidationRule()));
	}

	@Test
	void officialLabReportDocumentBundleIsValid() throws IOException {
		FhirValidationDTO response = service.validate(read(),
				List.of(ValidationType.NORMATIVE_R4_IG, ValidationType.TRAVERSABILITY));

		assertEquals(ValidationType.NORMATIVE_R4_IG, response.getResults().get(0).getType());
		assertEquals(List.of(), blocking(response.getResults().get(0)));
		assertEquals(List.of(), blocking(response.getResults().get(1)));
		assertTrue(response.isValid());
	}

	@Test
	void coreOnlyValidationIsUnchangedForTheCdaFlow() throws IOException {
		// NORMATIVE_R4 keeps the core-only behaviour: Italian profiles are not resolvable.
		ValidationResultDTO core = service.validate(read(), List.of(ValidationType.NORMATIVE_R4)).getResults().get(0);

		assertEquals(ValidationType.NORMATIVE_R4, core.getType());
		assertFalse(core.isValid());
		assertTrue(blocking(core).stream().anyMatch(message -> message.contains("could not be found")));
	}

	@Test
	void italianProfilesAreResolvedAndNotReportedAsMissing() throws IOException {
		String json = read();
		List<ValidationIssueDTO> withIg = service.validate(json, List.of(ValidationType.NORMATIVE_R4_IG)).getResults().get(0).getIssues();
		List<ValidationIssueDTO> withoutIg = coreOnly.validate(new ValidationContext(json,
				CONTEXT.newJsonParser().parseResource(org.hl7.fhir.r4.model.Bundle.class, json)));

		assertTrue(withoutIg.stream().anyMatch(issue -> issue.getMessage().contains("could not be found")));
		assertTrue(withIg.stream().noneMatch(issue -> issue.getMessage().contains("could not be found")));
	}

	@Test
	void profileConstraintsAreEnforced() throws IOException {
		// patient-it-core requires a name: removing it must be reported as an error.
		Document bundle = Document.parse(read());
		bundle.getList("entry", Document.class).stream()
				.map(entry -> entry.get("resource", Document.class))
				.filter(resource -> "Patient".equals(resource.getString("resourceType")))
				.forEach(patient -> patient.remove("name"));

		FhirValidationDTO response = service.validate(bundle.toJson(), List.of(ValidationType.NORMATIVE_R4_IG));

		assertFalse(response.isValid());
		assertTrue(blocking(response.getResults().get(0)).stream().anyMatch(message -> message.contains("Patient.name")),
				() -> blocking(response.getResults().get(0)).toString());
	}

	@Test
	void resourceNotReachableFromCompositionIsReported() throws IOException {
		// Same mismatch as the original example: fullUrl differs from the Organization id.
		Document bundle = Document.parse(read());
		bundle.getList("entry", Document.class).stream()
				.filter(entry -> "urn:uuid:606860f9-cd4e-494d-b550-85e7856d6746".equals(entry.getString("fullUrl")))
				.forEach(entry -> entry.get("resource", Document.class).put("id", "3c75bf31-bd32-4c0f-9e4a-585d20c08ce4"));

		ValidationResultDTO traversability = service.validate(bundle.toJson(), List.of(ValidationType.TRAVERSABILITY))
				.getResults().get(0);

		assertEquals(List.of("Organization/3c75bf31-bd32-4c0f-9e4a-585d20c08ce4"),
				traversability.getIssues().stream().map(issue -> issue.getPaths().get(0)).toList());
	}

	private static List<String> blocking(ValidationResultDTO result) {
		return result.getIssues().stream()
				.filter(issue -> "ERROR".equals(issue.getSeverity()) || "FATAL".equals(issue.getSeverity()))
				.map(issue -> issue.getPaths() + " " + issue.getMessage()).toList();
	}

	private static String read() throws IOException {
		try (InputStream in = ItalianIgValidationTest.class.getResourceAsStream("/bundles/" + FIXTURE)) {
			assertNotNull(in);
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}
}
