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
package io.github.bonigarcia.dualsub.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.bonigarcia.dualsub.srt.DesyncMode;
import io.github.bonigarcia.dualsub.srt.DualSrt;
import io.github.bonigarcia.dualsub.srt.MergeOptions;
import io.github.bonigarcia.dualsub.srt.Merger;
import io.github.bonigarcia.dualsub.srt.Srt;
import io.github.bonigarcia.dualsub.util.I18N;

/**
 * Regression tests of bugs in the merge of subtitles.
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
public class TestMergeFixes {

	@TempDir
	Path tempDir;

	private Properties properties;
	private MergeOptions options;
	private Locale defaultLocale;

	@BeforeEach
	public void setup() throws IOException {
		properties = new Properties();
		try (InputStream inputStream = Thread.currentThread()
				.getContextClassLoader()
				.getResourceAsStream("dualsub.properties")) {
			properties.load(inputStream);
		}
		defaultLocale = I18N.getLocale();
		I18N.setLocale(Locale.ENGLISH);
		init(false, true);
	}

	@AfterEach
	public void teardown() {
		I18N.setLocale(defaultLocale);
	}

	private void init(boolean separator, boolean horizontal) {
		// 10 px per character, 260 px of half width
		options = new MergeOptions(text -> text.length() * 10)
				.properties(properties).width(600).guard(40)
				.separator(separator ? "|" : null).horizontal(horizontal);
	}

	private Srt srt(String name, String content) throws IOException {
		Path file = tempDir.resolve(name);
		Files.write(file, content.getBytes(StandardCharsets.UTF_8));
		return new Srt(file.toString());
	}

	private Merger merger(boolean extend, boolean progressive, int desync,
			boolean translate, boolean merge) {
		options.desync(DesyncMode.fromIndex(desync))
				.translation(translate, merge);
		if (extend) {
			options.extension(1000, progressive);
		}
		return new Merger(tempDir.toString(), options);
	}

	private List<String> merge(Merger merger, Srt left, Srt right)
			throws Exception {
		DualSrt dualSrt = merger.mergeSubs(left, right);
		Path output = tempDir.resolve("output.srt");
		dualSrt.writeSrt(output.toString());
		String content = new String(Files.readAllBytes(output),
				StandardCharsets.UTF_8);
		// The SRT is written in UTF-8 with BOM by default
		assertTrue(content.startsWith("\uFEFF"));
		return Arrays.asList(content.substring(1).split("\r\n", -1));
	}

	@Test
	public void testLongWordIsNotTruncated() throws Exception {
		init(false, false);
		String word = "Supercalifragilisticexpialidocious";
		List<String> lines = merge(merger(false, false, 0, false, true),
				srt("left.srt", "1\n00:00:01,000 --> 00:00:02,000\n" + word
						+ "\n"),
				srt("right.srt", "1\n00:00:01,000 --> 00:00:02,000\nHola\n"));
		String left = lines.subList(2, lines.indexOf("")).stream()
				.map(line -> line.substring(0, 30).trim())
				.collect(Collectors.joining());
		assertEquals(word, left);
		assertTrue(lines.get(2).contains("Hola"),
				"The first line should not be empty: " + lines);
	}

	@Test
	public void testProgressiveExtensionWithSingleSubtitle()
			throws Exception {
		// Translation without merging: one column, extended 1 s per line
		init(false, false);
		List<String> lines = merge(merger(true, true, 0, true, false),
				srt("left.srt",
						"1\n00:00:01,000 --> 00:00:02,000\nOne\nTwo\n\n"
								+ "2\n00:00:10,000 --> 00:00:11,000\nThree\n"),
				srt("right.srt", ""));
		assertEquals("00:00:01,000 --> 00:00:04,000", lines.get(1));
	}

	@Test
	public void testDesyncOnFirstEntry() throws Exception {
		String left = "1\n00:00:01,000 --> 00:00:03,000\nFirst\n\n"
				+ "2\n00:00:05,000 --> 00:00:06,000\nSecond\n";
		String right = "1\n00:00:01,500 --> 00:00:02,500\nPrimero\n\n"
				+ "2\n00:00:05,000 --> 00:00:06,000\nSegundo\n";
		String[] expected = { "00:00:01,000 --> 00:00:03,000", // auto
				"00:00:01,000 --> 00:00:03,000", // left
				"00:00:01,500 --> 00:00:02,500", // right
				"00:00:01,000 --> 00:00:03,000", // max
				"00:00:01,500 --> 00:00:02,500" }; // min
		init(false, true);
		for (int desync = 0; desync < expected.length; desync++) {
			List<String> lines = merge(merger(false, false, desync, false, true),
					srt("left.srt", left), srt("right.srt", right));
			assertEquals(expected[desync], lines.get(1), "Desync " + desync);
			assertEquals("First", lines.get(2));
			assertEquals("Primero", lines.get(3));
		}
	}

	@Test
	public void testTranslatedFileNameWithoutExtension() throws Exception {
		Srt srt = srt("movie", "1\n00:00:01,000 --> 00:00:02,000\nHello\n");
		String fileName = merger(false, false, 0, true, false)
				.getMergedFileName(srt, srt);
		// The output is always SRT
		assertEquals(tempDir.resolve("movie "
				+ I18N.getText("Merger.translated.text") + ".srt").toString(),
				fileName);
	}

	@Test
	public void testMergedFileNameFromVtt() throws Exception {
		Srt srt = srt("movie.en.vtt",
				"WEBVTT\n\n00:01.000 --> 00:02.000\nHello\n");
		String fileName = merger(false, false, 0, true, true)
				.getMergedFileName(srt, srt);
		assertEquals(tempDir.resolve("movie.en "
				+ I18N.getText("Merger.merged.text") + ".srt").toString(),
				fileName);
	}

	@Test
	public void testHorizontalWithSubtitleOnlyInOneSide() throws Exception {
		// An empty line would end the SRT entry before its text
		init(true, true);
		List<String> lines = merge(merger(false, false, 0, false, true),
				srt("left.srt", "1\n00:00:01,000 --> 00:00:02,000\nLeft\n"),
				srt("right.srt", "1\n00:00:05,000 --> 00:00:06,000\nRight\n"));
		assertEquals(Arrays.asList("1", "00:00:01,000 --> 00:00:02,000",
				"Left", "", "2", "00:00:05,000 --> 00:00:06,000", "Right", ""),
				lines.subList(0, 8));
	}

	@Test
	public void testColors() throws Exception {
		init(false, true);
		options.colors("red", "blue");
		List<String> lines = merge(merger(false, false, 0, false, true),
				srt("left.srt", "1\n00:00:01,000 --> 00:00:02,000\nLeft\n"),
				srt("right.srt", "1\n00:00:01,000 --> 00:00:02,000\nRight\n"));
		assertEquals("<font color=\"red\">Left</font>", lines.get(2));
		assertEquals("<font color=\"blue\">Right</font>", lines.get(3));
	}

	@Test
	public void testExtensionDoesNotShortenOverlappedEntries()
			throws Exception {
		init(false, true);
		String srt = "1\n00:00:01,000 --> 00:00:05,000\nOne\n\n"
				+ "2\n00:00:03,000 --> 00:00:04,000\nTwo\n";
		List<String> lines = merge(merger(true, false, 0, false, true),
				srt("left.srt", srt), srt("right.srt", srt));
		// "Two" is shown together with "One" while both are on screen
		assertEquals("00:00:01,000 --> 00:00:03,000", lines.get(1));
		int second = lines.indexOf("2");
		assertEquals("00:00:03,000 --> 00:00:04,000", lines.get(second + 1));
		int third = lines.indexOf("3");
		assertEquals("00:00:04,000 --> 00:00:06,000", lines.get(third + 1));
	}

	@Test
	public void testToSrtMatchesWrittenFile() throws Exception {
		init(false, false);
		Merger merger = merger(true, true, 0, false, true);
		DualSrt dualSrt = merger.mergeSubs(
				srt("left.srt", "1\n00:00:01,000 --> 00:00:02,000\nLeft\n"),
				srt("right.srt", "1\n00:00:01,000 --> 00:00:02,000\nRight\n"));
		String content = dualSrt.toSrt();
		// Writing afterwards does not apply padding or extension twice
		Path output = tempDir.resolve("output.srt");
		dualSrt.writeSrt(output.toString());
		assertEquals("\uFEFF" + content, new String(
				Files.readAllBytes(output), StandardCharsets.UTF_8));
		assertTrue(content.contains("00:00:01,000 --> 00:00:03,000"));
	}

}
