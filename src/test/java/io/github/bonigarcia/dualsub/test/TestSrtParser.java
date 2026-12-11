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
 *
 */
package io.github.bonigarcia.dualsub.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import io.github.bonigarcia.dualsub.srt.DesyncMode;
import io.github.bonigarcia.dualsub.srt.DualSrt;
import io.github.bonigarcia.dualsub.srt.Entry;
import io.github.bonigarcia.dualsub.srt.Merger;
import io.github.bonigarcia.dualsub.srt.Srt;
import io.github.bonigarcia.dualsub.srt.SrtUtils;
import io.github.bonigarcia.dualsub.util.Charset;

/**
 * Robustness of the SRT parser with malformed input (empty entries, blank
 * lines, missing final blank line, BOM, non-standard timings).
 *
 * @author Boni Garcia (boni.gg@gmail.com)
 * @since 2.0.0
 */
public class TestSrtParser {

	@TempDir
	Path tempDir;

	private Properties properties;

	@BeforeEach
	public void setup() throws IOException {
		SrtUtils.init("720", "Tahoma", 17, true, true, ".", 50, false, null,
				null);
		properties = new Properties();
		try (InputStream inputStream = Thread.currentThread()
				.getContextClassLoader()
				.getResourceAsStream("dualsub.properties")) {
			properties.load(inputStream);
		}
	}

	private Srt parse(String content) throws IOException {
		Path file = tempDir.resolve("test.srt");
		Files.write(file, content.getBytes(StandardCharsets.UTF_8));
		return new Srt(file.toString());
	}

	private List<String> texts(Srt srt) {
		List<String> out = new ArrayList<>();
		for (Entry entry : srt.getSubtitles().values()) {
			out.add(String.join("|", entry.getSubtitleLines()));
		}
		return out;
	}

	@Test
	public void testEmptyEntryDoesNotBreakFollowingEntries() throws IOException {
		Srt srt = parse("1\n00:00:01,000 --> 00:00:02,000\n\n"
				+ "2\n00:00:03,000 --> 00:00:04,000\nHello\n\n"
				+ "3\n00:00:05,000 --> 00:00:06,000\nWorld\n");
		Map<String, Entry> subs = srt.getSubtitles();
		assertEquals(Arrays.asList("00:00:03,000 --> 00:00:04,000",
				"00:00:05,000 --> 00:00:06,000"), new ArrayList<>(subs.keySet()));
		assertEquals(Arrays.asList("Hello", "World"), texts(srt));
	}

	@Test
	public void testBlankAndWhitespaceLines() throws IOException {
		Srt srt = parse("\n\n1\n00:00:01,000 --> 00:00:02,000\nOne\n\n\n   \n"
				+ "2\n00:00:03,000 --> 00:00:04,000\n  \nTwo\n \n\n");
		assertEquals(Arrays.asList("One", "Two"), texts(srt));
	}

	@Test
	public void testLastEntryWithoutFinalBlankLine() throws IOException {
		Srt srt = parse("1\r\n00:00:01,000 --> 00:00:02,000\r\nFirst\r\n\r\n"
				+ "2\r\n00:00:03,000 --> 00:00:04,000\r\nLast");
		assertEquals(Arrays.asList("First", "Last"), texts(srt));
	}

	@Test
	public void testBomAndNumericText() throws IOException {
		Srt srt = parse("﻿1\n00:00:01,000 --> 00:00:02,000\nCount:\n42\n\n"
				+ "2\n00:00:03,000 --> 00:00:04,000\n7\n");
		assertEquals(Arrays.asList("Count:|42", "7"), texts(srt));
	}

	@Test
	public void testTimingsAreNormalized() throws IOException {
		Srt srt = parse("1\n0:00:01.5 -->  00:00:02.250 X1:10 X2:20\nA\n\n"
				+ "2\n00:00:03 --> 00:00:04\nB\n");
		assertEquals(
				Arrays.asList("00:00:01,500 --> 00:00:02,250",
						"00:00:03,000 --> 00:00:04,000"),
				new ArrayList<>(srt.getSubtitles().keySet()));
	}

	@ParameterizedTest
	@EnumSource(DesyncMode.class)
	public void testMergeWithEmptyEntries(DesyncMode desync) throws Exception {
		Srt left = parse("1\n00:00:01,000 --> 00:00:02,000\nHello\n\n"
				+ "2\n00:00:05,000 --> 00:00:06,000\n\n\n\n"
				+ "3\n00:00:07,000 --> 00:00:08,000\nBye\n");
		Path rightFile = tempDir.resolve("right.srt");
		Files.write(rightFile, ("1\n00:00:01,100 --> 00:00:02,100\nHola\n\n"
				+ "2\n00:00:04,000 --> 00:00:05,500\n \n\n"
				+ "3\n00:00:07,200 --> 00:00:08,200\nAdios\n")
						.getBytes(StandardCharsets.UTF_8));
		Srt right = new Srt(rightFile.toString());

		Merger merger = new Merger(tempDir.toString(), true, 1000, true,
				properties, Charset.UTF8, desync, false, true);
		DualSrt dualSrt = merger.mergeSubs(left, right);
		String out = merger.getMergedFileName(left, right);
		dualSrt.writeSrt(out, Charset.UTF8, false, true);
		String merged = new String(Files.readAllBytes(Path.of(out)),
				StandardCharsets.UTF_8);
		assertTrue(merged.contains("Hello") && merged.contains("Hola")
				&& merged.contains("Bye") && merged.contains("Adios"),
				merged);
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
			"Za-Sklom-S03E02-(08.10.2019)_720p.sk.srt|Za-Sklom-S03E02-(08.10.2019)_720p.en.srt|Za-Sklom-S03E02-(08.10.2019)_720p.srt",
			"Parallels.S01E01.Hard.Awakening.1080p.en.srt|Parallels.S01E01.Hard.Awakening.1080p.es.srt|Parallels.S01E01.Hard.Awakening.1080p.srt",
			"Movie (English).srt|Movie (Spanish).srt|Movie.srt",
			"Movie.2019.srt|Movie.2019.en.srt|Movie.2019.srt",
			"movie.srt|movie.srt|movie.srt" })
	public void testMergedFileNameKeepsDots(String name1, String name2,
			String expected) {
		assertEquals(expected, Merger.compareNames(name1, name2));
		assertEquals(expected, Merger.compareNames(name2, name1));
	}

	@Test
	public void testWriteEmptySubtitles() throws Exception {
		Srt left = parse("1\n00:00:01,000 --> 00:00:02,000\n\n");
		Srt right = parse("");
		Merger merger = new Merger(tempDir.toString(), true, 1000, true,
				properties, Charset.UTF8, DesyncMode.LEFT, false, true);
		DualSrt dualSrt = merger.mergeSubs(left, right);
		String out = tempDir.resolve("empty.srt").toString();
		dualSrt.writeSrt(out, Charset.UTF8, false, true);
		assertTrue(Files.exists(Path.of(out)));
	}

	@Test
	public void testFromString() throws IOException {
		String content = "1\r\n00:00:01,000 --> 00:00:02,000\r\nHello\r\n\r\n"
				+ "2\n00:00:03,000 --> 00:00:04,000\nBye\n";
		Srt fromString = Srt.fromString("movie.srt", content);
		assertEquals(parse(content).getSubtitles().keySet(),
				fromString.getSubtitles().keySet());
		assertEquals(Arrays.asList("Bye"), fromString.getSubtitles()
				.get("00:00:03,000 --> 00:00:04,000").getSubtitleLines());
		assertEquals("movie.srt", fromString.getFileName());
	}

}
