package it.finanze.sanita.fse2.gtwfhirmappingenginems.service.impl;

import ca.uhn.fhir.context.FhirContext;
import ca.uhn.fhir.parser.IParser;
import it.finanze.sanita.fse2.gtwfhirmappingenginems.service.IConverterSRV;
import org.bson.Document;
import org.hl7.fhir.r4.model.Bundle;
import org.hl7.fhir.r4.model.Bundle.BundleEntryComponent;
import org.hl7.fhir.r4.model.Bundle.BundleEntryRequestComponent;
import org.hl7.fhir.r4.model.Bundle.BundleType;
import org.hl7.fhir.r4.model.Bundle.HTTPVerb;
import org.hl7.fhir.r4.model.Resource;
import org.springframework.stereotype.Service;

import lombok.extern.slf4j.Slf4j;

import java.util.UUID;

@Slf4j
@Service
public class ConverterSRV implements IConverterSRV {

    private static final String URN_UUID_PREFIX = "urn:uuid:";

    private final FhirContext fhirContext;

    public ConverterSRV() {
        this.fhirContext = FhirContext.forR4();
    }

    @Override
    public Document convertDocumentToTransactionJson(String documentBundleJson) {
        if (documentBundleJson == null || documentBundleJson.isBlank()) {
            throw new IllegalArgumentException("documentBundleJson must not be null or empty");
        }

        IParser parser = fhirContext.newJsonParser();
        Bundle documentBundle = parser.parseResource(Bundle.class, documentBundleJson);
        Bundle.BundleType bundleType = documentBundle.getType();
        if (bundleType == null) {
            throw new IllegalArgumentException("Input JSON is a Bundle without a 'type' field");
        }
        if (bundleType == Bundle.BundleType.TRANSACTION) {
            return Document.parse(documentBundleJson);
        }
        if (bundleType != Bundle.BundleType.DOCUMENT) {
            throw new IllegalArgumentException(
                    "Bundle must be of type DOCUMENT or TRANSACTION, found: " + bundleType.toCode()
            );
        }
        Bundle transactionBundle = convertDocumentToTransaction(documentBundle);
        String transactionBundleJson = parser.encodeResourceToString(transactionBundle);
        return Document.parse(transactionBundleJson);
    }

    private Bundle convertDocumentToTransaction(Bundle documentBundle) {
        if (documentBundle == null) {
            throw new IllegalArgumentException("documentBundle cannot be null");
        }

        if (documentBundle.getType() != BundleType.DOCUMENT) {
            throw new IllegalArgumentException("Input Bundle must be of type DOCUMENT");
        }

        Bundle transactionBundle = new Bundle();
        transactionBundle.setType(BundleType.TRANSACTION);

        for (BundleEntryComponent docEntry : documentBundle.getEntry()) {
            Resource resource = docEntry.getResource();
            if (resource == null) {
                continue;
            }

            BundleEntryComponent txEntry = transactionBundle.addEntry();
            txEntry.setResource(resource);

            // fullUrl: riuso se presente, altrimenti uso id o genero urn:uuid
            String fullUrl = docEntry.getFullUrl();

            if (fullUrl == null || fullUrl.isEmpty()) {
                String resourceIdValue = resource.getIdElement() != null
                        ? resource.getIdElement().getValue()
                        : null;

                if (resourceIdValue != null && !resourceIdValue.isBlank()) {
                    fullUrl = resourceIdValue;
                } else {
                    String urn = "urn:uuid:" + UUID.randomUUID();
                    fullUrl = urn;
                    resource.setId(urn);
                }
            }

            txEntry.setFullUrl(fullUrl);
            removeIdNotMatchingUrnFullUrl(resource, fullUrl);

            BundleEntryRequestComponent request = new BundleEntryRequestComponent();
            request.setMethod(HTTPVerb.POST);
            request.setUrl(resource.fhirType());
            txEntry.setRequest(request);
        }

        return transactionBundle;
    }

    /**
     * An entry with fullUrl urn:uuid:X must carry no id or id X: otherwise the resource is detached
     * from the references pointing to its fullUrl. In a POST transaction the id is ignored anyway,
     * so a mismatching one is removed.
     */
    private static void removeIdNotMatchingUrnFullUrl(Resource resource, String fullUrl) {
        if (fullUrl == null || !fullUrl.startsWith(URN_UUID_PREFIX) || !resource.hasIdElement()) {
            return;
        }
        String idValue = resource.getIdElement().getValue();
        String idPart = resource.getIdElement().getIdPart();
        boolean matches = fullUrl.equals(idValue) || fullUrl.equals(idPart)
                || fullUrl.substring(URN_UUID_PREFIX.length()).equals(idPart);
        if (!matches) {
            log.warn("Removed id '{}' of {} not matching its fullUrl '{}'", idValue, resource.fhirType(), fullUrl);
            resource.setIdElement(null);
        }
    }
}
