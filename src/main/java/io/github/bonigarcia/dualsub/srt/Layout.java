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
 * Layout of the merged subtitles, computed from the merge options: widths,
 * padding, separator, and colors.
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
public class Layout {

	private static final String SPACE = " ";
	private static final String HARD_SPACE = "\\h";
	private static final String FONT_END = "%s</font>";

	private final TextMeasurer measurer;
	private final float maxWidth;
	private final float spaceWidth;
	private final float halfWidth;
	private final String blankLine;
	private final String padding;
	private final String separator;
	private final boolean usingSeparator;
	private final boolean horizontal;
	private final String leftColor;
	private final String rightColor;
	private final String fontFace;
	private final Integer leftFontSize;
	private final Integer rightFontSize;

	public Layout(MergeOptions options) {
		measurer = options.getMeasurer();
		maxWidth = options.getWidth() - options.getGuard();
		usingSeparator = options.isSeparator();
		separator = usingSeparator ? options.getSeparatorChar() : "";
		padding = options.isPaddingSpace() ? SPACE : HARD_SPACE;
		horizontal = options.isHorizontal();
		leftColor = options.getLeftColor();
		rightColor = options.getRightColor();
		fontFace = options.getFontFace();
		leftFontSize = horizontal ? options.getLeftFontSize() : null;
		rightFontSize = horizontal ? options.getRightFontSize() : null;
		float separatorWidth = usingSeparator && !horizontal
				? getWidth(separator)
				: 0;

		// Even if hard space is used, the width of the padding is the same
		// as the normal space
		spaceWidth = getWidth(SPACE);

		// Gap of two characters (space + separator)
		halfWidth = (maxWidth / 2) - 2 * (spaceWidth + separatorWidth);

		// Blank line
		int numSpaces = Math.round(halfWidth / spaceWidth);
		blankLine = separator + padding.repeat(numSpaces) + separator;
	}

	public int getWidth(String text) {
		return measurer.width(text);
	}

	public float getMaxWidth() {
		return maxWidth;
	}

	public float getSpaceWidth() {
		return spaceWidth;
	}

	public float getHalfWidth() {
		return halfWidth;
	}

	public String getBlankLine() {
		return blankLine;
	}

	public String getSeparator() {
		return separator;
	}

	public String getPadding() {
		return padding;
	}

	public String getSpace() {
		return SPACE;
	}

	public boolean isUsingSeparator() {
		return usingSeparator;
	}

	public boolean isHorizontal() {
		return horizontal;
	}

	/** Format (for String.format) of a line of the left subtitle. */
	public String getLeftFormat() {
		return fontFormat(leftColor, fontFace, leftFontSize);
	}

	/** Format (for String.format) of a line of the right subtitle. */
	public String getRightFormat() {
		return fontFormat(rightColor, fontFace, rightFontSize);
	}

	private static String fontFormat(String color, String face, Integer size) {
		StringBuilder attributes = new StringBuilder();
		if (face != null && !face.trim().isEmpty()) {
			attributes.append(" face=\"").append(face.replace("%", "%%"))
					.append('"');
		}
		if (size != null) {
			attributes.append(" size=\"").append(size).append('"');
		}
		if (color != null) {
			attributes.append(" color=\"").append(color.replace("%", "%%"))
					.append('"');
		}
		if (attributes.length() == 0) {
			return "%s";
		}
		return "<font" + attributes + ">" + FONT_END;
	}

}
