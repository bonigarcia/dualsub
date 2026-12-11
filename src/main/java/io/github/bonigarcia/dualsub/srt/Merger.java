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

import io.github.bonigarcia.dualsub.util.I18N;

import java.io.File;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Merger.
 * 
 * @author Boni Garcia (boni.gg@gmail.com)
 * @since 1.0.0
 */
public class Merger {

	private static final Logger log = LoggerFactory.getLogger(Merger.class);

	private final String outputFolder;
	private final MergeOptions options;

	/**
	 * @param outputFolder
	 *            folder of the merged files
	 * @param options
	 *            merge options
	 */
	public Merger(String outputFolder, MergeOptions options) {
		this.outputFolder = outputFolder;
		this.options = options;
	}

	public DualSrt mergeSubs(Srt srtLeft, Srt srtRigth) {
		DualSrt dualSrt = new DualSrt(options);

		Map<String, Entry> subtitlesLeft = srtLeft.getSubtitles();
		Map<String, Entry> subtitlesRight = srtRigth.getSubtitles();

		if (subtitlesLeft.isEmpty() || subtitlesRight.isEmpty()) {
			if (subtitlesLeft.isEmpty()) {
				dualSrt.addAll(new TreeMap<String, Entry>(subtitlesRight));
			} else if (subtitlesRight.isEmpty()) {
				dualSrt.addAll(new TreeMap<String, Entry>(subtitlesLeft));
			}
		} else {
			List<Synchronizer.Segment> segments = Synchronizer.merge(
					subtitlesLeft, subtitlesRight, options.getDesync(),
					options.getSnap(), options.getMinDuration(),
					Synchronizer.MAX_HOLD);
			long total = 0;
			long both = 0;
			for (Synchronizer.Segment segment : segments) {
				long duration = segment.getEnd() - segment.getStart();
				total += duration;
				if (!segment.getTop().isEmpty()
						&& !segment.getBottom().isEmpty()) {
					both += duration;
				}
				dualSrt.addEntry(
						SrtTime.timing(segment.getStart(), segment.getEnd()),
						new Entry[] { join(segment.getTop()),
								join(segment.getBottom()) });
			}
			dualSrt.setBilingualRatio(total == 0 ? 0 : (double) both / total);
			log.debug("Merged {} and {} entries in {} entries",
					subtitlesLeft.size(), subtitlesRight.size(),
					segments.size());
		}

		return dualSrt;
	}

	/**
	 * Copies the lines of the given entries in a new entry (the same entry can
	 * be shown in several segments, and the layout changes the lines).
	 */
	private static Entry join(List<Synchronizer.Cue> cues) {
		Entry entry = new Entry();
		for (Synchronizer.Cue cue : cues) {
			for (String line : cue.getEntry().getSubtitleLines()) {
				entry.add(line);
			}
		}
		return entry;
	}

	public String getMergedFileName(Srt subs1, Srt subs2) {
		String mergedFileName = "";
		if (options.isTranslate()) {
			Srt srt = subs1.getFileName() == null ? subs2 : subs1;
			File file = new File(srt.getFileName());
			String fileName = file.getName();
			int i = fileName.lastIndexOf('.');
			i = i == -1 ? fileName.length() : i;
			String extension = options.getFormat().extension();
			mergedFileName = getOutputFolder() + File.separator
					+ fileName.substring(0, i);
			if (options.isMerge()) {
				mergedFileName += " " + I18N.getText("Merger.merged.text");
			} else {
				mergedFileName += " " + I18N.getText("Merger.translated.text");
			}
			mergedFileName += extension;
		} else {
			String name = compareNames(subs1.getFileName(),
					subs2.getFileName());
			mergedFileName = getOutputFolder() + File.separator
					+ name.substring(0, name.length() - SrtUtils.SRT_EXT.length())
					+ options.getFormat().extension();
		}
		return mergedFileName;
	}

	/**
	 * It compares the input names of the SRTs (files) and gets the common
	 * beginning of both names, keeping the original characters (e.g. dots).
	 * For instance, "Movie.2019.720p.en.srt" and "Movie.2019.720p.es.srt"
	 * produce "Movie.2019.720p.srt".
	 * 
	 * @param str1
	 * @param str2
	 * @return
	 */
	public static String compareNames(String str1, String str2) {
		str1 = baseName(str1);
		str2 = baseName(str2);

		int i = 0;
		int max = Math.min(str1.length(), str2.length());
		while (i < max && str1.charAt(i) == str2.charAt(i)) {
			i++;
		}
		String finalName = str1.substring(0, i);
		if (i < str1.length() || i < str2.length()) {
			// Do not cut a word: "Movie.en" and "Movie.es" share "Movie.e",
			// but the common part is "Movie"
			if (cutsWord(str1, i) || cutsWord(str2, i)) {
				while (!finalName.isEmpty() && Character.isLetterOrDigit(
						finalName.charAt(finalName.length() - 1))) {
					finalName = finalName.substring(0,
							finalName.length() - 1);
				}
			}
			// Remove separators (and opening brackets) at the end of the
			// common part, e.g. "Movie (" or "Movie.720p."
			finalName = finalName.replaceAll("[\\s._\\-(\\[{]+$", "");
		}
		if (finalName.isEmpty()) {
			finalName = I18N.getText("Merger.finalName.text").trim();
		}
		return finalName + SrtUtils.SRT_EXT;
	}

	private static boolean cutsWord(String name, int i) {
		return i > 0 && i < name.length()
				&& Character.isLetterOrDigit(name.charAt(i - 1))
				&& Character.isLetterOrDigit(name.charAt(i));
	}

	private static String baseName(String fileName) {
		String name = new File(fileName).getName();
		String lower = name.toLowerCase();
		if (lower.matches(".*\\.(srt|vtt|ass|ssa|mkv|mks|webm)$")) {
			name = name.substring(0, name.lastIndexOf('.'));
		}
		return name;
	}

	public String getOutputFolder() {
		return outputFolder;
	}

	public MergeOptions getOptions() {
		return options;
	}

}
