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

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.Properties;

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
 * Characterization tests of the merged output. Each test compares the merged
 * file with an expected file in src/test/resources/merge. The width of the
 * text is measured with a fixed width per character, so the output does not
 * depend on the fonts installed in the machine. To regenerate the expected
 * files (after an intended change), run the tests with -DupdateExpected=true
 * and review the differences.
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
public class TestMergeOutput {

	private static final Path EXPECTED_FOLDER = Paths.get("src", "test",
			"resources", "merge");

	// Each character is 10 pixels wide
	private static final int CHAR_WIDTH = 10;

	private static final String LEFT = "1\n00:00:01,000 --> 00:00:03,000\n"
			+ "Hello there\n\n" //
			+ "2\n00:00:05,000 --> 00:00:07,500\n"
			+ "This line is long enough to be split in several lines\n\n"
			+ "3\n00:00:10,000 --> 00:00:12,000\nFirst line\nSecond line\n\n"
			+ "4\n00:00:20,000 --> 00:00:21,000\nOnly on the left\n";

	private static final String RIGHT = "1\n00:00:01,000 --> 00:00:03,000\n"
			+ "Hola\n\n" //
			+ "2\n00:00:05,000 --> 00:00:07,500\n"
			+ "Esta línea es suficientemente larga para partirla\n\n"
			+ "3\n00:00:10,000 --> 00:00:12,000\nPrimera\n\n"
			+ "4\n00:00:30,000 --> 00:00:31,000\nSolo a la derecha\n";

	// Right entries out of sync with the left ones
	private static final String LEFT_DESYNC = "1\n00:00:01,000 --> 00:00:02,000\n"
			+ "One\n\n" //
			+ "2\n00:00:04,000 --> 00:00:06,000\nTwo\n\n"
			+ "3\n00:00:06,500 --> 00:00:08,000\nThree\n\n"
			+ "4\n00:00:12,000 --> 00:00:13,000\nFour\n";

