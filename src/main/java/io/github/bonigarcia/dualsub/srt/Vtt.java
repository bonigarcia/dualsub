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
package io.github.bonigarcia.dualsub.srt;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Conversion of WebVTT subtitles (https://www.w3.org/TR/webvtt1/) to SRT, so
 * they can be read as any other subtitle. Header, comments (NOTE), styles
 * (STYLE), regions (REGION), cue identifiers, and cue settings are discarded.
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
public final class Vtt {

	public static final String VTT_EXT = ".vtt";

	// Hours are optional in WebVTT (mm:ss.ttt)
	private static final Pattern TIMING_PATTERN = Pattern
			.compile("^((?:\\d+:)?\\d{1,2}:\\d{2}[.,]\\d{1,3})\\s*-->\\s*"
					+ "((?:\\d+:)?\\d{1,2}:\\d{2}[.,]\\d{1,3})");

	private Vtt() {
	}

	public static boolean isVtt(String fileName) {
		return fileName != null
				&& fileName.toLowerCase(Locale.ROOT).endsWith(VTT_EXT);
	}

	/**
	 * @param lines
	 *            lines of a WebVTT file
	 * @return lines of the equivalent SRT file
	 */
	public static List<String> toSrtLines(List<String> lines) {
		List<String> out = new ArrayList<String>();
		List<List<String>> blocks = splitBlocks(lines);
		int index = 0;
		for (int b = 0; b < blocks.size(); b++) {
			List<String> block = blocks.get(b);
			String first = block.get(0).replace("﻿", "").trim();
			if (b == 0 && first.startsWith("WEBVTT")) {
				// Header (it can contain other lines, like metadata)
				continue;
			}
			if (first.equals("NOTE") || first.startsWith("NOTE ")
					|| first.equals("STYLE") || first.equals("REGION")) {
				continue;
			}
			// Optional cue identifier before the timing line
			int t = 0;
			Matcher matcher = TIMING_PATTERN.matcher(first);
			if (!matcher.find()) {
				if (block.size() < 2) {
					continue;
				}
				t = 1;
				matcher = TIMING_PATTERN.matcher(block.get(1).trim());
				if (!matcher.find()) {
					continue;
				}
			}
			out.add(String.valueOf(++index));
			out.add(SrtTime.timing(toMillis(matcher.group(1)),
					toMillis(matcher.group(2))));
			for (int i = t + 1; i < block.size(); i++) {
				out.add(decodeEntities(block.get(i)));
			}
			out.add("");
		}
		return out;
	}

	private static List<List<String>> splitBlocks(List<String> lines) {
		List<List<String>> blocks = new ArrayList<List<String>>();
		List<String> current = new ArrayList<String>();
		for (String line : lines) {
			if (line.trim().isEmpty()) {
				if (!current.isEmpty()) {
					blocks.add(current);
					current = new ArrayList<String>();
				}
			} else {
				current.add(line);
			}
		}
		if (!current.isEmpty()) {
			blocks.add(current);
		}
		return blocks;
	}

	static long toMillis(String time) {
		String[] parts = time.trim().split("[:.,]");
		long hours = 0;
		int i = 0;
		if (parts.length == 4) {
			hours = Long.parseLong(parts[i++]);
		}
		long minutes = Long.parseLong(parts[i++]);
		long seconds = Long.parseLong(parts[i++]);
		String fraction = (parts[i] + "00").substring(0, 3);
		return hours * 3_600_000 + minutes * 60_000 + seconds * 1_000
				+ Long.parseLong(fraction);
	}

	private static String decodeEntities(String line) {
		return line.replace("&lt;", "<").replace("&gt;", ">")
				.replace("&nbsp;", " ").replace("&lrm;", "")
				.replace("&rlm;", "").replace("&amp;", "&");
	}

}
