/*
 * (C) Copyright 2014 Boni Garcia (http://bonigarcia.github.io/)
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

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.BiConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.github.bonigarcia.dualsub.translate.SubtitleText;
import io.github.bonigarcia.dualsub.translate.TranslationCanceled;
import io.github.bonigarcia.dualsub.translate.TranslationException;
import io.github.bonigarcia.dualsub.translate.TranslationService;
import io.github.bonigarcia.dualsub.util.Charset;

/**
 * Srt.
 * 
 * @author Boni Garcia (boni.gg@gmail.com)
 * @since 1.0.0
 */
public class Srt {

	private static final Logger log = LoggerFactory.getLogger(Srt.class);

	private static final Pattern TIME_PATTERN = Pattern.compile(
			"^(\\d{1,2}):(\\d{2}):(\\d{2})(?:[,.](\\d{1,3}))?\\s*-->\\s*"
					+ "(\\d{1,2}):(\\d{2}):(\\d{2})(?:[,.](\\d{1,3}))?");
	private static final Pattern INDEX_PATTERN = Pattern.compile("\\d+");
	private static final Pattern TAG_PATTERN = Pattern.compile("<([^>]+)>");

	private Map<String, Entry> subtitles;
	private String fileName;
	private String charset;

	public Srt(String fileName) throws IOException {
		this(fileName, (String) null);
	}

	/**
	 * Reads a subtitle file (SRT, WebVTT or ASS/SSA).
	 *
	 * @param fileName
	 *            path of the file
	 * @param charset
	 *            charset of the file, or null to detect it
	 * @throws IOException
	 */
	public Srt(String fileName, String charset) throws IOException {
		this.fileName = fileName;
		this.subtitles = new TreeMap<String, Entry>();
		this.charset = charset;
		this.readSrt(fileName);
	}

	/**
	 * Parses a subtitle from its content (e.g., a subtitle uploaded or
	 * received as text, without file).
	 *
	 * @param fileName
	 *            name used to compute the name of the merged file
	 * @param content
	 *            content of the SRT file
	 * @return parsed subtitle
	 */
	public static Srt fromString(String fileName, String content) {
		Srt srt = new Srt(fileName, new TreeMap<String, Entry>(),
				StandardCharsets.UTF_8.name());
		List<String> lines = Arrays.asList(content.split("\\r?\\n|\\r", -1));
		if (Vtt.isVtt(fileName)) {
			lines = Vtt.toSrtLines(lines);
		} else if (Ass.isAss(fileName)) {
			lines = Ass.toSrtLines(lines);
		}
		srt.parseSrt(lines);
		return srt;
	}

	/**
	 * Returns a copy of this subtitle with all its timings shifted (e.g., to
	 * fix a subtitle which appears too early or too late). Times are never
	 * negative: entries that would start before zero are moved to zero.
	 *
	 * @param millis
	 *            delay in milliseconds (negative to show it earlier)
	 * @return shifted subtitle
	 */
	public Srt shift(long millis) {
		if (millis == 0) {
			return this;
		}
		Map<String, Entry> shifted = new TreeMap<String, Entry>();
		for (Map.Entry<String, Entry> subtitle : subtitles.entrySet()) {
			long start = Math.max(0,
					SrtTime.start(subtitle.getKey()) + millis);
			long end = Math.max(start,
					SrtTime.end(subtitle.getKey()) + millis);
			String timing = SrtTime.timing(start, end);
			Entry existing = shifted.get(timing);
			if (existing != null) {
				existing.getSubtitleLines()
						.addAll(subtitle.getValue().getSubtitleLines());
			} else {
				Entry copy = new Entry();
				copy.getSubtitleLines()
						.addAll(subtitle.getValue().getSubtitleLines());
				shifted.put(timing, copy);
			}
		}
		return new Srt(fileName, shifted, charset);
	}

	/**
	 * Builds a subtitle from entries already in memory (e.g. a subtitle track
	 * extracted from a MKV file).
	 *
	 * @param fileName
	 *            name used to compute the name of the merged file
	 * @param subtitles
	 *            entries, being the key the SRT timing line
	 * @param charset
	 *            charset of the original subtitle
	 */
	public Srt(String fileName, Map<String, Entry> subtitles, String charset) {
		this.fileName = fileName;
		this.subtitles = new TreeMap<String, Entry>(subtitles);
		this.charset = charset;
	}

