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

/**
 * Single subtitle event extracted from a Matroska track (times in ms).
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
public class MkvSubtitle {

	private final long start;
	private final long end;
	private final String text;

	public MkvSubtitle(long start, long end, String text) {
		this.start = start;
		this.end = end;
		this.text = text;
	}

	public long getStart() {
		return start;
	}

	public long getEnd() {
		return end;
	}

	public String getText() {
		return text;
	}

	@Override
	public String toString() {
		return start + "-" + end + ": " + text;
	}
}
