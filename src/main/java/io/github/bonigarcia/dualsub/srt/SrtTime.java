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
 * Conversion between SRT times (HH:mm:ss,SSS) and milliseconds.
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
public final class SrtTime {

	private SrtTime() {
	}

	/**
	 * @param time
	 *            time in the format HH:mm:ss,SSS (also HH:mm:ss.SSS)
	 * @return time in milliseconds
	 * @throws IllegalArgumentException
	 *             if the time is not well formed
	 */
	public static long parse(String time) {
		String[] parts = time.trim().split("[:,.]");
		if (parts.length != 4) {
			throw new IllegalArgumentException("Wrong SRT time: " + time);
		}
		try {
			return Long.parseLong(parts[0]) * 3_600_000
					+ Long.parseLong(parts[1]) * 60_000
					+ Long.parseLong(parts[2]) * 1_000
					+ Long.parseLong(parts[3]);
		} catch (NumberFormatException e) {
			throw new IllegalArgumentException("Wrong SRT time: " + time, e);
		}
	}

	/**
	 * @param ms
	 *            time in milliseconds
	 * @return time in the format HH:mm:ss,SSS
	 */
	public static String format(long ms) {
		return String.format(Locale.ROOT, "%02d:%02d:%02d,%03d", ms / 3_600_000,
				(ms / 60_000) % 60, (ms / 1_000) % 60, ms % 1_000);
	}

	/**
	 * @param timing
	 *            SRT timing line (e.g. "00:00:01,000 --> 00:00:02,000")
	 * @return initial time in milliseconds
	 */
	public static long start(String timing) {
		return parse(timing.substring(0, separatorIndex(timing)));
	}

	/**
	 * @param timing
	 *            SRT timing line (e.g. "00:00:01,000 --> 00:00:02,000")
	 * @return final time in milliseconds
	 */
	public static long end(String timing) {
		return parse(timing.substring(
				separatorIndex(timing) + SrtUtils.SEP_SRT.length()));
	}

	/**
	 * @return SRT timing line from initial and final times in milliseconds
	 */
	public static String timing(long start, long end) {
		return format(start) + SrtUtils.SEP_SRT + format(end);
	}

	private static int separatorIndex(String timing) {
		int i = timing.indexOf(SrtUtils.SEP_SRT);
		if (i == -1) {
			throw new IllegalArgumentException("Wrong SRT timing: " + timing);
		}
		return i;
	}

}
