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
package io.github.bonigarcia.dualsub.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;

import io.github.bonigarcia.dualsub.translate.DeepLService;
import io.github.bonigarcia.dualsub.translate.Language;
import io.github.bonigarcia.dualsub.translate.LibreTranslateService;
import io.github.bonigarcia.dualsub.translate.TranslationException;

/**
 * Translation services, tested against a local fake server (and against the
 * real DeepL service when the environment variable DEEPL_KEY is defined).
 *
 * @author Boni Garcia
 * @since 1.0.0
 */
public class TestTranslation {

	private HttpServer server;
	private String baseUrl;
	private final AtomicReference<String> requestBody = new AtomicReference<>();
	private final AtomicReference<String> requestAuth = new AtomicReference<>();
	private volatile int status = 200;
	private volatile String responseBody = "";

	@BeforeEach
	public void startServer() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/", exchange -> {
			requestBody.set(new String(exchange.getRequestBody().readAllBytes(),
					StandardCharsets.UTF_8));
			requestAuth.set(
					exchange.getRequestHeaders().getFirst("Authorization"));
			byte[] response = responseBody.getBytes(StandardCharsets.UTF_8);
			exchange.getResponseHeaders().add("Content-Type",
					"application/json");
			exchange.sendResponseHeaders(status, response.length);
			try (OutputStream os = exchange.getResponseBody()) {
				os.write(response);
			}
		});
		server.start();
		baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
	}

	@AfterEach
	public void stopServer() {
		server.stop(0);
	}

	@Test
	public void testDeepL() {
		responseBody = "{\"translations\":[{\"detected_source_language\":\"EN\",\"text\":\"Hola\"},"
				+ "{\"detected_source_language\":\"EN\",\"text\":\"Adiós\"}]}";
		DeepLService deepL = new DeepLService("my-key:fx", baseUrl);
		List<String> out = deepL.translate(Arrays.asList("Hello", "Bye"),
				Language.ENGLISH, Language.SPANISH);

		assertEquals(Arrays.asList("Hola", "Adiós"), out);
		assertEquals("DeepL-Auth-Key my-key:fx", requestAuth.get());
		JsonObject request = JsonParser.parseString(requestBody.get())
				.getAsJsonObject();
		assertEquals("EN", request.get("source_lang").getAsString());
		assertEquals("ES", request.get("target_lang").getAsString());
		assertEquals(2, request.getAsJsonArray("text").size());
	}

	@Test
	public void testDeepLLanguageVariants() {
		responseBody = "{\"translations\":[{\"text\":\"x\"}]}";
		new DeepLService("key", baseUrl).translate(Arrays.asList("x"), "zh-cn",
				"en");
		JsonObject request = JsonParser.parseString(requestBody.get())
				.getAsJsonObject();
		assertEquals("ZH", request.get("source_lang").getAsString());
		assertEquals("EN-US", request.get("target_lang").getAsString());
	}

	@Test
	public void testDeepLWrongKey() {
		status = 403;
		responseBody = "{\"message\":\"Wrong key\"}";
		TranslationException e = assertThrows(TranslationException.class,
				() -> new DeepLService("bad", baseUrl)
						.translate(Arrays.asList("Hello"), "en", "es"));
		assertTrue(e.getMessage().contains("403"), e.getMessage());
	}

	@Test
	public void testDeepLWithoutKey() {
		assertThrows(TranslationException.class, () -> new DeepLService(""));
	}

	@Test
	public void testDeepLEndpointDependsOnKey() {
		// No request is sent: just check that the service can be built
		new DeepLService("free-key:fx");
		new DeepLService("pro-key");
	}

	@Test
	public void testLibreTranslate() {
		responseBody = "{\"translatedText\":[\"Hola\",\"Adiós\"]}";
		LibreTranslateService libre = new LibreTranslateService(baseUrl + "/",
				"");
		List<String> out = libre.translate(Arrays.asList("Hello", "Bye"),
				Language.ENGLISH, Language.SPANISH);

		assertEquals(Arrays.asList("Hola", "Adiós"), out);
		JsonObject request = JsonParser.parseString(requestBody.get())
				.getAsJsonObject();
		assertEquals("en", request.get("source").getAsString());
		assertEquals("es", request.get("target").getAsString());
		assertEquals("text", request.get("format").getAsString());
		assertFalse(request.has("api_key"));
	}

	@Test
	public void testLibreTranslateWithKeyAndError() {
		status = 400;
		responseBody = "{\"error\":\"zz is not supported\"}";
		TranslationException e = assertThrows(TranslationException.class,
				() -> new LibreTranslateService(baseUrl, "secret")
						.translate(Arrays.asList("Hello"), "en", "zz"));
		assertTrue(e.getMessage().contains("zz is not supported"),
				e.getMessage());
		JsonObject request = JsonParser.parseString(requestBody.get())
				.getAsJsonObject();
		assertEquals("secret", request.get("api_key").getAsString());
	}

	@Test
	@EnabledIfEnvironmentVariable(named = "DEEPL_KEY", matches = ".+")
	public void testRealDeepL() {
		DeepLService deepL = new DeepLService(System.getenv("DEEPL_KEY"));
		List<String> out = deepL.translate(
				Arrays.asList("Our story starts with the beginning of the universe."),
				Language.ENGLISH, Language.SPANISH);
		assertEquals(1, out.size());
		assertFalse(out.get(0).isEmpty());
	}

}
