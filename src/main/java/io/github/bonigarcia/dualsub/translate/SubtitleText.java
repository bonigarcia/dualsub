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
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Text side of the translation of subtitles (the same as in DualSub online):
 * how the lines of a subtitle are sent to the translator and how the
 * translation is turned into lines again. The lines of a sentence are joined
 * (a sentence broken in two lines is translated as a whole), each line of a
 * dialogue ("- Hi." / "- Hello.") is translated apart, formatting tags are
 * removed (but an italic subtitle stays italic) and long translations are
 * split in two lines.
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
public class SubtitleText {

	/** Longest line (in characters) before a translation is split. */
	public static final int MAX_LINE = 42;

	private static final Pattern TAGS = Pattern
			.compile("(?i)</?[a-z][^>]*>|\\{\\\\[^}]*\\}");
	private static final Pattern DASH = Pattern.compile("^[-–—]\\s*");
	private static final Pattern SPACES = Pattern.compile("\\s+");

	private final List<String> parts = new ArrayList<>();
	private final boolean dialogue;
	private final boolean italic;
	private final int lines;

	public SubtitleText(List<String> subtitleLines) {
		List<String> trimmed = new ArrayList<>();
		for (String line : subtitleLines) {
			String t = line.trim();
			if (!t.isEmpty()) {
				trimmed.add(t);
			}
		}
		italic = !trimmed.isEmpty()
				&& trimmed.get(0).toLowerCase().startsWith("<i>")
				&& trimmed.get(trimmed.size() - 1).toLowerCase()
						.endsWith("</i>");
		List<String> plain = new ArrayList<>();
		for (String line : trimmed) {
			String p = SPACES.matcher(TAGS.matcher(line).replaceAll(""))
					.replaceAll(" ").trim();
			if (!p.isEmpty()) {
				plain.add(p);
			}
		}
		lines = plain.size();
		boolean allDashes = plain.size() > 1;
		for (String line : plain) {
			allDashes &= DASH.matcher(line).find();
		}
		dialogue = allDashes;
		if (dialogue) {
			for (String line : plain) {
				parts.add(DASH.matcher(line).replaceFirst(""));
			}
		} else if (!plain.isEmpty()) {
			parts.add(String.join(" ", plain));
		}
	}

	/** @return texts to translate (none if the subtitle has no text) */
	public List<String> getParts() {
		return parts;
	}

	/**
	 * @param translated
	 *            translation of each part
	 * @return lines of the translated subtitle
	 */
	public List<String> fromTranslation(List<String> translated) {
		List<String> out = new ArrayList<>();
		if (dialogue) {
			for (String t : translated) {
				out.add("- " + t.trim());
			}
		} else {
			String text = translated.isEmpty() ? "" : translated.get(0).trim();
			if (lines > 1 || text.length() > MAX_LINE) {
				out.addAll(splitLine(text));
			} else {
				out.add(text);
			}
		}
		out.removeIf(String::isEmpty);
		if (italic) {
			out.replaceAll(line -> "<i>" + line + "</i>");
		}
		return out;
	}

	/** Splits a line in two lines of similar length (if long enough). */
	public static List<String> splitLine(String text) {
		List<String> out = new ArrayList<>();
		if (text.length() <= MAX_LINE / 2 + 6) {
			out.add(text);
			return out;
		}
		double middle = text.length() / 2.0;
		int best = -1;
		double bestScore = 0;
		for (int i = text.indexOf(' '); i != -1; i = text.indexOf(' ', i + 1)) {
			// Prefer to break after a punctuation mark
			double bonus = i > 0 && ",.;:?!".indexOf(text.charAt(i - 1)) != -1
					? text.length() / 8.0
					: 0;
			double score = Math.abs(i - middle) - bonus;
			if (best == -1 || score < bestScore) {
				best = i;
				bestScore = score;
			}
		}
		if (best == -1) {
			out.add(text);
		} else {
			out.add(text.substring(0, best).trim());
			out.add(text.substring(best + 1).trim());
		}
		return out;
	}

