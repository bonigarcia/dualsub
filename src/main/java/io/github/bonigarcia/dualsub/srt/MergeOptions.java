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

import java.util.Properties;

/**
 * Options to merge (or translate) subtitles. The default values are the same
 * as the default values of the GUI.
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
public class MergeOptions {

	// Layout
	private TextMeasurer measurer;
	private int width = 720;
	private int guard = 40;
	private boolean paddingSpace = true;
	private boolean separator = false;
	private String separatorChar = ".";
	private boolean horizontal = true;
	private String leftColor;
	private String rightColor;
	private String fontFace;
	private Integer leftFontSize;
	private Integer rightFontSize;
	private boolean screen = false;
	private boolean joinLines = true;
	private boolean keepPosition = false;
	private String playerFont = "Arial";
	private int playerFontSize = 25;

	// Timing
	private DesyncMode desync = DesyncMode.LEFT;
	private boolean extend = false;
	private int extensionMillis = 1000;
	private boolean progressive = false;
	private int gap = 20;
	private int snap = Synchronizer.SNAP;
	private int minDuration = Synchronizer.MIN_DURATION;

	// Output
	private String charset = DualSrt.UTF8_BOM;
	private boolean translate = false;
	private boolean merge = true;
	private OutputFormat format = OutputFormat.SRT;
	private boolean signature = true;
	private int signatureGap = 2000;
	private int signatureTime = 12000;

	/**
	 * @param measurer
	 *            measures the width of the text in the player (used to add
	 *            the padding in the vertical layout)
	 */
	public MergeOptions(TextMeasurer measurer) {
		this.measurer = measurer;
	}

	/**
	 * Reads the gaps (between entries and before the signature) and the
	 * duration of the signature from the DualSub properties.
	 */
	public MergeOptions properties(Properties properties) {
		gap = Integer.parseInt(properties.getProperty("gap"));
		signatureGap = Integer.parseInt(properties.getProperty("signatureGap"));
		signatureTime = Integer
				.parseInt(properties.getProperty("signatureTime"));
		guard = Integer.parseInt(properties.getProperty("guard"));
		return this;
	}

	/** Width of the screen of the player, in pixels. */
	public MergeOptions width(int width) {
		this.width = width;
		return this;
	}

	/** Margin (in pixels) subtracted from the width of the screen. */
	public MergeOptions guard(int guard) {
		this.guard = guard;
		return this;
	}

	/** Padding with spaces (true) or hard spaces (false). */
	public MergeOptions paddingSpace(boolean paddingSpace) {
		this.paddingSpace = paddingSpace;
		return this;
	}

	/** Separator between both subtitles (null for no separator). */
	public MergeOptions separator(String separatorChar) {
		this.separator = separatorChar != null;
		this.separatorChar = separatorChar != null ? separatorChar : ".";
		return this;
	}

	/** Each subtitle in its own line (true) or side by side (false). */
	public MergeOptions horizontal(boolean horizontal) {
		this.horizontal = horizontal;
		return this;
	}

	/** Colors (e.g. "#ffff00") of the subtitles (null for no color). */
	/**
	 * Top subtitle at the top of the screen and bottom subtitle at the bottom
	 * (only in ASS format, so it also sets the format to ASS and the layout to
	 * one above the other).
	 */
	public MergeOptions screen(boolean screen) {
		this.screen = screen;
		if (screen) {
			this.horizontal = true;
			this.format = OutputFormat.ASS;
		}
		return this;
	}

	/**
	 * In the layout one above the other, each subtitle in a single line
	 * (default) or keeping its original lines.
	 */
	public MergeOptions joinLines(boolean joinLines) {
		this.joinLines = joinLines;
		return this;
	}

	/**
	 * In the layout one above the other, adds a blank line in place of the
	 * missing subtitle, so that each language stays in its place.
	 */
	public MergeOptions keepPosition(boolean keepPosition) {
		this.keepPosition = keepPosition;
		return this;
	}

	/**
	 * Font of the player, written in the styles of the ASS output.
	 */
	public MergeOptions playerFont(String face, int size) {
		if (face != null && !face.trim().isEmpty()) {
			this.playerFont = face.trim();
		}
		this.playerFontSize = size;
		return this;
	}

	/**
	 * Boundaries of both subtitles closer than this (ms) are joined.
	 */
	public MergeOptions snap(int snap) {
		this.snap = Math.max(0, snap);
		return this;
	}

	/**
	 * Fragments shorter than this (ms) are avoided when possible.
	 */
	public MergeOptions minDuration(int minDuration) {
		this.minDuration = Math.max(0, minDuration);
		return this;
	}

	public MergeOptions gap(int gap) {
		this.gap = Math.max(0, gap);
		return this;
	}

	public MergeOptions format(OutputFormat format) {
		this.format = format == null ? OutputFormat.SRT : format;
		return this;
	}

	/**
	 * Adds (default) or not a final entry with the credit to DualSub.
	 */
	public MergeOptions signature(boolean signature) {
		this.signature = signature;
		return this;
	}

	/**
	 * Disables the extension of the subtitles.
	 */
	public MergeOptions noExtension() {
		this.extend = false;
		return this;
	}

	public MergeOptions colors(String leftColor, String rightColor) {
		this.leftColor = leftColor;
		this.rightColor = rightColor;
		return this;
	}

	/**
	 * Font included in the merged subtitles with the tag &lt;font&gt;
	 * (supported by players such as VLC). The size is applied only when
	 * each subtitle is in its own line (horizontal), since in the side by
	 * side layout both subtitles must have the same size to be aligned.
	 *
	 * @param face
	 *            font name (null to keep the font of the player)
	 * @param leftSize
	 *            size of the left (top) subtitle (null for default size)
	 * @param rightSize
	 *            size of the right (bottom) subtitle (null for default size)
	 */
	public MergeOptions font(String face, Integer leftSize, Integer rightSize) {
		this.fontFace = face;
		this.leftFontSize = leftSize;
		this.rightFontSize = rightSize;
		return this;
	}

	public MergeOptions desync(DesyncMode desync) {
		this.desync = desync;
		return this;
	}

	/**
	 * Extends the duration of each entry (if the next entry allows it).
	 *
	 * @param extensionMillis
	 *            extension in milliseconds (per line, if progressive)
	 * @param progressive
	 *            whether or not the extension is multiplied by the number of
	 *            lines of the entry
	 */
	public MergeOptions extension(int extensionMillis, boolean progressive) {
		this.extend = true;
		this.extensionMillis = extensionMillis;
		this.progressive = progressive;
		return this;
	}

	public MergeOptions charset(String charset) {
		this.charset = charset;
		return this;
	}

	/**
	 * @param translate
	 *            whether or not one of the subtitles is a translation
	 * @param merge
	 *            whether or not the translation is merged with the original
	 */
	public MergeOptions translation(boolean translate, boolean merge) {
		this.translate = translate;
		this.merge = merge;
		return this;
	}

	public boolean isScreen() {
		return screen;
	}

	public boolean isJoinLines() {
		return joinLines;
	}

	public boolean isKeepPosition() {
		return keepPosition;
	}

	public String getPlayerFont() {
		return playerFont;
	}

	public int getPlayerFontSize() {
		return playerFontSize;
	}

	public int getSnap() {
		return snap;
	}

	public int getMinDuration() {
		return minDuration;
	}

	public OutputFormat getFormat() {
		return format;
	}

	public boolean isSignature() {
		return signature;
	}

	public TextMeasurer getMeasurer() {
		return measurer;
	}

	public int getWidth() {
		return width;
	}

	public int getGuard() {
		return guard;
	}

	public boolean isPaddingSpace() {
		return paddingSpace;
	}

	public boolean isSeparator() {
		return separator;
	}

	public String getSeparatorChar() {
		return separatorChar;
	}

	public boolean isHorizontal() {
		return horizontal;
	}

	public String getLeftColor() {
		return leftColor;
	}

	public String getRightColor() {
		return rightColor;
	}

	public String getFontFace() {
		return fontFace;
	}

	public Integer getLeftFontSize() {
		return leftFontSize;
	}

	public Integer getRightFontSize() {
		return rightFontSize;
	}

	public DesyncMode getDesync() {
		return desync;
	}

	public boolean isExtend() {
		return extend;
	}

	public int getExtensionMillis() {
		return extensionMillis;
	}

	public boolean isProgressive() {
		return progressive;
	}

	public int getGap() {
		return gap;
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

	public int getSignatureGap() {
		return signatureGap;
	}

	public int getSignatureTime() {
		return signatureTime;
	}

}
