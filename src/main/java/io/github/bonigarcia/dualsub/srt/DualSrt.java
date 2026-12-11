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

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.Charset;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.CodingErrorAction;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.github.bonigarcia.dualsub.util.I18N;

/**
 * DualSrt.
 * 
 * @author Boni Garcia (boni.gg@gmail.com)
 * @since 1.0.0
 */
public class DualSrt {

	private static final Logger log = LoggerFactory.getLogger(DualSrt.class);

	private TreeMap<String, Entry[]> subtitles;

	private final MergeOptions options;
	private final Layout layout;
	private boolean prepared;

	private final String SPACE_HTML = "&nbsp;";

	public DualSrt(MergeOptions options) {
		this.options = options;
		this.layout = new Layout(options);
		this.subtitles = new TreeMap<String, Entry[]>();
	}

	public void addEntry(String time, Entry[] entries) {
		this.subtitles.put(time, entries);
	}

	public void addAll(Map<String, Entry> allSubs) {
		for (String t : allSubs.keySet()) {
			addEntry(t, new Entry[] { allSubs.get(t) });
		}
	}

	private void addPadding() {
		Map<String, Entry[]> output = new TreeMap<String, Entry[]>();
		Entry[] newEntry;

		for (String t : subtitles.keySet()) {
			newEntry = new Entry[2];
			for (int i = 0; i < 2; i++) {
				if (isLong(subtitles.get(t)[i])) {
					newEntry[i] = this.splitEntry(subtitles.get(t)[i]);
				} else {
					newEntry[i] = this.noSplitEntry(subtitles.get(t)[i]);
				}
				output.put(t, newEntry);
			}
		}
		subtitles = new TreeMap<String, Entry[]>(output);
	}

	/**
	 * It checks whether or not an entry (collection of entries) is long (width
	 * upper than half_width)
	 * 
	 * @param entry
	 * @return
	 */
	private boolean isLong(Entry entry) {
		boolean split = false;
		float width;
		for (int i = 0; i < entry.size(); i++) {
			width = layout.getWidth(entry.get(i));
			if (width > layout.getHalfWidth()) {
				split = true;
				break;
			}
		}
		return split;
	}

	/**
	 * It converts and entry adding the padding and splitting lines.
	 * 
	 * @param entry
	 * @return
	 */
	private Entry splitEntry(Entry entry) {
		Entry newEntry = new Entry();

		String append = "";
		for (int i = 0; i < entry.size(); i++) {
			append += entry.get(i) + layout.getSpace();
		}
		append = append.trim();
		String[] words = append.split(layout.getSpace());

		List<String> ensuredArray = ensureArray(words);

		String newLine = "";
		for (int i = 0; i < ensuredArray.size(); i++) {
			if (newLine.isEmpty() || layout.getWidth(
					newLine + ensuredArray.get(i)) < layout.getHalfWidth()) {
				newLine += ensuredArray.get(i) + layout.getSpace();
			} else {
				newEntry.add(convertLine(newLine.trim()));
				newLine = ensuredArray.get(i) + layout.getSpace();
			}
		}
		if (!newLine.isEmpty()) {
			newEntry.add(convertLine(newLine.trim()));
		}

		return newEntry;
	}

	/**
	 * It converts and entry adding the padding but without splitting lines.
	 * 
	 * @param entry
	 * @return
	 */
	private Entry noSplitEntry(Entry entry) {
		Entry newEntry = new Entry(entry);
		for (int i = 0; i < entry.size(); i++) {
			newEntry.set(i, convertLine(entry.get(i)));
		}
		return newEntry;
	}

	/**
	 * Ensures that no word is wider than half of the screen, splitting the
	 * words that are too wide in several pieces.
	 * 
	 * @param words
	 * @return
	 */
	private List<String> ensureArray(String[] words) {
		List<String> ensured = new LinkedList<String>();
		for (String s : words) {
			while (s.length() > 1
					&& layout.getWidth(s) > layout.getHalfWidth()) {
				int end = s.length() - 1;
				while (end > 1 && layout.getWidth(s.substring(0, end)) > layout
						.getHalfWidth()) {
					end--;
				}
				ensured.add(s.substring(0, end));
				s = s.substring(end);
			}
			ensured.add(s);
		}
		return ensured;
	}

