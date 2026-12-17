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

import java.util.UUID;

@Service
public class ConverterSRV implements IConverterSRV {

    private static final String URN_UUID_PREFIX = "urn:uuid:";
    private static final String URN_OID_PREFIX = "urn:oid:";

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
            restoreLogicalId(resource, fullUrl);

            BundleEntryRequestComponent request = new BundleEntryRequestComponent();
            request.setMethod(HTTPVerb.POST);
            request.setUrl(resource.fhirType());
            txEntry.setRequest(request);
        }

        return transactionBundle;
    }

    /**
     * When parsing a Bundle, HAPI overrides each resource id with the entry fullUrl. For
     * urn:uuid / urn:oid fullUrls the id becomes the whole URN, which the encoder then drops
     * because it is not a valid logical id: the transaction would lose every resource id.
     * Restore the logical id (the URN suffix) so that it survives serialization.
     */
    private static void restoreLogicalId(Resource resource, String fullUrl) {
        String logicalId = null;
        if (fullUrl.startsWith(URN_UUID_PREFIX)) {
            logicalId = fullUrl.substring(URN_UUID_PREFIX.length());
        } else if (fullUrl.startsWith(URN_OID_PREFIX)) {
            logicalId = fullUrl.substring(URN_OID_PREFIX.length());
        }
        if (logicalId == null || logicalId.isEmpty()) {
            return;
        }
        String currentId = resource.getIdElement().getValue();
        if (currentId == null || currentId.isEmpty() || currentId.equals(fullUrl)) {
            resource.setId(logicalId);
        }
    }
}
