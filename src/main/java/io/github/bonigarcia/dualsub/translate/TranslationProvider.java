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
package io.github.bonigarcia.dualsub.translate;

/**
 * Translation providers supported by DualSub.
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
public enum TranslationProvider {

	LOCAL("Firefox Translations (local)", false,
			"https://github.com/mozilla/translations", "localKey"),
	DEEPL("DeepL", true, "https://www.deepl.com/pro-api", "deeplKey"),
	LIBRETRANSLATE("LibreTranslate", false,
			"https://github.com/LibreTranslate/LibreTranslate",
			"libreTranslateKey");

	public static final TranslationProvider DEFAULT = LOCAL;
	public static final String PROVIDER_PREFERENCE = "translationProvider";
	public static final String LIBRETRANSLATE_URL_PREFERENCE = "libreTranslateUrl";
	public static final String LIBRETRANSLATE_DEFAULT_URL = "https://libretranslate.com";

	private final String label;
	private final boolean keyRequired;
	private final String helpUrl;
	private final String keyPreference;

	TranslationProvider(String label, boolean keyRequired, String helpUrl,
			String keyPreference) {
		this.label = label;
		this.keyRequired = keyRequired;
		this.helpUrl = helpUrl;
		this.keyPreference = keyPreference;
	}

	public String getLabel() {
		return label;
	}

	public boolean isKeyRequired() {
		return keyRequired;
	}

	public String getHelpUrl() {
		return helpUrl;
	}

	/**
	 * @return name of the preference used to store the key of this provider
	 */
	public String getKeyPreference() {
		return keyPreference;
	}

	public static TranslationProvider fromName(String name) {
		for (TranslationProvider provider : values()) {
			if (provider.name().equalsIgnoreCase(name)) {
				return provider;
			}
		}
		return DEFAULT;
	}

	@Override
	public String toString() {
		return label;
	}

}
