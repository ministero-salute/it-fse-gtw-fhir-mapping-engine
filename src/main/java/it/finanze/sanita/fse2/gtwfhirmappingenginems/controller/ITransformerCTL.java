/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * 
 * Copyright 2023 Ministero della Salute
 * 
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 * 
 * http://www.apache.org/licenses/LICENSE-2.0
 * 
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package it.finanze.sanita.fse2.gtwfhirmappingenginems.controller;

import static it.finanze.sanita.fse2.gtwfhirmappingenginems.utility.RouteUtility.API_ENGINE_ID_VAR;
import static it.finanze.sanita.fse2.gtwfhirmappingenginems.utility.RouteUtility.API_OBJECT_ID_VAR;
import static it.finanze.sanita.fse2.gtwfhirmappingenginems.utility.RouteUtility.API_TRANSFORM_BY_OBJ;
import static it.finanze.sanita.fse2.gtwfhirmappingenginems.utility.RouteUtility.API_TRANSFORM_STATELESS_BY_OBJ;
import static it.finanze.sanita.fse2.gtwfhirmappingenginems.utility.RouteUtility.API_TRANSFORM_UPDATE;
import static it.finanze.sanita.fse2.gtwfhirmappingenginems.utility.RouteUtility.DOCUMENTS_MAPPER;
import static it.finanze.sanita.fse2.gtwfhirmappingenginems.utility.RouteUtility.API_TRANSFORM_BY_OBJ_NO_ENGINE;
import static it.finanze.sanita.fse2.gtwfhirmappingenginems.utility.RouteUtility.API_VALIDATE_BUNDLE;

import java.io.IOException;
import java.util.List;

import org.bson.Document;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.multipart.MultipartFile;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import it.finanze.sanita.fse2.gtwfhirmappingenginems.dto.DocumentReferenceDTO;
import it.finanze.sanita.fse2.gtwfhirmappingenginems.dto.FhirDocumentDTO;
import it.finanze.sanita.fse2.gtwfhirmappingenginems.dto.FhirResourceDTO;
import it.finanze.sanita.fse2.gtwfhirmappingenginems.dto.FhirResourceNoEngineDTO;
import it.finanze.sanita.fse2.gtwfhirmappingenginems.dto.TransformResDTO;
import it.finanze.sanita.fse2.gtwfhirmappingenginems.dto.UpdateDocumentReferenceRequestDTO;
import it.finanze.sanita.fse2.gtwfhirmappingenginems.dto.error.base.ErrorResponseDTO;
import it.finanze.sanita.fse2.gtwfhirmappingenginems.enums.ValidationType;
import jakarta.servlet.http.HttpServletRequest;

/**
 *
 *
 * Controller di trasformazione clinical document.
 */
@RequestMapping(path = DOCUMENTS_MAPPER)
@Tag(name = "Servizio trasformazione clinical document")
public interface ITransformerCTL {

    String SYSTEM_TYPE_HEADER = "X-System-Type";