	/**
	 * It adds the padding (SEPARATOR + SPACEs) to a single line.
	 * 
	 * @param line
	 * @return
	 */
	private String convertLine(String line) {
		float width = layout.getWidth(line);
		double diff = ((layout.getHalfWidth() - width)
				/ layout.getSpaceWidth()) / 2;
		double rest = diff % 1;
		int numSpaces = (int) Math.floor(diff);
		String additional = (rest >= 0.5) ? layout.getPadding() : "";

		if (numSpaces < 0) {
			numSpaces = 0;
		}
		String newLine = layout.getSeparator()
				+ layout.getPadding().repeat(numSpaces + 1)
				+ additional + line
				+ layout.getPadding().repeat(numSpaces + 1)
				+ layout.getSeparator();

		return newLine;
	}

	public void processDesync(String time, Entry desyncEntry) {
		TreeMap<String, Entry[]> newSubtitles = new TreeMap<String, Entry[]>();
		String[] keys = subtitles.keySet().toArray(new String[0]);

		long initTime = SrtTime.start(time);
		long endTime = SrtTime.end(time);
		int top = 0, down = keys.length;
		boolean topOver = false, downOver = false;
		int from, to;

		for (String t : keys) {
			long iTime = SrtTime.start(t);
			long jTime = SrtTime.end(t);

			if (iTime <= initTime) {
				top++;
			}
			if (jTime >= endTime) {
				down--;
			}
			if (iTime <= initTime && jTime >= initTime) {
				topOver = true;
			}
			if (iTime <= endTime && jTime >= endTime) {
				downOver = true;
			}
		}
		from = top - 1 + (topOver ? 0 : 1);
		to = down - (downOver ? 0 : 1);

		log.debug("{} TOP {} DOWN {} TOPOVER {} DOWNOVER {} SIZE {} FROM {} TO {} {}",
				time, top, down, topOver, downOver, keys.length, from, to,
				desyncEntry.getSubtitleLines());
		String mixedTime = mixTime(keys, initTime, endTime, from, to);
		log.debug(mixedTime);

		Entry newEntryLeft = new Entry();
		Entry newEntryRight = new Entry();
		for (int i = from; i <= to; i++) {
			newEntryLeft.addAll(subtitles.get(keys[i])[0]);
			newEntryRight.addAll(subtitles.get(keys[i])[1]);
		}
		newEntryRight.addAll(desyncEntry);

		if (top != 0) {
			newSubtitles.putAll(subtitles.subMap(subtitles.firstKey(), true,
					keys[top - 1], !topOver));
		}
		newSubtitles.put(mixedTime,
				new Entry[] { newEntryLeft, newEntryRight });
		if (down != keys.length) {
			newSubtitles.putAll(subtitles.subMap(keys[down], !downOver,
					subtitles.lastKey(), true));
		}

		subtitles = newSubtitles;
	}

	private String mixTime(String[] keys, long initTime, long endTime,
			int from, int to) {
		long initCandidate = initTime;
		long endCandidate = endTime;
		long initFromTime = initTime;
		long endToTime = endTime;

		if (to >= 0 && to >= from) {
			if (from < keys.length) {
				initFromTime = SrtTime.start(keys[from]);
			}
			if (to < keys.length) {
				endToTime = SrtTime.end(keys[to]);
			}

			switch (options.getDesync()) {
			case LEFT:
				initCandidate = initFromTime;
				endCandidate = endToTime;
				break;
			case RIGHT:
				initCandidate = initTime;
				endCandidate = endTime;
				break;
			case MAX:
				initCandidate = Math.min(initTime, initFromTime);
				endCandidate = Math.max(endTime, endToTime);
				break;
			case MIN:
				initCandidate = Math.max(initTime, initFromTime);
				endCandidate = Math.min(endTime, endToTime);
				break;
			}
		}

		return SrtTime.timing(initCandidate, endCandidate);
	}

