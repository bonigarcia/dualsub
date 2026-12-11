/*
 * (C) Copyright 2026 Boni Garcia (https://bonigarcia.dev/)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package io.github.bonigarcia.dualsub.gui;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import io.github.bonigarcia.dualsub.util.I18N;

/**
 * Names of languages, given their ISO 639-1 (two letters) or ISO 639-2 (three
 * letters, as in MKV files) codes.
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
final class Languages {

	private static final Map<String, String> TWO_LETTERS = new HashMap<String, String>();

	static {
		for (String code : Locale.getISOLanguages()) {
			try {
				TWO_LETTERS.put(new Locale(code).getISO3Language(), code);
			} catch (RuntimeException e) {
				// No three-letter code
			}
		}
		// Bibliographic codes (ISO 639-2/B), used by Matroska
		String[][] bibliographic = { { "alb", "sq" }, { "arm", "hy" },
				{ "baq", "eu" }, { "bur", "my" }, { "chi", "zh" },
				{ "cze", "cs" }, { "dut", "nl" }, { "fre", "fr" },
				{ "geo", "ka" }, { "ger", "de" }, { "gre", "el" },
				{ "ice", "is" }, { "mac", "mk" }, { "mao", "mi" },
				{ "may", "ms" }, { "per", "fa" }, { "rum", "ro" },
				{ "slo", "sk" }, { "tib", "bo" }, { "wel", "cy" } };
		for (String[] pair : bibliographic) {
			TWO_LETTERS.put(pair[0], pair[1]);
		}
	}

	private Languages() {
	}

	/**
	 * @return two-letter code of a language (e.g. "es" for "spa"), or null
	 *         if it is unknown
	 */
	static String twoLetters(String code) {
		if (code == null || code.isEmpty() || code.equals("und")) {
			return null;
		}
		String lower = code.toLowerCase(Locale.ROOT);
		int dash = lower.indexOf('-');
		if (dash > 0) {
			lower = lower.substring(0, dash);
		}
		if (lower.length() == 2) {
			return lower;
		}
		return TWO_LETTERS.get(lower);
	}

	/**
	 * @return name of the language in the language of the interface (e.g.
	 *         "Spanish" for "spa"), or the code if it is unknown
	 */
	static String name(String code) {
		if (code == null || code.isEmpty() || code.equals("und")) {
			return "?";
		}
		String two = twoLetters(code);
		Locale locale = Locale.forLanguageTag(
				two != null && code.length() == 3 ? two : code);
		String name = locale.getDisplayName(I18N.getLocale());
		if (name.isEmpty() || name.equalsIgnoreCase(code)) {
			return code;
		}
		return Character.toUpperCase(name.charAt(0)) + name.substring(1);
	}

}
