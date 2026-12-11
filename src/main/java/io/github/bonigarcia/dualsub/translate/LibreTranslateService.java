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
import java.util.List;
import java.util.Locale;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * Translation using a LibreTranslate server
 * (https://github.com/LibreTranslate/LibreTranslate), either self-hosted or a
 * public instance. The key is optional (depending on the server).
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
public class LibreTranslateService extends HttpTranslationService {

	private static final int MAX_BATCH = 25;

	private final String url;
	private final String key;

	public LibreTranslateService(String url, String key) {
		if (url == null || url.trim().isEmpty()) {
			url = TranslationProvider.LIBRETRANSLATE_DEFAULT_URL;
		}
		this.url = trimSlash(url);
		this.key = key == null ? "" : key.trim();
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
		body.add("q", textArray);
		body.addProperty("source", language(languageFrom));
		body.addProperty("target", language(languageTo));
		body.addProperty("format", "text");
		if (!key.isEmpty()) {
			body.addProperty("api_key", key);
		}

		JsonElement response = postJson(url + "/translate", body,
				Collections.<String, String> emptyMap());
		List<String> out = new ArrayList<String>();
		try {
			JsonElement translated = response.getAsJsonObject()
					.get("translatedText");
			if (translated.isJsonArray()) {
				for (JsonElement text : translated.getAsJsonArray()) {
					out.add(text.getAsString());
				}
			} else {
				out.add(translated.getAsString());
			}
		} catch (RuntimeException e) {
			throw new TranslationException(
					"Unexpected response from LibreTranslate", e);
		}
		if (out.size() != texts.size()) {
			throw new TranslationException("LibreTranslate returned "
					+ out.size() + " translations for " + texts.size()
					+ " texts");
		}
		return out;
	}

	static String language(String language) {
		String lang = language.toLowerCase(Locale.ROOT);
		switch (lang) {
		case "zh-cn":
			return "zh-Hans";
		case "zh-tw":
			return "zh-Hant";
		case "iw":
			return "he";
		case "no":
			return "nb";
		case "jw":
			return "jv";
		default:
			return lang;
		}
	}

	@Override
	public int getMaxBatch() {
		return MAX_BATCH;
	}

	@Override
	protected String getName() {
		return "LibreTranslate";
	}

}
