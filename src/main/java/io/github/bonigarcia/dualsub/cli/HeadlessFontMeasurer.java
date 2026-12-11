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
package io.github.bonigarcia.dualsub.cli;

import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import io.github.bonigarcia.dualsub.srt.TextMeasurer;

/**
 * Measures the width of the text with the metrics of an AWT font, without
 * using the toolkit of the screen (so it also works in headless systems).
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
public class HeadlessFontMeasurer implements TextMeasurer {

	private final FontMetrics fontMetrics;

	public HeadlessFontMeasurer(String fontFamily, int fontSize) {
		BufferedImage image = new BufferedImage(1, 1,
				BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = image.createGraphics();
		try {
			fontMetrics = graphics
					.getFontMetrics(new Font(fontFamily, Font.PLAIN, fontSize));
		} finally {
			graphics.dispose();
		}
	}

	@Override
	public int width(String text) {
		return fontMetrics.stringWidth(text);
	}

}
