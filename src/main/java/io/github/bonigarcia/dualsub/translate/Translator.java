/*
 * (C) Copyright 2014 Boni Garcia (https://bonigarcia.dev/)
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

import java.util.Collections;
import java.util.List;
import java.util.prefs.Preferences;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.github.bonigarcia.dualsub.translate.local.LocalTranslationService;

/**
 * Translator. It delegates to the translation service selected by the user in
 * the preferences (the local translation by default).
 *
 * @author Boni Garcia
 * @since 1.0.0
 */
public class Translator {

	private static final Logger log = LoggerFactory.getLogger(Translator.class);

	private static Translator singleton = null;

	private TranslationService service;

	public static synchronized Translator getInstance() {
		if (singleton == null) {
			singleton = new Translator();
		}
		return singleton;
	}

	public String translate(String text, String languageFrom,
			String languageTo) {
		return translate(Collections.singletonList(text), languageFrom,
				languageTo).get(0);
	}

	public List<String> translate(List<String> text, String languageFrom,
			String languageTo) {
		List<String> out = getService().translate(text, languageFrom,
				languageTo);
		log.trace("Translating {} [{}] to [{}] ... result={}", text,
				languageFrom, languageTo, out);
		return out;
	}

	public int getMaxBatch() {
		return getService().getMaxBatch();
	}

	public void setPreferences(Preferences preferences) {
		this.service = createService(preferences);
	}

	public void setService(TranslationService service) {
		this.service = service;
	}

	public TranslationService getService() {
		if (service == null) {
			throw new TranslationException("Translation service not configured");
		}
		return service;
	}

	/**
	 * @return the selected provider; a provider that needs a key that was
	 *         never given (e.g. DeepL selected by older versions of DualSub)
	 *         gives the local translation, which needs nothing
	 */
	public static TranslationProvider getProvider(Preferences preferences) {
		TranslationProvider provider = TranslationProvider.fromName(
				preferences.get(TranslationProvider.PROVIDER_PREFERENCE,
						TranslationProvider.DEFAULT.name()));
		if (provider.isKeyRequired() && getKey(preferences, provider).isEmpty()) {
			return TranslationProvider.LOCAL;
		}
		return provider;
	}

	public static String getKey(Preferences preferences,
			TranslationProvider provider) {
		return preferences.get(provider.getKeyPreference(), "").trim();
	}

	public static String getLibreTranslateUrl(Preferences preferences) {
		return preferences.get(TranslationProvider.LIBRETRANSLATE_URL_PREFERENCE,
				TranslationProvider.LIBRETRANSLATE_DEFAULT_URL).trim();
	}

	/**
	 * @return true if the selected provider has all the information it needs
	 *         (i.e., the key, when it is required)
	 */
	public static boolean isConfigured(Preferences preferences) {
		TranslationProvider provider = getProvider(preferences);
		if (provider == TranslationProvider.LOCAL) {
			return true;
		}
		if (provider.isKeyRequired()) {
			return !getKey(preferences, provider).isEmpty();
		}
		return provider != TranslationProvider.LIBRETRANSLATE
				|| !getLibreTranslateUrl(preferences).isEmpty();
	}

	public static TranslationService createService(Preferences preferences) {
		TranslationProvider provider = getProvider(preferences);
		String key = getKey(preferences, provider);
		switch (provider) {
		case LOCAL:
			return LocalTranslationService.getInstance();
		case LIBRETRANSLATE:
			return new LibreTranslateService(getLibreTranslateUrl(preferences),
					key);
		case DEEPL:
		default:
			return new DeepLService(key);
		}
	}
}
