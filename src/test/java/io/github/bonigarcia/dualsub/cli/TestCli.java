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
package io.github.bonigarcia.dualsub.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.sun.net.httpserver.HttpServer;

import picocli.CommandLine;

/**
 * Command line interface.
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
public class TestCli {

	private static final String EN = "1\n00:00:01,000 --> 00:00:03,000\nHello\n\n"
			+ "2\n00:00:04,000 --> 00:00:05,000\nBye\n";
	private static final String ES = "WEBVTT\n\n00:01.000 --> 00:03.000\nHola\n\n"
			+ "00:04.000 --> 00:05.000\nAdiós\n";

	@TempDir
	Path tempDir;

	private final StringWriter out = new StringWriter();
	private final StringWriter err = new StringWriter();

	private int run(String... args) {
		DualSubCli cli = new DualSubCli();
		// Fixed width per character (independent of the installed fonts)
		cli.measurer = text -> text.length() * 10;
		CommandLine commandLine = DualSubCli.newCommandLine(cli);
		commandLine.setOut(new PrintWriter(out));
		commandLine.setErr(new PrintWriter(err));
		return commandLine.execute(args);
	}

	private Path write(String name, String content) throws IOException {
		Path file = tempDir.resolve(name);
		Files.write(file, content.getBytes(StandardCharsets.UTF_8));
		return file;
	}

	private String read(Path file) throws IOException {
		return new String(Files.readAllBytes(file), StandardCharsets.UTF_8)
				.replace("\r\n", "\n");
	}

	@Test
	public void testMergeSrtAndVtt() throws IOException {
		Path en = write("movie.en.srt", EN);
		Path es = write("movie.es.vtt", ES);
		assertEquals(0, run(en.toString(), es.toString()), err.toString());

		Path merged = tempDir.resolve("movie.srt");
		assertTrue(Files.exists(merged), out.toString());
		String content = read(merged);
		assertTrue(content.contains("Hello\nHola"), content);
		assertTrue(content.contains("Bye\nAdiós"), content);
	}

	@Test
	public void testOptions() throws IOException {
		Path en = write("a.srt", EN);
		Path es = write("b.vtt", ES);
		Path output = tempDir.resolve("out.srt");
		assertEquals(0, run("-o", output.toString(), "--embed-font",
				"--size", "28", "--bottom-size", "20", "--top-color",
				"#ffff00", "--bottom-delay", "-0.5", "--persistence", "0", "--sync", "bottom",
				en.toString(), es.toString()), err.toString());

		String content = read(output);
		assertTrue(content.contains(
				"<font face=\"Arial\" size=\"28\" color=\"#ffff00\">Hello</font>"),
				content);
		assertTrue(content.contains("<font face=\"Arial\" size=\"20\">Hola</font>"),
				content);
		// The timing of the bottom subtitle (advanced half a second)
		assertTrue(content.contains("00:00:00,500 --> 00:00:02,500"), content);
	}

	@Test
	public void testWrongArguments() throws IOException {
		Path en = write("a.srt", EN);
		assertEquals(1, run(en.toString()));
		assertTrue(err.toString().contains("Two subtitles are required"));

		assertEquals(1, run("--sync", "foo", en.toString(), en.toString()));
		assertEquals(1, run(en.toString(), "missing.srt"));
		assertEquals(2, run("--unknown", en.toString()));
		assertFalse(Files.exists(tempDir.resolve("a.srt.srt")));
	}

	@Test
	public void testTranslate() throws IOException {
		HttpServer server = HttpServer
				.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/", exchange -> {
			byte[] response = "{\"translatedText\":[\"Hola\",\"Adiós\"]}"
					.getBytes(StandardCharsets.UTF_8);
			exchange.getResponseHeaders().add("Content-Type",
					"application/json");
			exchange.sendResponseHeaders(200, response.length);
			try (OutputStream os = exchange.getResponseBody()) {
				os.write(response);
			}
		});
		server.start();
		try {
			Path en = write("movie.srt", EN);
			Path output = tempDir.resolve("translated.srt");
			String url = "http://127.0.0.1:" + server.getAddress().getPort();
			assertEquals(0, run("--translate", "en:es", "--provider",
					"libretranslate", "--libretranslate-url", url, "-o",
					output.toString(), en.toString()), err.toString());
			String content = read(output);
			assertTrue(content.contains("Hello\nHola"), content);
		} finally {
			server.stop(0);
		}
	}

	@Test
	public void testFormats() throws IOException {
		Path en = write("film.en.srt", EN);
		Path es = write("film.es.vtt", ES);
		assertEquals(0, run("--format", "vtt", en.toString(), es.toString()),
				err.toString());
		String vtt = read(tempDir.resolve("film.vtt"));
		assertTrue(vtt.startsWith("WEBVTT"), vtt);

		// The format is taken from the output name; screen layout is ASS
		Path ass = tempDir.resolve("screen.ass");
		assertEquals(0, run("--layout", "screen", "--no-credit", "-o",
				ass.toString(), en.toString(), es.toString()), err.toString());
		String content = read(ass);
		assertTrue(content.contains(",Top,,0,0,0,,Hello"), content);
		assertFalse(content.contains("merged by DualSub"), content);

		assertTrue(run("--format", "pdf", en.toString(), es.toString()) != 0);
	}

}