	/**
	 * Writes the merged subtitles in a SRT file. The characters of the
	 * subtitles that cannot be encoded with the given charset are dropped.
	 * 
	 * @param fileOuput
	 *            path of the output file
	 * @throws IOException
	 */
	public void writeSrt(String fileOuput) throws IOException {
		prepare();

		Charset charset = Charset.forName(options.getCharset());
		CharsetEncoder encoder = charset.newEncoder();
		encoder.onMalformedInput(CodingErrorAction.IGNORE);
		encoder.onUnmappableCharacter(CodingErrorAction.IGNORE);
		ByteBuffer entries = encoder.encode(CharBuffer.wrap(formatEntries()));
		ByteBuffer signature = ByteBuffer
				.wrap(formatSignature().getBytes(charset));

		try (FileOutputStream fileOutputStream = new FileOutputStream(
				new File(fileOuput));
				FileChannel fileChannel = fileOutputStream.getChannel()) {
			fileChannel.write(entries);
			fileChannel.write(signature);
		}
	}

	/**
	 * Returns the merged subtitles in SRT format.
	 * 
	 * @return content of the SRT file
	 */
	public String toSrt() {
		prepare();
		return formatEntries() + formatSignature();
	}

	/**
	 * Applies the layout (padding or single lines) and the extension of the
	 * timings. It is done only once, even if the output is written several
	 * times.
	 */
	private void prepare() {
		if (prepared) {
			return;
		}
		prepared = true;
		boolean horizontal = layout.isHorizontal();
		if (!horizontal && (!options.isTranslate() || options.isMerge())) {
			addPadding();
		}
		if (options.isExtend()) {
			shiftSubs(options.getExtensionMillis(), options.isProgressive());
		}
		if (horizontal) {
			// Each subtitle in a single line
			for (Entry[] entries : subtitles.values()) {
				for (Entry entry : entries) {
					List<String> subtitleLines = entry.getSubtitleLines();
					String newLine = String.join(" ", subtitleLines).trim();
					subtitleLines.clear();
					subtitleLines.add(newLine);
				}
			}
		}
	}

	private String formatEntries() {
		boolean horizontal = layout.isHorizontal();
		String blankLine = horizontal ? "" : layout.getBlankLine();
		String separator = layout.getSeparator().trim().isEmpty() ? SPACE_HTML
				: layout.getSeparator();
		String horizontalSeparator = SrtUtils.EOL
				+ (layout.isUsingSeparator() ? separator + SrtUtils.EOL : "");

		StringBuilder out = new StringBuilder();
		int j = 0;
		for (Map.Entry<String, Entry[]> subtitle : subtitles.entrySet()) {
			out.append(++j).append(SrtUtils.EOL);
			out.append(subtitle.getKey()).append(SrtUtils.EOL);

			Entry[] entries = subtitle.getValue();
			int limit = entries.length > 1
					? Math.max(entries[0].size(), entries[1].size())
					: entries[0].size();
			for (int i = 0; i < limit; i++) {
				String line;
				if (horizontal) {
					// Each subtitle in its own line, skipping the empty ones
					List<String> parts = new LinkedList<String>();
					if (i < entries[0].size()
							&& !entries[0].get(i).isEmpty()) {
						parts.add(String.format(layout.getLeftFormat(),
								entries[0].get(i)));
					}
					if (entries.length > 1 && i < entries[1].size()
							&& !entries[1].get(i).isEmpty()) {
						parts.add(String.format(layout.getRightFormat(),
								entries[1].get(i)));
					}
					line = String.join(horizontalSeparator, parts);
				} else {
					String left = i < entries[0].size() ? entries[0].get(i)
							: blankLine;
					line = String.format(layout.getLeftFormat(), left);
					if (entries.length > 1) {
						String right = i < entries[1].size()
								? entries[1].get(i)
								: blankLine;
						line += String.format(layout.getRightFormat(),
								right);
					}
				}
				if (!line.isEmpty()) {
					out.append(line).append(SrtUtils.EOL);
				}
			}
			out.append(SrtUtils.EOL);
		}
		return out.toString();
	}

