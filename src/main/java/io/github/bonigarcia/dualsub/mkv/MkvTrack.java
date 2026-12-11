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
 * Subtitle track found inside a Matroska (MKV) file.
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
public class MkvTrack {

	/** Compression algorithms (ContentCompAlgo). */
	public static final int COMPRESSION_NONE = -1;
	public static final int COMPRESSION_ZLIB = 0;
	public static final int COMPRESSION_HEADER_STRIPPING = 3;

	private long number;
	private String codecId = "";
	private String language = "eng"; // Matroska default value
	private String name = "";
	private boolean defaultTrack = true; // Matroska default value
	private boolean forced = false;
	private byte[] codecPrivate;
	private int compression = COMPRESSION_NONE;
	private byte[] compressionSettings;
	private boolean encrypted = false;
	private long defaultDurationNs = 0;

	public long getNumber() {
		return number;
	}

	public void setNumber(long number) {
		this.number = number;
	}

	public String getCodecId() {
		return codecId;
	}

	public void setCodecId(String codecId) {
		this.codecId = codecId;
	}

	public String getLanguage() {
		return language;
	}

	public void setLanguage(String language) {
		this.language = language;
	}

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public boolean isDefaultTrack() {
		return defaultTrack;
	}

	public void setDefaultTrack(boolean defaultTrack) {
		this.defaultTrack = defaultTrack;
	}

	public boolean isForced() {
		return forced;
	}

	public void setForced(boolean forced) {
		this.forced = forced;
	}

	public byte[] getCodecPrivate() {
		return codecPrivate;
	}

	public void setCodecPrivate(byte[] codecPrivate) {
		this.codecPrivate = codecPrivate;
	}

	public int getCompression() {
		return compression;
	}

	public void setCompression(int compression) {
		this.compression = compression;
	}

	public byte[] getCompressionSettings() {
		return compressionSettings;
	}

	public void setCompressionSettings(byte[] compressionSettings) {
		this.compressionSettings = compressionSettings;
	}

	public boolean isEncrypted() {
		return encrypted;
	}

	public void setEncrypted(boolean encrypted) {
		this.encrypted = encrypted;
	}

	public long getDefaultDurationNs() {
		return defaultDurationNs;
	}

	public void setDefaultDurationNs(long defaultDurationNs) {
		this.defaultDurationNs = defaultDurationNs;
	}

	public boolean isSrt() {
		return codecId.equals("S_TEXT/UTF8") || codecId.equals("S_TEXT/ASCII");
	}

	public boolean isAss() {
		return codecId.equals("S_TEXT/ASS") || codecId.equals("S_TEXT/SSA")
				|| codecId.equals("S_ASS") || codecId.equals("S_SSA");
	}

	public boolean isWebVtt() {
		return codecId.equals("S_TEXT/WEBVTT") || codecId.equals("D_WEBVTT/SUBTITLES");
	}

	/**
	 * Text-based tracks can be converted to SRT. Image-based tracks (PGS,
	 * VobSub, DVB) would require OCR, and they are not supported.
	 */
	public boolean isSupported() {
		return !encrypted && (isSrt() || isAss() || isWebVtt());
	}

	/** Short, human readable format name. */
	public String getFormat() {
		if (isSrt()) {
			return "SRT";
		}
		if (isAss()) {
			return codecId.contains("SSA") ? "SSA" : "ASS";
		}
		if (isWebVtt()) {
			return "WebVTT";
		}
		if (codecId.equals("S_HDMV/PGS")) {
			return "PGS";
		}
		if (codecId.equals("S_VOBSUB")) {
			return "VobSub";
		}
		if (codecId.equals("S_DVBSUB")) {
			return "DVB";
		}
		return codecId;
	}

	/** Label shown to the user, e.g. "#3 spa - Forced [SRT]". */
	public String getLabel() {
		StringBuilder sb = new StringBuilder();
		sb.append('#').append(number).append(' ').append(language);
		if (!name.isEmpty()) {
			sb.append(" - ").append(name);
		}
		sb.append(" [").append(getFormat()).append(']');
		return sb.toString();
	}

	@Override
	public String toString() {
		return getLabel();
	}
}