	/**
	 * Translates a subtitle. The text of each entry is prepared with
	 * {@link SubtitleText} (the lines of a sentence are joined, the lines of a
	 * dialogue are kept apart) and the unique texts are sent to the
	 * translation service in batches.
	 *
	 * @param inputSrt
	 *            subtitle to be translated
	 * @param fromLang
	 *            source language
	 * @param toLang
	 *            target language
	 * @param service
	 *            translation service
	 * @param maxBatch
	 *            maximum number of texts per request (it is also limited by
	 *            the maximum batch of the service)
	 * @return translated subtitle (without file name)
	 */
	public static Srt translate(Srt inputSrt, String fromLang, String toLang,
			TranslationService service, int maxBatch) {
		return translate(inputSrt, fromLang, toLang, service, maxBatch, null);
	}

	/**
	 * Translates a subtitle, telling the progress (texts translated, total).
	 * It can be canceled interrupting the thread ({@link TranslationCanceled}
	 * is thrown).
	 */
	public static Srt translate(Srt inputSrt, String fromLang, String toLang,
			TranslationService service, int maxBatch,
			BiConsumer<Integer, Integer> progress) {
		Map<String, Entry> subtitlesToTranslate = inputSrt.getSubtitles();
		Map<String, SubtitleText> sources = new LinkedHashMap<>();
		Map<String, Integer> unique = new LinkedHashMap<>();
		for (Map.Entry<String, Entry> entry : subtitlesToTranslate.entrySet()) {
			SubtitleText text = new SubtitleText(
					entry.getValue().getSubtitleLines());
			sources.put(entry.getKey(), text);
			for (String part : text.getParts()) {
				unique.putIfAbsent(part, unique.size());
			}
		}
		List<String> inputLines = new ArrayList<String>(unique.keySet());

		int max = Math.max(1, Math.min(maxBatch, service.getMaxBatch()));
		int size = inputLines.size();
		int rounds = (size + max - 1) / max;
		log.trace("Number of rounds {} (total texts {})", rounds, size);
		if (progress != null) {
			progress.accept(0, size);
		}

		List<String> translations = new ArrayList<String>();
		for (int i = 0; i < rounds; i++) {
			if (Thread.currentThread().isInterrupted()) {
				throw new TranslationCanceled();
			}
			int fromIndex = i * max;
			int toIndex = Math.min(fromIndex + max, size);
			log.trace("Round {}/{} ... from {} to {}", i + 1, rounds, fromIndex,
					toIndex);
			List<String> roundTranslation = service.translate(
					inputLines.subList(fromIndex, toIndex), fromLang, toLang);
			if (roundTranslation.size() != toIndex - fromIndex) {
				throw new TranslationException("Expected "
						+ (toIndex - fromIndex) + " translations, received "
						+ roundTranslation.size());
			}
			translations.addAll(roundTranslation);
			if (progress != null) {
				progress.accept(toIndex, size);
			}
		}

		Map<String, Entry> translated = new TreeMap<String, Entry>();
		for (Map.Entry<String, SubtitleText> source : sources.entrySet()) {
			List<String> parts = new ArrayList<String>();
			for (String part : source.getValue().getParts()) {
				parts.add(translations.get(unique.get(part)));
			}
			List<String> lines = source.getValue().fromTranslation(parts);
			if (!lines.isEmpty()) {
				Entry translatedEntry = new Entry();
				lines.forEach(translatedEntry::add);
				translated.put(source.getKey(), translatedEntry);
			}
		}
		return new Srt(null, translated, null);
	}

	/**
	 * Converts a subtitle file (SRT) into a Map, in which key in the timing of
	 * each subtitle entry, and the value is a List of String with the content
	 * of the entry.
	 * 
	 * @param file
	 * @throws IOException
	 */
	private void readSrt(String file) throws IOException {
		if (charset == null) {
			try (InputStream isForDetection = readSrtInputStream(file)) {
				charset = Charset.detect(isForDetection);
			}
			log.info(file + " detected charset " + charset);
		}

		try (BufferedReader br = new BufferedReader(
				new InputStreamReader(readSrtInputStream(file), charset))) {
			List<String> lines = new ArrayList<String>();
			String line;
			while ((line = br.readLine()) != null) {
				lines.add(line);
			}
			if (Vtt.isVtt(file)) {
				lines = Vtt.toSrtLines(lines);
			} else if (Ass.isAss(file)) {
				lines = Ass.toSrtLines(lines);
			}
			parseSrt(lines);
		}
	}

