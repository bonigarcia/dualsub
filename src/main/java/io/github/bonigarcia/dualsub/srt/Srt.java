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
import java.io.Reader;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import java.util.prefs.Preferences;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.github.bonigarcia.dualsub.gui.DualSub;
import io.github.bonigarcia.dualsub.translate.Translator;
import io.github.bonigarcia.dualsub.util.Charset;

/**
 * Srt.
 * 
 * @author Boni Garcia (boni.gg@gmail.com)
 * @since 1.0.0
 */
public class Srt {

	private static final Logger log = LoggerFactory.getLogger(Merger.class);

	private static final Pattern TIME_PATTERN = Pattern.compile(
			"^(\\d{1,2}):(\\d{2}):(\\d{2})(?:[,.](\\d{1,3}))?\\s*-->\\s*"
					+ "(\\d{1,2}):(\\d{2}):(\\d{2})(?:[,.](\\d{1,3}))?");
	private static final Pattern INDEX_PATTERN = Pattern.compile("\\d+");

	private Map<String, Entry> subtitles;
	private String fileName;
	private String charset;

	public Srt(String fileName) throws IOException {
		this.fileName = fileName;
		this.subtitles = new TreeMap<String, Entry>();
		this.readSrt(fileName);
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

	public Srt(Srt inputSrt, String fromLang, String toLang, String charset,
			DualSub parent) throws IOException {
		this.subtitles = new TreeMap<String, Entry>();
		Map<String, Entry> subtitlesToTranslate = inputSrt.getSubtitles();
		String lineToTranslate;
		Entry translatedEntry;

		Preferences preferences;
		Properties properties;

		if (parent != null) {
			preferences = parent.getPreferences();
			properties = parent.getProperties();
		} else {
			preferences = Preferences.userNodeForPackage(DualSub.class);

			properties = new Properties();
			InputStream inputStream = Thread.currentThread()
					.getContextClassLoader()
					.getResourceAsStream("dualsub.properties");
			Reader reader = new InputStreamReader(inputStream,
					Charset.ISO88591);
			properties.load(reader);
		}

		Translator.getInstance().setPreferences(preferences);

		List<String> inputLines = new ArrayList<String>();

		for (String time : subtitlesToTranslate.keySet()) {
			lineToTranslate = "";
			for (String line : subtitlesToTranslate.get(time)
					.getSubtitleLines()) {
				lineToTranslate += line + " ";
			}
			inputLines.add(lineToTranslate.trim());
		}

		int max = Math.min(
				Integer.parseInt(
						properties.getProperty("maxTranslationBatch")),
				Translator.getInstance().getMaxBatch());
		int size = inputLines.size();
		int rounds = (size + max - 1) / max;
		log.trace("Number of rounds {} (total lines {})", rounds, size);

		List<String> translations = new ArrayList<String>();
		for (int i = 0; i < rounds; i++) {
			int fromIndex = i * max;
			int toIndex = fromIndex + max;
			if (toIndex > size) {
				toIndex = size;
			}

			log.trace("Round {}/{} ... from {} to {}", i + 1, rounds, fromIndex,
					toIndex);

			List<String> roundTranslation = Translator.getInstance().translate(
					inputLines.subList(fromIndex, toIndex), fromLang, toLang);

			log.trace("Adding {} translation to result",
					roundTranslation.size());
			log.trace("Translation list {} ", roundTranslation);
			translations.addAll(roundTranslation);
		}

		Iterator<String> iterator = translations.iterator();

		for (String time : subtitlesToTranslate.keySet()) {
			translatedEntry = new Entry();
			translatedEntry.add(iterator.next());
			subtitles.put(time, translatedEntry);
		}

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
		try (InputStream isForDetection = readSrtInputStream(file)) {
			charset = Charset.detect(isForDetection);
		}
		log.info(file + " detected charset " + charset);

		try (BufferedReader br = new BufferedReader(
				new InputStreamReader(readSrtInputStream(file), charset))) {
			List<String> lines = new ArrayList<String>();
			String line;
			while ((line = br.readLine()) != null) {
				lines.add(line);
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
		Pattern pattern = Pattern.compile("<([^>]+)>");
		Matcher matcher = pattern.matcher(line);
		return matcher.replaceAll("");
	}

	public void log() {
		Entry list;
		for (String time : subtitles.keySet()) {
			list = subtitles.get(time);
			for (int i = 0; i < list.size(); i++) {
				log.info(time + " " + list.get(i) + " ");
			}
			log.info("");
		}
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