	private String formatSignature() {
		StringBuilder out = new StringBuilder();
		for (String s : signature()) {
			out.append(s).append(SrtUtils.EOL);
		}
		return out.append(SrtUtils.EOL).toString();
	}

	/**
	 * Adds an entry in the end of the merged subtitles with the program author.
	 * 
	 * @param subs
	 * @throws ParseException
	 */
	private List<String> signature() {
		boolean translate = options.isTranslate();
		boolean merge = options.isMerge();
		List<String> signature = new LinkedList<String>();
		if (subtitles.isEmpty()) {
			return signature;
		}
		long end = SrtTime.end(subtitles.lastKey());
		String newTime = SrtTime.timing(end + options.getSignatureGap(),
				end + options.getSignatureTime());
		signature.add(String.valueOf(subtitles.size() + 1));
		signature.add(newTime);
		String signatureText = "";
		if (translate && merge) {
			signatureText = I18N.getText("Merger.signatureboth.text");
		} else if (translate && !merge) {
			signatureText = I18N.getText("Merger.signaturetranslated.text");
		} else {
			signatureText = I18N.getText("Merger.signature.text");
		}
		signature.add(signatureText);
		signature.add(I18N.getText("Merger.signature.url"));
		return signature;
	}

	/**
	 * This method extends the duration of each subtitle 1 second (EXTENSION).
	 * If the following subtitle is located inside that extension, the extension
	 * will be only until the beginning of this next subtitle minus 20
	 * milliseconds (GAP). A subtitle is never shortened (e.g. when it overlaps
	 * with the next one).
	 * 
	 */
	public void shiftSubs(int extension, boolean progressive) {
		TreeMap<String, Entry[]> newSubtitles = new TreeMap<String, Entry[]>();

		String timeBefore = null;
		long tsBeforeInit = 0;
		long tsBeforeEnd = 0;
		String newTime;
		Entry[] entries;
		int shiftTime = extension;

		for (String t : subtitles.keySet()) {
			if (timeBefore != null) {
				long init = SrtTime.start(t);
				entries = subtitles.get(timeBefore);
				if (progressive) {
					shiftTime = extension * (entries.length > 1
							? Math.max(entries[0].size(), entries[1].size())
							: entries[0].size());
				}
				if (tsBeforeEnd + shiftTime < init) {
					newTime = SrtTime.timing(tsBeforeInit,
							tsBeforeEnd + shiftTime);
					log.debug("Shift {} to {} ... extension {}", timeBefore,
							newTime, shiftTime);
				} else {
					// Extend until the next entry, but never shorten
					newTime = SrtTime.timing(tsBeforeInit,
							Math.max(tsBeforeEnd, init - options.getGap()));
					log.debug("Shift {} to {}", timeBefore, newTime);
				}
				newSubtitles.put(newTime, entries);
			}
			timeBefore = t;
			tsBeforeInit = SrtTime.start(timeBefore);
			tsBeforeEnd = SrtTime.end(timeBefore);
		}

		// Last entry
		if (timeBefore != null) {
			entries = subtitles.get(timeBefore);
			if (progressive) {
				extension *= entries.length > 1
						? Math.max(entries[0].size(), entries[1].size())
						: entries[0].size();
			}
			newTime = SrtTime.timing(tsBeforeInit, tsBeforeEnd + extension);
			newSubtitles.put(newTime, entries);
		}

		subtitles = newSubtitles;
	}

	public int size() {
		return subtitles.size();
	}


}
