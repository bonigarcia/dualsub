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

import java.util.ArrayList;
import java.util.List;

/**
 * Heuristics to preselect the left and right subtitle tracks of a MKV file,
 * and to repeat a choice on other files (e.g. the episodes of a season).
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
public class MkvTrackSelector {

	private MkvTrackSelector() {
	}

	public static List<MkvTrack> supported(List<MkvTrack> tracks) {
		List<MkvTrack> out = new ArrayList<MkvTrack>();
		for (MkvTrack track : tracks) {
			if (track.isSupported()) {
				out.add(track);
			}
		}
		return out;
	}

	/**
	 * Proposes the tracks for left and right subtitles. Languages used last
	 * time are preferred; otherwise, the side where the file was added gets
	 * the first full (not forced) track, and the other side gets a track in a
	 * different language (if any).
	 *
	 * @return array with the left and right tracks (elements can be null)
	 */
	public static MkvTrack[] preselect(List<MkvTrack> tracks,
			String lastLeftLanguage, String lastRightLanguage,
			boolean addedToLeft) {
		List<MkvTrack> candidates = supported(tracks);
		MkvTrack left = byLanguage(candidates, lastLeftLanguage, null);
		MkvTrack right = byLanguage(candidates, lastRightLanguage, left);

		MkvTrack target = addedToLeft ? left : right;
		MkvTrack other = addedToLeft ? right : left;
		if (target == null) {
			target = first(candidates, other);
		}
		if (other == null) {
			other = firstOtherLanguage(candidates, target);
		}
		return addedToLeft ? new MkvTrack[] { target, other }
				: new MkvTrack[] { other, target };
	}

	/**
	 * Finds the track equivalent to the template in another file: same
	 * language, name and format; then same language and format; then same
	 * language; finally same track number.
	 */
	public static MkvTrack match(List<MkvTrack> tracks, MkvTrack template) {
		if (template == null) {
			return null;
		}
		List<MkvTrack> candidates = supported(tracks);
		for (MkvTrack t : candidates) {
			if (t.getLanguage().equals(template.getLanguage())
					&& t.getName().equals(template.getName())
					&& t.getFormat().equals(template.getFormat())
					&& t.isForced() == template.isForced()) {
				return t;
			}
		}
		for (MkvTrack t : candidates) {
			if (t.getLanguage().equals(template.getLanguage())
					&& t.getFormat().equals(template.getFormat())
					&& t.isForced() == template.isForced()) {
				return t;
			}
		}
		for (MkvTrack t : candidates) {
			if (t.getLanguage().equals(template.getLanguage())) {
				return t;
			}
		}
		for (MkvTrack t : candidates) {
			if (t.getNumber() == template.getNumber()) {
				return t;
			}
		}
		return null;
	}

	private static MkvTrack byLanguage(List<MkvTrack> candidates,
			String language, MkvTrack exclude) {
		if (language == null || language.isEmpty()) {
			return null;
		}
		MkvTrack forced = null;
		for (MkvTrack t : candidates) {
			if (t != exclude && t.getLanguage().equals(language)) {
				if (!t.isForced()) {
					return t;
				}
				if (forced == null) {
					forced = t;
				}
			}
		}
		return forced;
	}

	private static MkvTrack first(List<MkvTrack> candidates,
			MkvTrack exclude) {
		for (MkvTrack t : candidates) {
			if (t != exclude && !t.isForced()) {
				return t;
			}
		}
		for (MkvTrack t : candidates) {
			if (t != exclude) {
				return t;
			}
		}
		return null;
	}

	private static MkvTrack firstOtherLanguage(List<MkvTrack> candidates,
			MkvTrack selected) {
		if (selected == null) {
			return null;
		}
		for (MkvTrack t : candidates) {
			if (!t.getLanguage().equals(selected.getLanguage())
					&& !t.isForced()) {
				return t;
			}
		}
		for (MkvTrack t : candidates) {
			if (!t.getLanguage().equals(selected.getLanguage())) {
				return t;
			}
		}
		return null;
	}
}