	private static final String RIGHT_DESYNC = "1\n00:00:01,000 --> 00:00:02,000\n"
			+ "Uno\n\n" //
			+ "2\n00:00:03,800 --> 00:00:07,000\nDos y tres\n\n"
			+ "3\n00:00:09,000 --> 00:00:10,000\nEntre medias\n\n"
			+ "4\n00:00:12,000 --> 00:00:13,000\nCuatro\n";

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
	}

	@AfterEach
	public void teardown() {
		I18N.setLocale(defaultLocale);
	}

	private void init(boolean space, boolean separator, boolean horizontal) {
		options = new MergeOptions(text -> text.length() * CHAR_WIDTH)
				.properties(properties).width(600).guard(40)
				.paddingSpace(space).separator(separator ? "|" : null)
				.horizontal(horizontal);
	}

	private Srt srt(String name, String content) throws IOException {
		Path file = tempDir.resolve(name);
		Files.write(file, content.getBytes(StandardCharsets.UTF_8));
		return new Srt(file.toString());
	}

	private Merger merger(boolean extend, int extension, boolean progressive,
			int desync, boolean translate, boolean merge) {
		options.desync(DesyncMode.fromIndex(desync))
				.translation(translate, merge);
		if (extend) {
			options.extension(1000 * extension, progressive);
		}
		return new Merger(tempDir.toString(), options);
	}

	private void assertMerge(String expected, Merger merger, Srt left,
			Srt right) throws Exception {
		assertMerge(expected, merger, left, right, StandardCharsets.UTF_8);
	}

	private void assertMerge(String expected, Merger merger, Srt left,
			Srt right, Charset charset) throws Exception {
		merger.getOptions().charset(charset.name());
		DualSrt dualSrt = merger.mergeSubs(left, right);
		Path output = tempDir.resolve("output.srt");
		dualSrt.writeSrt(output.toString());
		String actual = new String(Files.readAllBytes(output), charset);

		Path expectedFile = EXPECTED_FOLDER.resolve(expected);
		if (Boolean.getBoolean("updateExpected")) {
			Files.createDirectories(EXPECTED_FOLDER);
			Files.write(expectedFile, actual.getBytes(StandardCharsets.UTF_8));
		}
		assertEquals(
				new String(Files.readAllBytes(expectedFile),
						StandardCharsets.UTF_8),
				actual, "Unexpected merged output (" + expected + ")");
	}

	@Test
	public void testVerticalWithSpaces() throws Exception {
		init(true, false, false);
		assertMerge("vertical-space.srt", merger(false, 0, false, 0, false, true),
				srt("left.srt", LEFT), srt("right.srt", RIGHT));
	}

	@Test
	public void testVerticalWithHardSpacesAndSeparator() throws Exception {
		init(false, true, false);
		assertMerge("vertical-hardspace-separator.srt",
				merger(false, 0, false, 0, false, true),
				srt("left.srt", LEFT), srt("right.srt", RIGHT));
	}

	@Test
	public void testHorizontal() throws Exception {
		init(true, false, true);
		assertMerge("horizontal.srt", merger(false, 0, false, 0, false, true),
				srt("left.srt", LEFT), srt("right.srt", RIGHT));
	}

	@Test
	public void testHorizontalWithSeparatorAndColors() throws Exception {
		init(true, true, true);
		options.colors("#ffff00", "#ffffff");
		assertMerge("horizontal-separator-colors.srt",
				merger(false, 0, false, 0, false, true),
				srt("left.srt", LEFT), srt("right.srt", RIGHT));
	}

	@Test
	public void testHorizontalWithFontSizesAndColors() throws Exception {
		init(true, false, true);
		options.colors("#ffff00", null).font("Arial", 28, 20);
		assertMerge("horizontal-font-colors.srt",
				merger(false, 0, false, 0, false, true),
				srt("left.srt", LEFT), srt("right.srt", RIGHT));
	}

	@Test
	public void testVerticalWithFontIgnoresSizes() throws Exception {
		init(true, false, false);
		options.font("Arial", 28, 20);
		assertMerge("vertical-font.srt",
				merger(false, 0, false, 0, false, true),
				srt("left.srt", LEFT), srt("right.srt", RIGHT));
	}

	@Test
	public void testDesyncAuto() throws Exception {
		// Currently, automatic is the same as maximize
		testDesync(0, "desync-max.srt");
	}

	@Test
	public void testDesyncLeft() throws Exception {
		testDesync(1, "desync-left.srt");
	}

	@Test
	public void testDesyncRight() throws Exception {
		testDesync(2, "desync-right.srt");
	}

	@Test
	public void testDesyncMax() throws Exception {
		testDesync(3, "desync-max.srt");
	}

	@Test
	public void testDesyncMin() throws Exception {
		testDesync(4, "desync-min.srt");
	}

	private void testDesync(int desync, String expected) throws Exception {
		init(true, false, true);
		assertMerge(expected, merger(false, 0, false, desync, false, true),
				srt("left.srt", LEFT_DESYNC), srt("right.srt", RIGHT_DESYNC));
	}

	@Test
	public void testExtension() throws Exception {
		init(true, false, true);
		assertMerge("extension.srt", merger(true, 1, false, 0, false, true),
				srt("left.srt", LEFT), srt("right.srt", RIGHT));
	}

	@Test
	public void testProgressiveExtension() throws Exception {
		init(true, false, false);
		assertMerge("extension-progressive.srt",
				merger(true, 1, true, 0, false, true), srt("left.srt", LEFT),
				srt("right.srt", RIGHT));
	}

	@Test
	public void testSingleSubtitle() throws Exception {
		// Translation without merging: only one column
		init(true, false, true);
		assertMerge("single.srt", merger(false, 0, false, 0, true, false),
				srt("left.srt", LEFT), srt("right.srt", ""));
	}

	@Test
	public void testSingleSubtitleVertical() throws Exception {
		init(true, false, false);
		assertMerge("single-vertical.srt",
				merger(false, 0, false, 0, true, false), srt("left.srt", ""),
				srt("right.srt", RIGHT));
	}

	@Test
	public void testIso88591() throws Exception {
		// Characters out of ISO-8859-1 (e.g. the euro sign) are dropped
		init(true, false, true);
		assertMerge("iso-8859-1.srt", merger(false, 0, false, 0, false, true),
				srt("left.srt", LEFT),
				srt("right.srt", RIGHT.replace("Hola", "Hola €ñ")),
				StandardCharsets.ISO_8859_1);
	}

	@Test
	public void testRealSubtitles() throws Exception {
		init(true, false, true);
		assertMerge("django-unchained.srt",
				merger(false, 0, false, 0, false, true),
				new Srt("Django Unchained (English).srt"),
				new Srt("Django Unchained (Spanish).srt"));
	}

}
