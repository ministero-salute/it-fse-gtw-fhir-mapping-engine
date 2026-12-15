package it.finanze.sanita.fse2.gtwfhirmappingenginems.postprocessing;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;

import java.util.List;
import java.util.stream.Stream;

import org.hl7.fhir.r4.model.Bundle;
import org.hl7.fhir.r4.model.Composition;
import org.hl7.fhir.r4.model.DocumentReference;
import org.hl7.fhir.r4.model.Enumerations.DocumentReferenceStatus;
import org.hl7.fhir.r4.model.Identifier;
import org.hl7.fhir.r4.model.Reference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import ca.uhn.fhir.context.FhirContext;
import it.finanze.sanita.fse2.gtwfhirmappingenginems.config.Constants;
import it.finanze.sanita.fse2.gtwfhirmappingenginems.dto.DocumentReferenceDTO;
import it.finanze.sanita.fse2.gtwfhirmappingenginems.helper.DocumentReferenceHelper;
import it.finanze.sanita.fse2.gtwfhirmappingenginems.service.impl.EngineSRV;
import it.finanze.sanita.fse2.gtwfhirmappingenginems.service.impl.TransformerSRV;

/**
 * DocumentReference added by the Gateway to FHIR bundles published as-is (/v1/fhir-documents):
 * status, context.related and identifier must make the resource R4-valid and traversable by the EDS.
 */
@ExtendWith(MockitoExtension.class)
@Tag("ISOLATION_SHARED")
class FhirPublicationDocumentReferenceTest {

    private static final String URN_COMPOSITION = "urn:uuid:2ae95a5c-9094-41a3-a437-ce6d34c55a54";
    private static final String HTTPS_COMPOSITION = "https://example/Composition/2622b6bf-155f-4882-8b2e-42c240e8852c";

    private final FhirContext context = FhirContext.forR4Cached();

    @Mock private EngineSRV engine;
    @Mock private BundlePostProcessor processor;
    @Mock private ScoringTagCleaner cleaner;
    @InjectMocks private TransformerSRV service;

    @BeforeEach
    void realCleaner() {
        lenient().doAnswer(invocation -> new ScoringTagCleaner().removeScoringTags(invocation.getArgument(0)))
            .when(cleaner).removeScoringTags(any(Bundle.class));
    }

    static Stream<Arguments> compositionFullUrls() {
        return Stream.of(
            Arguments.of(URN_COMPOSITION, Bundle.BundleType.DOCUMENT),
            Arguments.of(URN_COMPOSITION, Bundle.BundleType.TRANSACTION),
            Arguments.of(HTTPS_COMPOSITION, Bundle.BundleType.DOCUMENT),
            Arguments.of(HTTPS_COMPOSITION, Bundle.BundleType.TRANSACTION));
    }

    @ParameterizedTest(name = "{0} ({1})")
    @MethodSource("compositionFullUrls")
    void addedDocumentReferenceIsCurrentRelatedToCompositionFullUrlAndHasNoMeaninglessIdentifier(
            String compositionFullUrl, Bundle.BundleType type) throws Exception {
        String output = service.addDocumentReferenceToBundle(bundleWithComposition(compositionFullUrl, type), metadata()).toJson();

        DocumentReference dr = singleDocumentReference(output);
        assertEquals(DocumentReferenceStatus.CURRENT, dr.getStatus());
        assertEquals(1, dr.getContext().getRelated().size());
        assertEquals(compositionFullUrl, dr.getContext().getRelated().get(0).getReference());
        assertIdentifiersMeaningfulOrAbsent(dr);
        assertEquals("urn:oid:2.16.840.1.113883.2.9.2.120.4.4", dr.getMasterIdentifier().getSystem());
        assertEquals("UAT_GTW_ID1", dr.getMasterIdentifier().getValue());
        assertFalse(output.contains(Constants.DocumentReference.BUNDLE_FHIR_DOCUMENT_REFERENCE_ID));
        assertFalse(output.contains("Composition/urn:uuid:"));
    }

    @ParameterizedTest(name = "{0} ({1})")
    @MethodSource("compositionFullUrls")
    void reprocessingTheOutputDoesNotDuplicateRelatedNorDocumentReference(
            String compositionFullUrl, Bundle.BundleType type) throws Exception {
        String first = service.addDocumentReferenceToBundle(bundleWithComposition(compositionFullUrl, type), metadata()).toJson();
        String second = service.addDocumentReferenceToBundle(first, metadata()).toJson();

        DocumentReference dr = singleDocumentReference(second);
        assertEquals(List.of(compositionFullUrl), relatedReferences(dr));
        assertEquals(DocumentReferenceStatus.CURRENT, dr.getStatus());
        assertIdentifiersMeaningfulOrAbsent(dr);
    }

