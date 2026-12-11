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
import java.text.ParseException;
import java.util.Map;
import java.util.Properties;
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

	private String outputFolder;
	private int extension;
	private boolean extend;
	private boolean progressive;
	private Properties properties;
	private String charset;
	private int desynch;
	private boolean translate;
	private boolean merge;

	public Merger(String outputFolder, boolean extend, int extension,
			boolean progressive, Properties properties, String charset,
			int desynch, boolean translate, boolean merge) {
		this.outputFolder = outputFolder;
		this.extend = extend;
		// Extension should be in ms, and GUI asks for it in seconds
		this.extension = 1000 * extension;
		this.progressive = progressive;
		this.properties = properties;
		this.charset = charset;
		this.desynch = desynch;
		this.translate = translate;
		this.merge = merge;
	}

	public DualSrt mergeSubs(Srt srtLeft, Srt srtRigth) throws ParseException {
		DualSrt dualSrt = new DualSrt(properties, getDesynch(), extend,
				extension, progressive);

		Map<String, Entry> subtitlesLeft = new TreeMap<String, Entry>(
				srtLeft.getSubtitles());
		Map<String, Entry> subtitlesRight = new TreeMap<String, Entry>(
				srtRigth.getSubtitles());

		if (subtitlesLeft.isEmpty() || subtitlesRight.isEmpty()) {
			if (subtitlesLeft.isEmpty()) {
				dualSrt.addAll(subtitlesRight);
			} else if (subtitlesRight.isEmpty()) {
				dualSrt.addAll(subtitlesLeft);
			}
		} else {
			for (String t : subtitlesLeft.keySet()) {
				if (subtitlesRight.containsKey(t)) {
					dualSrt.addEntry(t, new Entry[] { subtitlesLeft.get(t),
							subtitlesRight.get(t) });
					subtitlesRight.remove(t);
				} else {
					dualSrt.addEntry(t, new Entry[] { subtitlesLeft.get(t),
							new Entry() });
				}
			}

			if (!subtitlesRight.isEmpty()) {
				for (String t : subtitlesRight.keySet()) {
					log.debug("Desynchronization on " + t + " "
							+ subtitlesRight.get(t).subtitleLines);
					dualSrt.processDesync(t, subtitlesRight.get(t));
				}
			}
		}

		return dualSrt;
	}

	public String getMergedFileName(Srt subs1, Srt subs2) {
		String mergedFileName = "";
		if (translate) {
			Srt srt = subs1.getFileName() == null ? subs2 : subs1;
			File file = new File(srt.getFileName());
			String fileName = file.getName();
			int i = fileName.lastIndexOf('.');
			i = i == -1 ? fileName.length() - 1 : i;
			String extension = fileName.substring(i);
			mergedFileName = getOutputFolder() + File.separator
					+ fileName.substring(0, i);
			if (merge) {
				mergedFileName += " " + I18N.getText("Merger.merged.text");
			} else {
				mergedFileName += " " + I18N.getText("Merger.translated.text");
			}
			mergedFileName += extension;
		} else {
			mergedFileName = getOutputFolder() + File.separator
					+ compareNames(subs1.getFileName(), subs2.getFileName());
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
		if (name.toLowerCase().endsWith(SrtUtils.SRT_EXT)) {
			name = name.substring(0, name.length() - SrtUtils.SRT_EXT.length());
		}
		return name;
	}

	public String getOutputFolder() {
		return outputFolder;
	}

	public boolean isProgressive() {
		return progressive;
	}

	public void setCharset(String charset) {
		this.charset = charset;
	}

	public String getCharset() {
		return charset;
	}

	public boolean isTranslate() {
		return translate;
	}

	public boolean isMerge() {
		return merge;
	}

	/**
	 * 0 = left; 1 = right; 2 = max; 3 = min
	 * 
	 * @return
	 */
	public int getDesynch() {
		return desynch;
	}

}
