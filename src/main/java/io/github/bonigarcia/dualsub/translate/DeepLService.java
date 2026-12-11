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

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * Translation using the DeepL API (https://developers.deepl.com/). Free keys
 * (ending in ":fx") use the free endpoint, other keys the Pro endpoint.
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
public class DeepLService extends HttpTranslationService {

	public static final String FREE_URL = "https://api-free.deepl.com";
	public static final String PRO_URL = "https://api.deepl.com";

	// DeepL accepts at most 50 texts per request
	private static final int MAX_BATCH = 50;

	private final String key;
	private final String baseUrl;

	public DeepLService(String key) {
		this(key, null);
	}

	/**
	 * @param key
	 *            DeepL authentication key
	 * @param baseUrl
	 *            URL of the API (null to choose it depending on the key)
	 */
	public DeepLService(String key, String baseUrl) {
		if (key == null || key.trim().isEmpty()) {
			throw new TranslationException("Key for DeepL not defined");
		}
		this.key = key.trim();
		if (baseUrl == null) {
			baseUrl = this.key.endsWith(":fx") ? FREE_URL : PRO_URL;
		}
		this.baseUrl = trimSlash(baseUrl);
	}

	@Override
	public List<String> translate(List<String> texts, String languageFrom,
			String languageTo) {
		if (texts.isEmpty()) {
			return Collections.emptyList();
		}
		JsonObject body = new JsonObject();
		JsonArray textArray = new JsonArray();
		for (String text : texts) {
			textArray.add(text);
		}
		body.add("text", textArray);
		body.addProperty("source_lang", sourceLanguage(languageFrom));
		body.addProperty("target_lang", targetLanguage(languageTo));

		Map<String, String> headers = new LinkedHashMap<String, String>();
		headers.put("Authorization", "DeepL-Auth-Key " + key);

		JsonElement response = postJson(baseUrl + "/v2/translate", body,
				headers);
		List<String> out = new ArrayList<String>();
		try {
			for (JsonElement translation : response.getAsJsonObject()
					.getAsJsonArray("translations")) {
				out.add(translation.getAsJsonObject().get("text")
						.getAsString());
			}
		} catch (RuntimeException e) {
			throw new TranslationException("Unexpected response from DeepL",
					e);
		}
		if (out.size() != texts.size()) {
			throw new TranslationException("DeepL returned " + out.size()
					+ " translations for " + texts.size() + " texts");
		}
		return out;
	}

	static String sourceLanguage(String language) {
		String lang = language.toLowerCase(Locale.ROOT);
		switch (lang) {
		case "zh-cn":
		case "zh-tw":
			return "ZH";
		default:
			return commonLanguage(lang);
		}
	}

	static String targetLanguage(String language) {
		String lang = language.toLowerCase(Locale.ROOT);
		switch (lang) {
		case "en":
			return "EN-US";
		case "pt":
			return "PT-PT";
		case "zh-cn":
			return "ZH-HANS";
		case "zh-tw":
			return "ZH-HANT";
		default:
			return commonLanguage(lang);
		}
	}

	private static String commonLanguage(String lang) {
		switch (lang) {
		case "iw":
			return "HE";
		case "no":
			return "NB";
		case "jw":
			return "JV";
		default:
			return lang.toUpperCase(Locale.ROOT);
		}
	}

	@Override
	public int getMaxBatch() {
		return MAX_BATCH;
	}

	@Override
	protected String getName() {
		return "DeepL";
	}

}
