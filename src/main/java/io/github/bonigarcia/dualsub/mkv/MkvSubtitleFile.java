/*
 * (C) Copyright 2026 Boni Garcia (http://bonigarcia.github.io/)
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
package io.github.bonigarcia.dualsub.mkv;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import io.github.bonigarcia.dualsub.srt.Entry;
import io.github.bonigarcia.dualsub.srt.Srt;
import io.github.bonigarcia.dualsub.srt.SrtUtils;

/**
 * Reference to a subtitle track inside a MKV file. It extends File so it can
 * be stored in the subtitle lists of the GUI together with plain SRT files.
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
public class MkvSubtitleFile extends File {

	private static final long serialVersionUID = 1L;

	private final MkvTrack track;

	public MkvSubtitleFile(File mkvFile, MkvTrack track) {
		super(mkvFile.getAbsolutePath());
		this.track = track;
	}

	public MkvTrack getTrack() {
		return track;
	}

	/** Text shown in the subtitle list, e.g. "movie.mkv · #3 spa [SRT]". */
	public String getDisplayName() {
		return getName() + " · " + track.getLabel();
	}

	/**
	 * Name used for the output: the MKV name with ".srt" extension, so two
	 * tracks of the same video produce "movie.srt".
	 */
	public String getSrtFileName() {
		String path = getAbsolutePath();
		int dot = path.lastIndexOf('.');
		int sep = path.lastIndexOf(File.separatorChar);
		if (dot > sep) {
			path = path.substring(0, dot);
		}
		return path + SrtUtils.SRT_EXT;
	}

	/** Reads the track and converts it to a Srt. */
	public Srt toSrt() throws IOException {
		List<MkvSubtitle> subtitles = MkvParser
				.extract(this, Collections.singleton(track.getNumber()))
				.get(track.getNumber());
		return toSrt(subtitles);
	}

	public Srt toSrt(List<MkvSubtitle> subtitles) {
		return new Srt(getSrtFileName(), toEntries(subtitles),
				StandardCharsets.UTF_8.name());
	}

	public static Map<String, Entry> toEntries(List<MkvSubtitle> subtitles) {
		Map<String, Entry> out = new TreeMap<String, Entry>();
		for (MkvSubtitle subtitle : subtitles) {
			String time = formatTime(subtitle.getStart()) + SrtUtils.SEP_SRT
					+ formatTime(subtitle.getEnd());
			Entry entry = out.get(time);
			if (entry == null) {
				entry = new Entry();
			}
			for (String line : subtitle.getText().split("\n")) {
				if (line.contains(SrtUtils.TAG_INIT)
						&& line.contains(SrtUtils.TAG_END)) {
					line = Srt.removeTags(line);
				}
				line = line.trim();
				if (!line.isEmpty()) {
					entry.add(line);
				}
			}
			if (entry.size() > 0) {
				out.put(time, entry);
			}
		}
		return out;
	}

	/** Formats milliseconds as SRT time (HH:mm:ss,SSS). */
	public static String formatTime(long ms) {
		long hours = ms / 3600000;
		long minutes = (ms / 60000) % 60;
		long seconds = (ms / 1000) % 60;
		long millis = ms % 1000;
		return String.format(Locale.ROOT, "%02d:%02d:%02d,%03d", hours, minutes, seconds,
				millis);
	}

	@Override
	public boolean equals(Object obj) {
		if (!(obj instanceof MkvSubtitleFile)) {
			return false;
		}
		MkvSubtitleFile other = (MkvSubtitleFile) obj;
		return super.equals(obj)
				&& other.track.getNumber() == track.getNumber();
	}

	@Override
	public int hashCode() {
		return super.hashCode() * 31 + (int) track.getNumber();
	}

	@Override
	public String toString() {
		return getDisplayName();
	}
}
