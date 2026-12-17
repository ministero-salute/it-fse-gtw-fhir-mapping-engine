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
package it.finanze.sanita.fse2.gtwfhirmappingenginems.enums;

/**
 * Validation types supported for FHIR Bundle data quality and normative validation.
 */
public enum ValidationType {
	/** FHIR R4 core validation performed against normative R4 specifications. */
	NORMATIVE_R4,

	/** FHIR R4 validation against the Italian Implementation Guide profiles (it.core, lab-report). */
	NORMATIVE_R4_IG,

	/**
	 * Verifies that Bundle resources are reachable by traversing references from the first DocumentReference
	 * or, for document Bundles without one, from the Composition.
	 */
	TRAVERSABILITY
}