    @ParameterizedTest(name = "{0} ({1})")
    @MethodSource("compositionFullUrls")
    void existingDocumentReferenceKeepsStatusAndRelatedAndLosesLegacyIdentifier(
            String compositionFullUrl, Bundle.BundleType type) throws Exception {
        Bundle bundle = context.newJsonParser().parseResource(Bundle.class, bundleWithComposition(compositionFullUrl, type));
        DocumentReference existing = new DocumentReference();
        existing.setStatus(DocumentReferenceStatus.SUPERSEDED);
        Identifier legacy = new Identifier();
        legacy.setId(Constants.DocumentReference.BUNDLE_FHIR_DOCUMENT_REFERENCE_ID);
        existing.addIdentifier(legacy);
        existing.addIdentifier(new Identifier().setSystem("urn:ietf:rfc:3986").setValue("urn:uuid:keep-me"));
        existing.getContext().addRelated(new Reference(compositionFullUrl));
        bundle.addEntry().setFullUrl("https://example/DocumentReference/existing").setResource(existing);

        String output = service.addDocumentReferenceToBundle(context.newJsonParser().encodeResourceToString(bundle), metadata()).toJson();

        DocumentReference dr = singleDocumentReference(output);
        assertEquals(DocumentReferenceStatus.SUPERSEDED, dr.getStatus());
        assertEquals(List.of(compositionFullUrl), relatedReferences(dr));
        assertEquals(1, dr.getIdentifier().size());
        assertEquals("urn:uuid:keep-me", dr.getIdentifierFirstRep().getValue());
    }

    @Test
    void compositionWithoutFullUrlFallsBackToRelativeReference() throws Exception {
        Bundle bundle = new Bundle().setType(Bundle.BundleType.DOCUMENT);
        Composition composition = new Composition();
        composition.setId("composition");
        bundle.addEntry().setResource(composition);

        String output = service.addDocumentReferenceToBundle(context.newJsonParser().encodeResourceToString(bundle), metadata()).toJson();

        assertEquals(List.of("Composition/composition"), relatedReferences(singleDocumentReference(output)));
    }

    @Test
    void helperSetsStatusOnlyWhenMissing() {
        DocumentReference created = DocumentReferenceHelper.createFhirDocumentReference(metadata(), new DocumentReference());
        assertEquals(DocumentReferenceStatus.CURRENT, created.getStatus());
        assertFalse(created.hasIdentifier());

        DocumentReference entered = new DocumentReference().setStatus(DocumentReferenceStatus.ENTEREDINERROR);
        DocumentReferenceHelper.createFhirDocumentReference(metadata(), entered);
        assertEquals(DocumentReferenceStatus.ENTEREDINERROR, entered.getStatus());
    }

    @Test
    void cdaFlowHelperBehaviourIsUnchanged() {
        DocumentReference dr = DocumentReferenceHelper.createDocumentReference(metadata(), new DocumentReference());
        assertFalse(dr.hasStatus());
        assertEquals(Constants.DocumentReference.BUNDLE_FHIR_DOCUMENT_REFERENCE_ID, dr.getIdentifierFirstRep().getId());
    }

    @Test
    void mergeForUpdateKeepsExistingStatusAndFillsItWhenMissing() {
        DocumentReference superseded = new DocumentReference().setStatus(DocumentReferenceStatus.SUPERSEDED);
        String merged = service.mergeDocumentReferenceForUpdate(context.newJsonParser().encodeResourceToString(superseded), metadata());
        assertEquals(DocumentReferenceStatus.SUPERSEDED,
            context.newJsonParser().parseResource(DocumentReference.class, merged).getStatus());

        String filled = service.mergeDocumentReferenceForUpdate(
            context.newJsonParser().encodeResourceToString(new DocumentReference()), metadata());
        assertEquals(DocumentReferenceStatus.CURRENT,
            context.newJsonParser().parseResource(DocumentReference.class, filled).getStatus());
    }

    private String bundleWithComposition(String compositionFullUrl, Bundle.BundleType type) {
        Bundle bundle = new Bundle().setType(type);
        Composition composition = new Composition();
        char separator = compositionFullUrl.startsWith("urn:") ? ':' : '/';
        composition.setId(compositionFullUrl.substring(compositionFullUrl.lastIndexOf(separator) + 1));
        composition.setDate(new java.util.Date(0));
        Bundle.BundleEntryComponent entry = bundle.addEntry().setFullUrl(compositionFullUrl).setResource(composition);
        if (type == Bundle.BundleType.TRANSACTION) {
            entry.getRequest().setMethod(Bundle.HTTPVerb.POST).setUrl("Composition");
        }
        return context.newJsonParser().encodeResourceToString(bundle);
    }

    private DocumentReference singleDocumentReference(String bundleJson) {
        Bundle bundle = context.newJsonParser().parseResource(Bundle.class, bundleJson);
        List<DocumentReference> refs = bundle.getEntry().stream()
            .map(Bundle.BundleEntryComponent::getResource)
            .filter(DocumentReference.class::isInstance)
            .map(DocumentReference.class::cast)
            .toList();
        assertEquals(1, refs.size());
        return refs.get(0);
    }

    private static List<String> relatedReferences(DocumentReference dr) {
        return dr.getContext().getRelated().stream().map(Reference::getReference).toList();
    }

    private static void assertIdentifiersMeaningfulOrAbsent(DocumentReference dr) {
        dr.getIdentifier().forEach(id -> {
            assertTrue(id.hasSystem(), "identifier without system");
            assertTrue(id.hasValue(), "identifier without value");
        });
    }

    private static DocumentReferenceDTO metadata() {
        DocumentReferenceDTO dto = new DocumentReferenceDTO();
        dto.setFacilityTypeCode("Ospedale");
        dto.setPracticeSettingCode("AD_PSC001");
        dto.setTipoDocumentoLivAlto("REF");
        dto.setIdentificativoDoc("2.16.840.1.113883.2.9.2.120.4.4^UAT_GTW_ID1");
        dto.setServiceStartTime("20260101120000");
        dto.setServiceStopTime("20260101130000");
        dto.setEventCode(List.of());
        return dto;
    }
}
