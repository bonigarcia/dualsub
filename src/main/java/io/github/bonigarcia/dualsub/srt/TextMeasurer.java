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
 * Measures the width (in pixels) of a text as shown by a player. It allows to
 * compute the padding of the merged subtitles independently of AWT (e.g., with
 * a fixed width per character in tests).
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
@FunctionalInterface
public interface TextMeasurer {

	/**
	 * @param text
	 *            text to be measured
	 * @return width of the text in pixels
	 */
	int width(String text);

}
