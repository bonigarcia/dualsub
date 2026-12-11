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
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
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
	private double bilingualRatio;

	private final String SPACE_HTML = "&nbsp;";

	/** Name of the charset UTF-8 with byte order mark (only for SRT). */
	public static final String UTF8_BOM = "UTF-8-BOM";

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

	/**
	 * Writes the merged subtitles in a file, in the format of the options. The
	 * charset of the options is used only in SRT (WebVTT and ASS are always
	 * UTF-8). The characters that cannot be encoded with the charset are
	 * dropped.
	 * 
	 * @param fileOuput
	 *            path of the output file
	 * @throws IOException
	 */
	public void write(String fileOuput) throws IOException {
		OutputFormat format = options.getFormat();
		String charsetName = options.getCharset();
		boolean bom = format == OutputFormat.SRT
				&& charsetName.equalsIgnoreCase(UTF8_BOM);
		Charset charset = format == OutputFormat.SRT && !bom
				? Charset.forName(charsetName)
				: StandardCharsets.UTF_8;
		CharsetEncoder encoder = charset.newEncoder();
		encoder.onMalformedInput(CodingErrorAction.IGNORE);
		encoder.onUnmappableCharacter(CodingErrorAction.IGNORE);
		String text = format();
		if (bom) {
			text = "\uFEFF" + text;
		}
		ByteBuffer content = encoder.encode(CharBuffer.wrap(text));

		try (FileOutputStream fileOutputStream = new FileOutputStream(
				new File(fileOuput));
				FileChannel fileChannel = fileOutputStream.getChannel()) {
			fileChannel.write(content);
		}
	}

	/**
	 * Same as {@link #write(String)}.
	 */
	public void writeSrt(String fileOuput) throws IOException {
		write(fileOuput);
	}

	/**
	 * Returns the merged subtitles in the format of the options.
	 * 
	 * @return content of the file
	 */
	public String format() {
		switch (options.getFormat()) {
		case VTT:
			return toVtt();
		case ASS:
			return toAss();
		default:
			return toSrt();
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
	 * Returns the merged subtitles in WebVTT format.
	 * 
	 * @return content of the WebVTT file
	 */
	public String toVtt() {
		prepare();
		return DualFormats.vtt(getCues(), options, signatureLines(),
				signatureTiming());
	}

	/**
	 * Returns the merged subtitles in ASS format.
	 * 
	 * @return content of the ASS file
	 */
	public String toAss() {
		prepare();
		return DualFormats.ass(getCues(), options, signatureLines(),
				signatureTiming());
	}

	/**
	 * Merged subtitles after the layout and the extension of the timings, e.g.
	 * to preview them. In the side by side layout, both lists of lines have
	 * the same size (the columns, padded with spaces).
	 *
	 * @return merged subtitles, sorted by time
	 */
	public List<Cue> getCues() {
		prepare();
		boolean side = !layout.isHorizontal();
		List<Cue> cues = new ArrayList<Cue>();
		for (Map.Entry<String, Entry[]> subtitle : subtitles.entrySet()) {
			Entry[] entries = subtitle.getValue();
			List<String> top = lines(entries[0]);
			List<String> bottom = entries.length > 1 ? lines(entries[1])
					: new ArrayList<String>();
			if (side && entries.length > 1) {
				while (top.size() < bottom.size()) {
					top.add(layout.getBlankLine());
				}
				while (bottom.size() < top.size()) {
					bottom.add(layout.getBlankLine());
				}
			}
			cues.add(new Cue(SrtTime.start(subtitle.getKey()),
					SrtTime.end(subtitle.getKey()), top, bottom));
		}
		return cues;
	}

	private static List<String> lines(Entry entry) {
		List<String> lines = new ArrayList<String>();
		if (entry != null) {
			for (String line : entry.getSubtitleLines()) {
				if (!line.trim().isEmpty()) {
					lines.add(line);
				}
			}
		}
		return lines;
	}

	/**
	 * Fraction of the time (0 to 1) in which both languages are shown, before
	 * extending the subtitles.
	 */
	public double getBilingualRatio() {
		return bilingualRatio;
	}

	void setBilingualRatio(double bilingualRatio) {
		this.bilingualRatio = bilingualRatio;
	}

	/**
	 * A merged subtitle: its timing (ms) and the lines of each language.
	 */
	public static final class Cue {
		private final long start;
		private final long end;
		private final List<String> top;
		private final List<String> bottom;

		public Cue(long start, long end, List<String> top,
				List<String> bottom) {
			this.start = start;
			this.end = end;
			this.top = Collections.unmodifiableList(top);
			this.bottom = Collections.unmodifiableList(bottom);
		}

		public long getStart() {
			return start;
		}

		public long getEnd() {
			return end;
		}

		/** Lines of the top (left) subtitle. */
		public List<String> getTop() {
			return top;
		}

		/** Lines of the bottom (right) subtitle. */
		public List<String> getBottom() {
			return bottom;
		}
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
		if (horizontal && options.isJoinLines()) {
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
					// All the lines of the top subtitle, then the bottom one
					if (i > 0) {
						break;
					}
					line = String.join(SrtUtils.EOL,
							horizontalLines(entries, separator));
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

	private List<String> horizontalLines(Entry[] entries, String separator) {
		List<String> top = new ArrayList<String>();
		for (String line : lines(entries[0])) {
			top.add(String.format(layout.getLeftFormat(), line));
		}
		List<String> bottom = new ArrayList<String>();
		if (entries.length > 1) {
			for (String line : lines(entries[1])) {
				bottom.add(String.format(layout.getRightFormat(), line));
			}
			if (options.isKeepPosition()) {
				if (top.isEmpty() && !bottom.isEmpty()) {
					top.add(SPACE_HTML);
				} else if (bottom.isEmpty() && !top.isEmpty()) {
					bottom.add(SPACE_HTML);
				}
			}
		}
		List<String> out = new ArrayList<String>(top);
		if (layout.isUsingSeparator() && !lines(entries[0]).isEmpty()
				&& entries.length > 1 && !lines(entries[1]).isEmpty()) {
			out.add(separator);
		}
		out.addAll(bottom);
		return out;
	}

	private String formatSignature() {
		long[] timing = signatureTiming();
		if (timing == null) {
			return SrtUtils.EOL;
		}
		StringBuilder out = new StringBuilder();
		out.append(subtitles.size() + 1).append(SrtUtils.EOL);
		out.append(SrtTime.timing(timing[0], timing[1])).append(SrtUtils.EOL);
		for (String s : signatureLines()) {
			out.append(s).append(SrtUtils.EOL);
		}
		return out.append(SrtUtils.EOL).toString();
	}

	/**
	 * @return start and end (ms) of the final entry with the credit to
	 *         DualSub, or null if there is no such entry
	 */
	private long[] signatureTiming() {
		if (!options.isSignature() || subtitles.isEmpty()) {
			return null;
		}
		long end = SrtTime.end(subtitles.lastKey());
		return new long[] { end + options.getSignatureGap(),
				end + options.getSignatureTime() };
	}

	/**
	 * Lines of the final entry with the credit to DualSub.
	 */
	private List<String> signatureLines() {
		boolean translate = options.isTranslate();
		boolean merge = options.isMerge();
		List<String> signature = new LinkedList<String>();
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