	private static final Map<String, Pattern> NAMES = new LinkedHashMap<>();
	private static final Map<String, String[]> WORDS = new LinkedHashMap<>();

	static {
		NAMES.put("en", Pattern.compile(
				"(?iu)\\b(english|eng|ingl[e\u00e9]s)\\b|[._-]en$"));
		NAMES.put("es", Pattern.compile(
				"(?iu)\\b(spanish|spa|esp|espa\u00f1ol|espanol|castellano|latino)\\b|[._-]es$"));
		NAMES.put("fr", Pattern.compile(
				"(?iu)\\b(french|fre|fra|fran\u00e7ais|francais|franc[e\u00e9]s)\\b|[._-]fr$"));
		NAMES.put("de", Pattern.compile(
				"(?iu)\\b(german|ger|deu|deutsch|alem[a\u00e1]n)\\b|[._-]de$"));
		NAMES.put("it", Pattern
				.compile("(?iu)\\b(italian|ita|italiano)\\b|[._-]it$"));
		NAMES.put("pt", Pattern.compile(
				"(?iu)\\b(portuguese|por|portugu[e\u00ea]s)\\b|[._-](pt|pt-br)$"));
		WORDS.put("en", new String[] { "the", "you", "and", "is", "to", "what",
				"it", "that", "this", "of", "have", "are", "we", "your", "my",
				"was" });
		WORDS.put("es", new String[] { "que", "de", "no", "el", "la", "es",
				"y", "en", "lo", "un", "por", "qu\u00e9", "me", "se", "los",
				"una", "est\u00e1" });
		WORDS.put("fr", new String[] { "le", "de", "je", "est", "pas", "vous",
				"la", "et", "que", "les", "un", "il", "tu", "ce", "qui",
				"une" });
		WORDS.put("de", new String[] { "ich", "die", "der", "und", "nicht",
				"das", "ist", "du", "sie", "es", "zu", "wir", "ein", "mit",
				"den" });
		WORDS.put("it", new String[] { "non", "che", "di", "\u00e8", "il",
				"la", "un", "per", "mi", "ho", "sono", "ti", "cosa", "una",
				"questo" });
		WORDS.put("pt", new String[] { "que", "n\u00e3o", "de", "o", "a",
				"\u00e9", "um", "e", "voc\u00ea", "eu", "do", "para", "se",
				"uma", "isso", "em" });
	}

	/**
	 * Guesses the language of a subtitle, from its file name ("Movie
	 * (English).srt", "movie.es.srt") or else from its most common words.
	 *
	 * @return two-letter code, or null if it cannot tell
	 */
	public static String guessLanguage(List<List<String>> entries,
			String fileName) {
		String base = fileName == null ? ""
				: fileName.replaceAll("^.*[\\\\/]", "")
						.replaceAll("\\.[^.]+$", "");
		for (Map.Entry<String, Pattern> name : NAMES.entrySet()) {
			if (name.getValue().matcher(base).find()) {
				return name.getKey();
			}
		}
		Map<String, Integer> counts = new HashMap<>();
		int n = 0;
		for (List<String> lines : entries) {
			if (n++ >= 400) {
				break;
			}
			for (String line : lines) {
				for (String w : TAGS.matcher(line).replaceAll(" ")
						.toLowerCase(Locale.ROOT).split("[^\\p{L}]+")) {
					if (!w.isEmpty()) {
						counts.merge(w, 1, Integer::sum);
					}
				}
			}
		}
		String best = null;
		int bestScore = 0;
		for (Map.Entry<String, String[]> lang : WORDS.entrySet()) {
			int score = 0;
			for (String w : lang.getValue()) {
				score += counts.getOrDefault(w, 0);
			}
			if (score > bestScore) {
				best = lang.getKey();
				bestScore = score;
			}
		}
		return bestScore >= 5 ? best : null;
	}

}
