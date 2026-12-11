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

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.bonigarcia.dualsub.srt.Entry;
import io.github.bonigarcia.dualsub.srt.Srt;

/**
 * WebVTT input and delay (shift) of subtitles.
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
public class TestVttAndDelay {

	private static final String VTT = "﻿WEBVTT - Example\n"
			+ "Kind: captions\n\n"
			+ "NOTE This is a comment\nthat spans two lines\n\n"
			+ "STYLE\n::cue { color: yellow }\n\n"
			+ "intro\n00:01.000 --> 00:03.500 align:start position:10%\n"
			+ "<v Roger>Hello &amp; <i>welcome</i></v>\n\n"
			+ "00:00:05.250 --> 00:00:07.000\nSecond cue\nwith two lines\n\n"
			+ "3\n01:00:00.000 --> 01:00:02.000\n42\n";

	@TempDir
	Path tempDir;

	private static List<String> keys(Srt srt) {
		return new ArrayList<>(srt.getSubtitles().keySet());
	}

	private static List<String> texts(Srt srt) {
		List<String> out = new ArrayList<>();
		for (Entry entry : srt.getSubtitles().values()) {
			out.add(String.join("|", entry.getSubtitleLines()));
		}
		return out;
	}

	@Test
	public void testVttFile() throws Exception {
		Path file = tempDir.resolve("movie.en.vtt");
		Files.write(file, VTT.getBytes(StandardCharsets.UTF_8));
		Srt srt = new Srt(file.toString());

		assertEquals(Arrays.asList("00:00:01,000 --> 00:00:03,500",
				"00:00:05,250 --> 00:00:07,000",
				"01:00:00,000 --> 01:00:02,000"), keys(srt));
		assertEquals(Arrays.asList("Hello & welcome",
				"Second cue|with two lines", "42"), texts(srt));
	}

	@Test
	public void testVttFromString() {
		Srt srt = Srt.fromString("movie.vtt", VTT);
		assertEquals(3, srt.getSubtitles().size());
	}

	@Test
	public void testDelay() {
		Srt srt = Srt.fromString("movie.srt",
				"1\n00:00:01,000 --> 00:00:02,000\nOne\n\n"
						+ "2\n00:00:05,000 --> 00:00:06,500\nTwo\n");
		Srt later = srt.shift(1500);
		assertEquals(Arrays.asList("00:00:02,500 --> 00:00:03,500",
				"00:00:06,500 --> 00:00:08,000"), keys(later));
		assertEquals(Arrays.asList("One", "Two"), texts(later));

		// Negative delay never produces negative times
		Srt earlier = srt.shift(-1500);
		assertEquals(Arrays.asList("00:00:00,000 --> 00:00:00,500",
				"00:00:03,500 --> 00:00:05,000"), keys(earlier));

		// The original subtitle is not modified
		assertEquals(Arrays.asList("00:00:01,000 --> 00:00:02,000",
				"00:00:05,000 --> 00:00:06,500"), keys(srt));
	}

}
