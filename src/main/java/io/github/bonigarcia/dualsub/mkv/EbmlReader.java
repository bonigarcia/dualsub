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

import java.io.Closeable;
import java.io.EOFException;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;

/**
 * Minimal buffered random-access reader for EBML (the binary format used by
 * Matroska). Only the primitives needed to read subtitle tracks are
 * implemented.
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
public class EbmlReader implements Closeable {

	/** Marker for elements whose size is unknown (live streaming). */
	public static final long UNKNOWN_SIZE = -1;

	private static final int BUFFER_SIZE = 16 * 1024;

	private final RandomAccessFile file;
	private final long length;
	private final byte[] buffer = new byte[BUFFER_SIZE];
	private long bufferStart = 0;
	private int bufferLength = 0;
	private long position = 0;

	public EbmlReader(File file) throws IOException {
		this.file = new RandomAccessFile(file, "r");
		this.length = this.file.length();
	}

	public long length() {
		return length;
	}

	public long position() {
		return position;
	}

	public void seek(long newPosition) {
		position = newPosition;
	}

	public void skip(long bytes) {
		position += bytes;
	}

	public boolean hasMore() {
		return position < length;
	}

	public int readByte() throws IOException {
		if (position < bufferStart
				|| position >= bufferStart + bufferLength) {
			fill();
		}
		return buffer[(int) (position++ - bufferStart)] & 0xFF;
	}

	private void fill() throws IOException {
		if (position >= length) {
			throw new EOFException("End of file reached at " + position);
		}
		file.seek(position);
		bufferStart = position;
		bufferLength = file.read(buffer, 0, BUFFER_SIZE);
		if (bufferLength <= 0) {
			bufferLength = 0;
			throw new EOFException("End of file reached at " + position);
		}
	}

	public byte[] readBytes(long size) throws IOException {
		if (size < 0 || size > Integer.MAX_VALUE || position + size > length) {
			throw new EOFException(
					"Cannot read " + size + " bytes at " + position);
		}
		byte[] out = new byte[(int) size];
		int offset = 0;
		while (offset < out.length) {
			if (position >= bufferStart
					&& position < bufferStart + bufferLength) {
				int available = (int) (bufferStart + bufferLength - position);
				int n = Math.min(available, out.length - offset);
				System.arraycopy(buffer, (int) (position - bufferStart), out,
						offset, n);
				offset += n;
				position += n;
			} else if (out.length - offset >= BUFFER_SIZE) {
				// Big read: bypass the buffer
				file.seek(position);
				file.readFully(out, offset, out.length - offset);
				position += out.length - offset;
				offset = out.length;
			} else {
				fill();
			}
		}
		return out;
	}

	/**
	 * Reads an element ID (the length marker bits are kept, as the IDs are
	 * usually written in the Matroska specification).
	 */
	public long readId() throws IOException {
		int first = readByte();
		int len = vintLength(first);
		if (len > 4) {
			throw new IOException("Invalid EBML ID at " + (position - 1));
		}
		long value = first;
		for (int i = 1; i < len; i++) {
			value = (value << 8) | readByte();
		}
		return value;
	}

	/**
	 * Reads an element data size. Returns {@link #UNKNOWN_SIZE} when all the
	 * value bits are set to one.
	 */
	public long readSize() throws IOException {
		int first = readByte();
		int len = vintLength(first);
		long value = first & (0xFF >> len);
		boolean allOnes = value == (0xFF >> len);
		for (int i = 1; i < len; i++) {
			int b = readByte();
			allOnes &= b == 0xFF;
			value = (value << 8) | b;
		}
		return allOnes ? UNKNOWN_SIZE : value;
	}

	/** Reads a variable-size integer with the marker removed. */
	public long readVint() throws IOException {
		int first = readByte();
		int len = vintLength(first);
		long value = first & (0xFF >> len);
		for (int i = 1; i < len; i++) {
			value = (value << 8) | readByte();
		}
		return value;
	}

	public long readUnsigned(long size) throws IOException {
		if (size > 8) {
			throw new IOException("Integer too long: " + size);
		}
		long value = 0;
		for (int i = 0; i < size; i++) {
			value = (value << 8) | readByte();
		}
		return value;
	}

	public String readString(long size) throws IOException {
		byte[] bytes = readBytes(size);
		int end = bytes.length;
		while (end > 0 && bytes[end - 1] == 0) {
			end--; // strings may be zero-padded
		}
		return new String(bytes, 0, end, StandardCharsets.UTF_8);
	}

	private static int vintLength(int firstByte) throws IOException {
		if (firstByte == 0) {
			throw new IOException("Invalid EBML variable-size integer");
		}
		int len = 1;
		int mask = 0x80;
		while ((firstByte & mask) == 0) {
			mask >>= 1;
			len++;
		}
		return len;
	}

	@Override
	public void close() throws IOException {
		file.close();
	}
}
