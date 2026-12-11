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

/**
 * Timing used when an entry of the right subtitle is out of sync with the
 * entries of the left subtitle (and therefore both are merged in a single
 * entry).
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
public enum DesyncMode {

	/** Timing of the left subtitle. */
	LEFT,

	/** Timing of the right subtitle. */
	RIGHT,

	/** From the earliest start to the latest end. */
	MAX,

	/** From the latest start to the earliest end. */
	MIN;

	/**
	 * @param index
	 *            position of the mode in the GUI (0 = left, 1 = right, 2 =
	 *            max, 3 = min)
	 */
	public static DesyncMode fromIndex(int index) {
		return values()[index];
	}

}