	/**
	 * Parses the lines of a SRT file. The parser is driven by the timing lines
	 * (instead of relying on blank lines and line positions), so it tolerates
	 * empty entries, extra blank or whitespace lines, a missing final blank
	 * line, a BOM, and non-standard timings (dot as decimal separator, no
	 * milliseconds, one-digit hours, or coordinates after the timing).
	 * 
	 * @param lines
	 *            lines of the SRT file
	 */
	private void parseSrt(List<String> lines) {
		String time = null;
		Entry entry = new Entry();
		String pendingIndex = null;

		for (String rawLine : lines) {
			String line = rawLine.replace("\uFEFF", "");
			String trimmed = line.trim();
			String normalizedTime = normalizeTime(trimmed);

			if (normalizedTime != null) {
				// New entry: the pending number (if any) was its index
				addEntry(time, entry);
				time = normalizedTime;
				entry = new Entry();
				pendingIndex = null;
			} else if (trimmed.isEmpty()) {
				continue;
			} else if (INDEX_PATTERN.matcher(trimmed).matches()) {
				// It can be the index of the next entry or a numeric text
				if (pendingIndex != null) {
					addLine(entry, time, pendingIndex);
				}
				pendingIndex = trimmed;
			} else {
				if (pendingIndex != null) {
					addLine(entry, time, pendingIndex);
					pendingIndex = null;
				}
				addLine(entry, time, line);
			}
		}
		if (pendingIndex != null) {
			addLine(entry, time, pendingIndex);
		}
		addEntry(time, entry);
	}

	private void addLine(Entry entry, String time, String line) {
		if (time == null) {
			// Text before the first timing line is ignored
			return;
		}
		if (line.indexOf(SrtUtils.TAG_INIT) != -1
				&& line.indexOf(SrtUtils.TAG_END) != -1) {
			line = removeTags(line);
		}
		if (!line.trim().isEmpty()) {
			entry.add(line);
			log.debug(line);
		}
	}

	private void addEntry(String time, Entry entry) {
		if (time == null || entry.size() == 0) {
			// Entries without text are discarded
			return;
		}
		Entry existing = subtitles.get(time);
		if (existing != null) {
			// Same timing twice: join the text of both entries
			existing.getSubtitleLines().addAll(entry.getSubtitleLines());
		} else {
			subtitles.put(time, entry);
		}
	}

	/**
	 * Normalizes a SRT timing line to the format
	 * "HH:mm:ss,SSS --> HH:mm:ss,SSS".
	 * 
	 * @param line
	 *            line to be checked
	 * @return the normalized timing, or null if the line is not a timing line
	 */
	public static String normalizeTime(String line) {
		Matcher matcher = TIME_PATTERN.matcher(line);
		if (!matcher.find()) {
			return null;
		}
		return formatTime(matcher, 1) + SrtUtils.SEP_SRT
				+ formatTime(matcher, 5);
	}

	private static String formatTime(Matcher matcher, int group) {
		String millis = matcher.group(group + 3);
		if (millis == null) {
			millis = "000";
		}
		millis = (millis + "00").substring(0, 3);
		return String.format("%02d:%s:%s,%s",
				Integer.parseInt(matcher.group(group)),
				matcher.group(group + 1), matcher.group(group + 2), millis);
	}

	public InputStream readSrtInputStream(String file)
			throws FileNotFoundException {
		InputStream inputStream = Thread.currentThread().getContextClassLoader()
				.getResourceAsStream(file);
		if (inputStream == null) {
			inputStream = new BufferedInputStream(new FileInputStream(file));
		}
		return inputStream;
	}

	public static String removeTags(String line) {
		return TAG_PATTERN.matcher(line).replaceAll("");
	}

	public Map<String, Entry> getSubtitles() {
		return subtitles;
	}

	public void resetSubtitles() {
		subtitles.clear();
	}

	public String getFileName() {
		return fileName;
	}

	public String getCharset() {
		return charset;
	}

}
