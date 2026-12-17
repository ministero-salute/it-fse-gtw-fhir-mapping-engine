/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * 
 * Copyright (C) 2023 Ministero della Salute
 * 
 * This program is free software: you can redistribute it and/or modify it under the terms of the GNU Affero General Public License as published by the Free Software Foundation, either version 3 of the License, or (at your option) any later version.
 * 
 * This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU Affero General Public License for more details.
 * 
 * You should have received a copy of the GNU Affero General Public License along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package it.finanze.sanita.fse2.gtwfhirmappingenginems.validator;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.hl7.fhir.common.hapi.validation.support.CommonCodeSystemsTerminologyService;
import org.hl7.fhir.common.hapi.validation.support.InMemoryTerminologyServerValidationSupport;
import org.hl7.fhir.common.hapi.validation.support.NpmPackageValidationSupport;
import org.hl7.fhir.common.hapi.validation.support.SnapshotGeneratingValidationSupport;
import org.hl7.fhir.common.hapi.validation.support.UnknownCodeSystemWarningValidationSupport;
import org.hl7.fhir.common.hapi.validation.support.ValidationSupportChain;
import org.hl7.fhir.common.hapi.validation.validator.FhirInstanceValidator;
import org.springframework.boot.context.event.ApplicationStartedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;

import ca.uhn.fhir.context.FhirContext;
import ca.uhn.fhir.context.support.DefaultProfileValidationSupport;
import ca.uhn.fhir.context.support.IValidationSupport;
import ca.uhn.fhir.validation.FhirValidator;
import ca.uhn.fhir.validation.ResultSeverityEnum;
import ca.uhn.fhir.validation.ValidationResult;
import it.finanze.sanita.fse2.gtwfhirmappingenginems.config.EngineCFG;
import it.finanze.sanita.fse2.gtwfhirmappingenginems.dto.ValidationIssueDTO;
import it.finanze.sanita.fse2.gtwfhirmappingenginems.exception.engine.EngineInitException;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

/**
 * FHIR R4 instance validation. Subclasses choose the conformance resources: FHIR core only, or core plus
 * Implementation Guide packages.
 */
@Slf4j
public abstract class AbstractNormativeR4ValidationRule implements ValidationRule {

	private final FhirContext fhirContext;
	private final List<String> igPackages;
	private final AtomicReference<FhirValidator> validator = new AtomicReference<>();

	@Getter
	private volatile boolean initializing;

	@Getter
	private volatile boolean initialized;

	protected AbstractNormativeR4ValidationRule(FhirContext fhirContext, List<String> igPackages) {
		this.fhirContext = fhirContext;
		this.igPackages = igPackages == null ? List.of() : igPackages.stream()
				.map(String::trim).filter(path -> !path.isEmpty()).toList();
	}

	@Async(EngineCFG.VALIDATOR_EXECUTOR)
	@EventListener(ApplicationStartedEvent.class)
	public synchronized void initialize() {
		if (initialized) {
			return;
		}

		initializing = true;
		initialized = false;
		try {
			List<IValidationSupport> supports = new ArrayList<>();
			DefaultProfileValidationSupport core = new DefaultProfileValidationSupport(fhirContext);
			supports.add(core);
			if (!igPackages.isEmpty()) {
				supports.add(loadIgPackages());
				// IG profiles reference core definitions with a pinned version (e.g. "...|4.0.1").
				supports.add(new VersionedCoreCanonicalValidationSupport(fhirContext, core));
				// IG profiles may be published as differentials only.
				supports.add(new SnapshotGeneratingValidationSupport(fhirContext));
			}
			supports.add(new InMemoryTerminologyServerValidationSupport(fhirContext));
			supports.add(new CommonCodeSystemsTerminologyService(fhirContext));
			if (!igPackages.isEmpty()) {
				// External code systems (LOINC, SNOMED CT) are not available offline: report them as warnings.
				UnknownCodeSystemWarningValidationSupport unknownCodeSystems = new UnknownCodeSystemWarningValidationSupport(fhirContext);
				unknownCodeSystems.setNonExistentCodeSystemSeverity(IValidationSupport.IssueSeverity.WARNING);
				supports.add(unknownCodeSystems);
			}
			ValidationSupportChain supportChain = new ValidationSupportChain(
					supports.toArray(IValidationSupport[]::new));
			FhirValidator r4Validator = fhirContext.newValidator();
			r4Validator.registerValidatorModule(new FhirInstanceValidator(supportChain));
			validator.set(r4Validator);
			initialized = true;
			log.info("{} validation engine initialization completed", type());
		} catch (Exception exception) {
			validator.set(null);
			log.error("Unable to initialize the {} validation engine", type(), exception);
		} finally {
			initializing = false;
		}
	}

	private NpmPackageValidationSupport loadIgPackages() throws IOException {
		NpmPackageValidationSupport packages = new NpmPackageValidationSupport(fhirContext);
		for (String path : igPackages) {
			packages.loadPackageFromClasspath(path);
			log.info("Loaded FHIR Implementation Guide package {}", path);
		}
		return packages;
	}

	@Override
	public List<ValidationIssueDTO> validate(ValidationContext context) {

		// Read the safely published validator once; readiness and use share the same snapshot.
		FhirValidator currentValidator = validator.get();
		if (currentValidator == null) {
			throw new EngineInitException("The normative R4 validation engine is not ready");
		}

		try {
			// Atomic publication does not protect mutable state inside the validator modules.
			ValidationResult result;
			synchronized (currentValidator) {
				result = currentValidator.validateWithResult(context.json());
			}
			// Retain warnings for diagnostics; only ERROR and FATAL affect validity.
			return result.getMessages().stream()
					.filter(message -> message.getSeverity() == ResultSeverityEnum.WARNING
							|| message.getSeverity() == ResultSeverityEnum.ERROR
							|| message.getSeverity() == ResultSeverityEnum.FATAL)
					.map(message -> new ValidationIssueDTO(message.getSeverity().name(),
							"INVALID",
							message.getLocationString() == null ? List.of() : List.of(message.getLocationString()),
							message.getMessage()))
					.toList();
		} catch (Exception exception) {
			throw new IllegalStateException("Unable to perform normative R4 validation", exception);
		}

	}

}
