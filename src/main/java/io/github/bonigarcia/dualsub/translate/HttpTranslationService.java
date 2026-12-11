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

import java.io.IOException;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Base class for translation services based on a JSON REST API.
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
public abstract class HttpTranslationService implements TranslationService {

	private static final Logger log = LoggerFactory
			.getLogger(HttpTranslationService.class);

	private static final Duration TIMEOUT = Duration.ofSeconds(60);

	protected static final Gson GSON = new Gson();

	private final HttpClient httpClient = HttpClient.newBuilder()
			.proxy(ProxySelector.getDefault()).connectTimeout(TIMEOUT)
			.followRedirects(HttpClient.Redirect.NORMAL).build();

	protected JsonElement postJson(String url, Object body,
			Map<String, String> headers) {
		String json = GSON.toJson(body);
		HttpRequest.Builder builder;
		try {
			builder = HttpRequest.newBuilder(URI.create(url));
		} catch (IllegalArgumentException e) {
			throw new TranslationException("Wrong URL: " + url, e);
		}
		builder.timeout(TIMEOUT).header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(json,
						StandardCharsets.UTF_8));
		for (Map.Entry<String, String> header : headers.entrySet()) {
			builder.header(header.getKey(), header.getValue());
		}

		HttpResponse<String> response;
		try {
			response = httpClient.send(builder.build(),
					HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
		} catch (IOException e) {
			throw new TranslationException("Error connecting with " + getName()
					+ ": " + e.getMessage(), e);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new TranslationException(
					"Translation with " + getName() + " interrupted", e);
		}

		int status = response.statusCode();
		log.trace("{} response {}: {}", getName(), status, response.body());
		if (status < 200 || status >= 300) {
			throw new TranslationException(getName() + " error (HTTP " + status
					+ "): " + errorMessage(status, response.body()));
		}
		try {
			return JsonParser.parseString(response.body());
		} catch (RuntimeException e) {
			throw new TranslationException(
					"Unexpected response from " + getName(), e);
		}
	}

	protected String errorMessage(int status, String body) {
		switch (status) {
		case 401:
		case 403:
			return "the key is not valid";
		case 429:
			return "too many requests, try again later";
		case 456:
			return "translation quota exceeded";
		default:
			break;
		}
		try {
			JsonElement json = JsonParser.parseString(body);
			if (json.isJsonObject()) {
				JsonObject object = json.getAsJsonObject();
				for (String field : new String[] { "message", "error" }) {
					JsonElement value = object.get(field);
					if (value != null && value.isJsonPrimitive()) {
						return value.getAsString();
					}
				}
			}
		} catch (RuntimeException e) {
			// Not JSON: use raw body
		}
		return body;
	}

	protected abstract String getName();

	protected static String trimSlash(String url) {
		String out = url.trim();
		while (out.endsWith("/")) {
			out = out.substring(0, out.length() - 1);
		}
		return out;
	}

}
