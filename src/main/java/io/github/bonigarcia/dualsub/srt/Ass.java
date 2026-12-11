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
 * Reader of ASS/SSA files (only the text and the timing of the dialogues;
 * styles, positions and effects are dropped).
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
public final class Ass {

	private static final Pattern OVERRIDE = Pattern.compile("\\{[^}]*\\}");
	private static final Pattern DRAWING = Pattern
			.compile("\\{[^}]*\\\\p[1-9][^}]*\\}");
	private static final Pattern TIME = Pattern
			.compile("^\\s*(\\d+):(\\d{1,2}):(\\d{1,2})[.,](\\d{1,3})\\s*$");

	private Ass() {
	}

	public static boolean isAss(String fileName) {
		if (fileName == null) {
			return false;
		}
		String lower = fileName.toLowerCase(Locale.ROOT);
		return lower.endsWith(".ass") || lower.endsWith(".ssa");
	}

	/**
	 * @param lines
	 *            lines of an ASS/SSA file
	 * @return lines of the equivalent SRT file
	 */
	public static List<String> toSrtLines(List<String> lines) {
		List<String> out = new ArrayList<String>();
		boolean events = false;
		// Default format of the events (ASS)
		List<String> format = List.of("layer", "start", "end", "style", "name",
				"marginl", "marginr", "marginv", "effect", "text");
		int index = 0;
		for (String raw : lines) {
			String line = raw.replace("\uFEFF", "").trim();
			if (line.startsWith("[")) {
				events = line.equalsIgnoreCase("[Events]");
				continue;
			}
			if (!events) {
				continue;
			}
			String lower = line.toLowerCase(Locale.ROOT);
			if (lower.startsWith("format:")) {
				List<String> fields = new ArrayList<String>();
				for (String f : line.substring(7).split(",")) {
					fields.add(f.trim().toLowerCase(Locale.ROOT));
				}
				format = fields;
			} else if (lower.startsWith("dialogue:")) {
				String[] values = line.substring(9).split(",", format.size());
				if (values.length < format.size()) {
					continue;
				}
				int s = format.indexOf("start");
				int e = format.indexOf("end");
				int t = format.indexOf("text");
				if (s < 0 || e < 0 || t < 0) {
					continue;
				}
				String start = srtTime(values[s]);
				String end = srtTime(values[e]);
				String text = toText(values[t]);
				if (start == null || end == null || text == null
						|| text.isEmpty()) {
					continue;
				}
				out.add(String.valueOf(++index));
				out.add(start + SrtUtils.SEP_SRT + end);
				for (String l : text.split("\n")) {
					out.add(l);
				}
				out.add("");
			}
		}
		return out;
	}

	/**
	 * Text of a dialogue, without override tags.
	 *
	 * @return the text, or null if it is a drawing
	 */
	public static String toText(String text) {
		if (DRAWING.matcher(text).find()) {
			return null;
		}
		text = OVERRIDE.matcher(text).replaceAll("");
		text = text.replace("\\N", "\n").replace("\\n", "\n").replace("\\h",
				" ");
		StringBuilder sb = new StringBuilder();
		for (String line : text.replace("\r", "").split("\n")) {
			line = line.trim();
			if (!line.isEmpty()) {
				if (sb.length() > 0) {
					sb.append('\n');
				}
				sb.append(line);
			}
		}
		return sb.toString();
	}

	private static String srtTime(String assTime) {
		Matcher m = TIME.matcher(assTime);
		if (!m.matches()) {
			return null;
		}
		String fraction = (m.group(4) + "00").substring(0, 3);
		return String.format("%02d:%02d:%02d,%s", Integer.parseInt(m.group(1)),
				Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)),
				fraction);
	}

}
