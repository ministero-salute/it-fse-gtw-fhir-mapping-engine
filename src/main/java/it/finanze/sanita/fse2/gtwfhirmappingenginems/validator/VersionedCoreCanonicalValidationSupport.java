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

import org.hl7.fhir.common.hapi.validation.support.BaseValidationSupport;
import org.hl7.fhir.instance.model.api.IBaseResource;

import ca.uhn.fhir.context.FhirContext;
import ca.uhn.fhir.context.support.IValidationSupport;

/**
 * Resolves FHIR core canonicals pinned to the R4 version (e.g.
 * {@code http://hl7.org/fhir/StructureDefinition/Substance|4.0.1}), as used by
 * Implementation Guide profiles, against the unversioned core definitions.
 */
class VersionedCoreCanonicalValidationSupport extends BaseValidationSupport {

	private static final String CORE_PREFIX = "http://hl7.org/fhir/";
	private static final String R4_VERSION_SUFFIX = "|4.0.1";

	private final IValidationSupport core;

	VersionedCoreCanonicalValidationSupport(FhirContext fhirContext, IValidationSupport core) {
		super(fhirContext);
		this.core = core;
	}

	@Override
	public String getName() {
		return "VersionedCoreCanonicalValidationSupport";
	}

	@Override
	public IBaseResource fetchStructureDefinition(String url) {
		String unversioned = unversioned(url);
		return unversioned == null ? null : core.fetchStructureDefinition(unversioned);
	}

	@Override
	public <T extends IBaseResource> T fetchResource(Class<T> clazz, String uri) {
		String unversioned = unversioned(uri);
		return unversioned == null ? null : core.fetchResource(clazz, unversioned);
	}

	static String unversioned(String url) {
		if (url == null || !url.startsWith(CORE_PREFIX) || !url.endsWith(R4_VERSION_SUFFIX)) {
			return null;
		}
		return url.substring(0, url.length() - R4_VERSION_SUFFIX.length());
	}
}