    @PostMapping(API_TRANSFORM_BY_OBJ)
    @Operation(summary = "Generazione bundle tramite FHIR Mapping Engine con validazione opzionale", description = "Generazione bundle tramite FHIR Mapping Engine con esecuzione opzionale delle validazioni specificate.")
    @ApiResponse(content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = TransformResDTO.class)))
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Trasformazione in bundle", content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = TransformResDTO.class))),
            @ApiResponse(responseCode = "201", description = "Presa in carico eseguita con successo", content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = TransformResDTO.class))),
            @ApiResponse(responseCode = "400", description = "Bad Request", content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ErrorResponseDTO.class))),
            @ApiResponse(responseCode = "500", description = "Internal Server Error", content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ErrorResponseDTO.class))) })
    TransformResDTO convertCDAToBundle(
            @Parameter(description = "Lista opzionale di tipi di validazione da eseguire sul bundle generato (NORMATIVE_R4, NORMATIVE_R4_IG, TRAVERSABILITY)", required = false) @RequestParam(name = "validations", required = false) List<ValidationType> validations,
            @Parameter(description = "Best-effort report of removed resources in Composition.text; removes all OperationOutcome entries only after successful reporting", schema = @Schema(defaultValue = "false")) @RequestParam(name = "includeRemovalReport", defaultValue = "false") boolean includeRemovalReport,
            @RequestBody FhirResourceDTO fhirResourceDTO,
            HttpServletRequest request);

    @PostMapping(value = API_TRANSFORM_STATELESS_BY_OBJ, consumes = MediaType.MULTIPART_FORM_DATA_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Generazione bundle tramite FHIR Mapping Engine", description = "Generazione bundle tramite FHIR Mapping Engine.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Trasformazione in bundle", content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = TransformResDTO.class))),
            @ApiResponse(responseCode = "400", description = "Bad Request", content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ErrorResponseDTO.class))),
            @ApiResponse(responseCode = "500", description = "Internal Server Error", content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ErrorResponseDTO.class)))
    })
    Document convertCDAToBundleStateless(
            @Parameter(description = "FHIR DocumentReference as JSON", required = false, content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = DocumentReferenceDTO.class))) @RequestPart(name = "documentReference", required = false) DocumentReferenceDTO documentReferenceDTO,
            @PathVariable(API_ENGINE_ID_VAR) String engineId,
            @PathVariable(API_OBJECT_ID_VAR) String objectId,
            @RequestPart("file") MultipartFile file,
            @Parameter(description = "Best-effort report of removed resources in Composition.text; removes all OperationOutcome entries only after successful reporting", schema = @Schema(defaultValue = "false")) @RequestParam(name = "includeRemovalReport", defaultValue = "false") boolean includeRemovalReport)
            throws IOException;

    @PostMapping(API_TRANSFORM_UPDATE)
    @Operation(summary = "Generazione bundle tramite FHIR Mapping Engine", description = "Generazione bundle tramite FHIR Mapping Engine.")
    @ApiResponse(content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = TransformResDTO.class)))
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Trasformazione in bundle", content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = TransformResDTO.class))),
            @ApiResponse(responseCode = "201", description = "Presa in carico eseguita con successo", content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = TransformResDTO.class))),
            @ApiResponse(responseCode = "400", description = "Bad Request", content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ErrorResponseDTO.class))),
            @ApiResponse(responseCode = "500", description = "Internal Server Error", content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ErrorResponseDTO.class))) })
    TransformResDTO updateDocumentReference(@RequestBody UpdateDocumentReferenceRequestDTO updateResourceDto,
            HttpServletRequest request);

    @Operation(summary = "Conversione Bundle DOCUMENT to TRANSACTION", description = """
            Converte un Bundle FHIR di tipo DOCUMENT in un Bundle FHIR di tipo TRANSACTION.
            Il body deve contenere un Bundle FHIR valido in formato JSON, con resourceType = "Bundle" e type = "document"
            """)
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Conversione eseguita con successo. Ritorna un Bundle FHIR di tipo TRANSACTION.", content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = String.class))),
            @ApiResponse(responseCode = "400", description = "Errore di validazione o formato non valido del Bundle in input.", content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ErrorResponseDTO.class))),
            @ApiResponse(responseCode = "500", description = "Errore interno durante la conversione del Bundle.", content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ErrorResponseDTO.class)))
    })
    @PostMapping(path = "transform/document-to-transaction", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<TransformResDTO> convertDocumentToTransaction(@RequestBody FhirDocumentDTO fhirResourceDTO,
            HttpServletRequest request) throws IOException;

    @Operation(summary = "Aggiunge DocumentReference a Bundle", description = """
            Aggiunge sezione DocumentReference in bundle json.
            """)
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Conversione eseguita con successo. Ritorna un Bundle FHIR di tipo TRANSACTION.", content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = String.class))),
            @ApiResponse(responseCode = "400", description = "Errore di validazione o formato non valido del Bundle in input.", content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ErrorResponseDTO.class))),
            @ApiResponse(responseCode = "500", description = "Errore interno durante la conversione del Bundle.", content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ErrorResponseDTO.class)))
    })
    @PostMapping(path = "transform/add-document-reference", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<TransformResDTO> addDocumentReferenceToBundle(@RequestBody FhirDocumentDTO fhirDocumentDTO)
            throws IOException;

    @PostMapping(API_TRANSFORM_BY_OBJ_NO_ENGINE)
	@Operation(summary = "Generazione bundle tramite FHIR Mapping Engine", description = "Generazione bundle tramite FHIR Mapping Engine senza la necessità di specificare in ingresso l'engineId e transformId.")
	@ApiResponse(content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = TransformResDTO.class)))
	@ApiResponses(value = { @ApiResponse(responseCode = "200", description = "Trasformazione in bundle", content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = TransformResDTO.class))),
			@ApiResponse(responseCode = "201", description = "Presa in carico eseguita con successo", content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = TransformResDTO.class))),
			@ApiResponse(responseCode = "400", description = "Bad Request", content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ErrorResponseDTO.class))),
			@ApiResponse(responseCode = "500", description = "Internal Server Error", content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ErrorResponseDTO.class))) })
	TransformResDTO convertCDAToBundleWithoutEngine(@RequestBody FhirResourceNoEngineDTO fhirResourceDTO,HttpServletRequest request);

    @PostMapping(path = API_VALIDATE_BUNDLE, consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Validazione Bundle FHIR", description = """
            Valida un Bundle FHIR in formato JSON, senza trasformazione da CDA.
            Il body deve contenere il Bundle FHIR (resourceType = "Bundle").
            Se il parametro validations non viene valorizzato, vengono eseguite NORMATIVE_R4_IG (profili della IG italiana) e TRAVERSABILITY.
            """)
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Esito delle validazioni richieste", content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = TransformResDTO.class))),
            @ApiResponse(responseCode = "400", description = "Bad Request", content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ErrorResponseDTO.class))),
            @ApiResponse(responseCode = "500", description = "Internal Server Error", content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ErrorResponseDTO.class))) })
    TransformResDTO validateBundle(
            @Parameter(description = "Lista opzionale di tipi di validazione da eseguire sul bundle (NORMATIVE_R4, NORMATIVE_R4_IG, TRAVERSABILITY). Se assente: NORMATIVE_R4_IG e TRAVERSABILITY.", required = false) @RequestParam(name = "validations", required = false) List<ValidationType> validations,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(description = "Bundle FHIR in formato JSON", required = true) @RequestBody(required = false) String bundleJson);

}
