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

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.context.annotation.ScopedProxyMode;
import org.springframework.stereotype.Component;

import ca.uhn.fhir.context.FhirContext;
import it.finanze.sanita.fse2.gtwfhirmappingenginems.enums.ValidationType;

/**
 * FHIR R4 validation against the Italian Implementation Guides (core plus IG packages loaded from the
 * classpath). Used by the FHIR Diretto flow.
 */
@Component
@Scope(value = ConfigurableBeanFactory.SCOPE_SINGLETON, proxyMode = ScopedProxyMode.TARGET_CLASS)
public class NormativeR4IgValidationRule extends AbstractNormativeR4ValidationRule {

	/** Implementation Guide packages (npm tgz), in dependency order. */
	public static final String DEFAULT_IG_PACKAGES = "classpath:fhir-packages/hl7.terminology.r4-7.4.0.tgz,"
			+ "classpath:fhir-packages/hl7.fhir.uv.extensions.r4-5.4.0.tgz,"
			+ "classpath:fhir-packages/hl7.fhir.uv.xver-r5.r4-0.1.0-subset.tgz,"
			+ "classpath:fhir-packages/hl7.fhir.uv.ips-1.1.0.tgz,"
			+ "classpath:fhir-packages/hl7.fhir.eu.extensions.r4-1.3.0.tgz,"
			+ "classpath:fhir-packages/hl7.fhir.eu.base-2.0.0.tgz,"
			+ "classpath:fhir-packages/hl7.fhir.eu.laboratory-2.0.0.tgz,"
			+ "classpath:fhir-packages/hl7.fhir.it.core-0.2.0.tgz,"
			+ "classpath:fhir-packages/hl7.fhir.it.lab-report-0.2.0.tgz";

	public NormativeR4IgValidationRule(FhirContext fhirContext) {
		this(fhirContext, List.of(DEFAULT_IG_PACKAGES.split(",")));
	}

	@Autowired
	public NormativeR4IgValidationRule(FhirContext fhirContext,
			@Value("${validation.normative-r4-ig.packages:" + DEFAULT_IG_PACKAGES + "}") List<String> igPackages) {
		super(fhirContext, igPackages);
	}

	@Override
	public ValidationType type() {
		return ValidationType.NORMATIVE_R4_IG;
	}

}
