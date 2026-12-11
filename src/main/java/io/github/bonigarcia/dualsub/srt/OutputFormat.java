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

import java.util.Locale;

/**
 * Format of the merged file.
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
public enum OutputFormat {

	/** SubRip, with colors and fonts as HTML-like tags. */
	SRT,

	/** WebVTT, with colors as CSS classes (always UTF-8). */
	VTT,

	/**
	 * Advanced SubStation Alpha (always UTF-8). It is the only format that
	 * can show each language in a different place of the screen.
	 */
	ASS;

	/** @return extension of the files of this format (e.g. ".srt") */
	public String extension() {
		return "." + name().toLowerCase(Locale.ROOT);
	}

	/**
	 * @param name
	 *            name of the format (case insensitive) or file name
	 * @return the format, or SRT if it is unknown
	 */
	public static OutputFormat of(String name) {
		if (name != null) {
			String lower = name.toLowerCase(Locale.ROOT);
			for (OutputFormat format : values()) {
				String id = format.name().toLowerCase(Locale.ROOT);
				if (lower.equals(id) || lower.endsWith("." + id)) {
					return format;
				}
			}
		}
		return SRT;
	}

}
