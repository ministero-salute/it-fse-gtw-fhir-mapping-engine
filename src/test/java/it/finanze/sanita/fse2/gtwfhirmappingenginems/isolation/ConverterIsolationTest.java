package it.finanze.sanita.fse2.gtwfhirmappingenginems.isolation;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.bson.Document;
import it.finanze.sanita.fse2.gtwfhirmappingenginems.service.impl.ConverterSRV;

@Tag("ISOLATION")
class ConverterIsolationTest {
    private final ConverterSRV converter = new ConverterSRV();

    @ParameterizedTest @NullAndEmptySource @ValueSource(strings = {" ", "\n"})
    void rejectsBlankInput(String input) {
        assertThrows(IllegalArgumentException.class, () -> converter.convertDocumentToTransactionJson(input));
    }

    @ParameterizedTest @ValueSource(strings = {"collection", "batch", "searchset"})
    void rejectsOtherBundleTypes(String type) {
        assertTrue(assertThrows(IllegalArgumentException.class, () -> converter.convertDocumentToTransactionJson(
                "{\"resourceType\":\"Bundle\",\"type\":\"" + type + "\"}")).getMessage().contains(type));
    }

    @Test void rejectsMissingTypeAndMalformedJson() {
        assertThrows(IllegalArgumentException.class, () -> converter.convertDocumentToTransactionJson("{\"resourceType\":\"Bundle\"}"));
        assertThrows(ca.uhn.fhir.parser.DataFormatException.class, () -> converter.convertDocumentToTransactionJson("invalid"));
    }

    @Test void transactionIsReturnedWithoutRewritingEntries() {
        String json = "{\"resourceType\":\"Bundle\",\"type\":\"transaction\",\"entry\":[{\"fullUrl\":\"urn:original\"}]}";
        assertEquals(Document.parse(json), converter.convertDocumentToTransactionJson(json));
    }

    @Test void convertsEntriesPreservingUrlsAndGeneratingMissingIdentifiers() {
        String json = """
            {"resourceType":"Bundle","type":"document","entry":[
              {"fullUrl":"urn:existing","resource":{"resourceType":"Patient","id":"p1"}},
              {"resource":{"resourceType":"Organization","id":"org"}},
              {"resource":{"resourceType":"Patient","active":true}},
              {"fullUrl":"urn:empty"}]}
            """;
        Document result = converter.convertDocumentToTransactionJson(json);
        assertEquals("transaction", result.getString("type"));
        var entries = result.getList("entry", Document.class);
        assertEquals(3, entries.size());
        assertEquals("urn:existing", entries.get(0).getString("fullUrl"));
        assertEquals("Organization/org", entries.get(1).getString("fullUrl"));
        assertTrue(entries.get(2).getString("fullUrl").startsWith("urn:uuid:"));
        for (Document entry : entries) {
            assertEquals("POST", entry.get("request", Document.class).getString("method"));
            assertEquals(entry.get("resource", Document.class).getString("resourceType"), entry.get("request", Document.class).getString("url"));
        }
    }

    @Test void removesIdNotMatchingUrnUuidFullUrlAndKeepsConsistentOnes() {
        String json = """
            {"resourceType":"Bundle","type":"document","entry":[
              {"fullUrl":"urn:uuid:606860f9-cd4e-494d-b550-85e7856d6746","resource":{"resourceType":"Organization","id":"3c75bf31-bd32-4c0f-9e4a-585d20c08ce4"}},
              {"fullUrl":"urn:uuid:5fd3f1a6-b2c8-44cb-8237-0b5f0a81f2a8","resource":{"resourceType":"Organization","id":"5fd3f1a6-b2c8-44cb-8237-0b5f0a81f2a8"}},
              {"fullUrl":"https://example/Organization/z1","resource":{"resourceType":"Organization","id":"z1"}}]}
            """;
        var entries = converter.convertDocumentToTransactionJson(json).getList("entry", Document.class);
        assertEquals("urn:uuid:606860f9-cd4e-494d-b550-85e7856d6746", entries.get(0).getString("fullUrl"));
        assertNull(entries.get(0).get("resource", Document.class).get("id"));
        assertEquals("urn:uuid:5fd3f1a6-b2c8-44cb-8237-0b5f0a81f2a8", entries.get(1).getString("fullUrl"));
        assertNull(entries.get(1).get("resource", Document.class).get("id"));
        assertEquals("https://example/Organization/z1", entries.get(2).getString("fullUrl"));
        assertEquals("z1", entries.get(2).get("resource", Document.class).getString("id"));
        for (Document entry : entries) {
            String fullUrl = entry.getString("fullUrl");
            Object id = entry.get("resource", Document.class).get("id");
            assertTrue(!fullUrl.startsWith("urn:uuid:") || id == null || fullUrl.equals("urn:uuid:" + id));
        }
    }
}
