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

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Pure Java reader of the subtitle tracks embedded in Matroska (MKV, MKA,
 * WebM) files. It lists the subtitle tracks and extracts the text-based ones
 * (SRT, ASS/SSA, WebVTT). Video and audio blocks are skipped without being
 * read.
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
public class MkvParser implements Closeable {

	private static final Logger log = LoggerFactory.getLogger(MkvParser.class);

	// EBML and Matroska element IDs
	static final long EBML = 0x1A45DFA3L;
	static final long SEGMENT = 0x18538067L;
	static final long SEEK_HEAD = 0x114D9B74L;
	static final long SEEK = 0x4DBB;
	static final long SEEK_ID = 0x53AB;
	static final long SEEK_POSITION = 0x53AC;
	static final long INFO = 0x1549A966L;
	static final long TIMESTAMP_SCALE = 0x2AD7B1;
	static final long TRACKS = 0x1654AE6BL;
	static final long TRACK_ENTRY = 0xAE;
	static final long TRACK_NUMBER = 0xD7;
	static final long TRACK_TYPE = 0x83;
	static final long FLAG_DEFAULT = 0x88;
	static final long FLAG_FORCED = 0x55AA;
	static final long DEFAULT_DURATION = 0x23E383;
	static final long NAME = 0x536E;
	static final long LANGUAGE = 0x22B59C;
	static final long LANGUAGE_BCP47 = 0x22B59D;
	static final long CODEC_ID = 0x86;
	static final long CODEC_PRIVATE = 0x63A2;
	static final long CONTENT_ENCODINGS = 0x6D80;
	static final long CONTENT_ENCODING = 0x6240;
	static final long CONTENT_ENCODING_TYPE = 0x5033;
	static final long CONTENT_COMPRESSION = 0x5034;
	static final long CONTENT_COMP_ALGO = 0x4254;
	static final long CONTENT_COMP_SETTINGS = 0x4255;
	static final long CLUSTER = 0x1F43B675L;
	static final long TIMESTAMP = 0xE7;
	static final long SIMPLE_BLOCK = 0xA3;
	static final long BLOCK_GROUP = 0xA0;
	static final long BLOCK = 0xA1;
	static final long BLOCK_DURATION = 0x9B;
	static final long CUES = 0x1C53BB6BL;
	static final long CHAPTERS = 0x1043A770L;
	static final long TAGS = 0x1254C367L;
	static final long ATTACHMENTS = 0x1941A469L;

	static final int TRACK_TYPE_SUBTITLE = 0x11;

	/** Duration used when a subtitle block does not declare one (ms). */
	static final long FALLBACK_DURATION_MS = 4000;

	private static final Set<Long> TOP_LEVEL_IDS = new HashSet<Long>(
			java.util.Arrays.asList(SEEK_HEAD, INFO, TRACKS, CLUSTER, CUES,
					CHAPTERS, TAGS, ATTACHMENTS));

	private static final Pattern ASS_OVERRIDE = Pattern.compile("\\{[^}]*\\}");
	private static final Pattern ASS_DRAWING = Pattern
			.compile("\\{[^}]*\\\\p[1-9][^}]*\\}");

	private final EbmlReader reader;
	private long segmentEnd;
	private long timestampScale = 1000000; // ns, Matroska default
	private List<MkvTrack> tracks;
	private long firstClusterPosition = -1;
	private long tracksPosition = -1;
	private long infoPosition = -1;
	private boolean infoRead = false;

	public MkvParser(File file) throws IOException {
		this.reader = new EbmlReader(file);
		try {
			readHeader();
		} catch (IOException e) {
			reader.close();
			throw e;
		} catch (RuntimeException e) {
			reader.close();
			throw new IOException("Invalid Matroska file " + file, e);
		}
	}

	/** Returns every subtitle track (supported or not) in the file. */
	public static List<MkvTrack> listSubtitleTracks(File file)
			throws IOException {
		try (MkvParser parser = new MkvParser(file)) {
			return parser.getSubtitleTracks();
		}
	}

	/**
	 * Extracts several subtitle tracks in a single pass over the file.
	 *
	 * @return map from track number to its subtitles, sorted by time
	 */
	public static Map<Long, List<MkvSubtitle>> extract(File file,
			Collection<Long> trackNumbers) throws IOException {
		try (MkvParser parser = new MkvParser(file)) {
			return parser.extract(trackNumbers);
		}
	}

	public static boolean isMkv(File file) {
		String name = file.getName().toLowerCase();
		return name.endsWith(".mkv") || name.endsWith(".mks")
				|| name.endsWith(".webm");
	}

	public List<MkvTrack> getSubtitleTracks() {
		return Collections.unmodifiableList(tracks);
	}

	public MkvTrack getTrack(long number) {
		for (MkvTrack track : tracks) {
			if (track.getNumber() == number) {
				return track;
			}
		}
		return null;
	}

	// ------------------------------------------------------------------
	// Header (EBML header, SeekHead, Info, Tracks)
	// ------------------------------------------------------------------

	private void readHeader() throws IOException {
		if (reader.length() < 4 || reader.readId() != EBML) {
			throw new IOException("Not a Matroska file (EBML header not found)");
		}
		long size = reader.readSize();
		reader.skip(size);

		// Look for the Segment (other top-level elements are ignored)
		long segmentStart = -1;
		while (reader.hasMore()) {
			long id = reader.readId();
			size = reader.readSize();
			if (id == SEGMENT) {
				segmentStart = reader.position();
				segmentEnd = size == EbmlReader.UNKNOWN_SIZE ? reader.length()
						: Math.min(reader.length(), segmentStart + size);
				break;
			}
			if (size == EbmlReader.UNKNOWN_SIZE) {
				break;
			}
			reader.skip(size);
		}
		if (segmentStart < 0) {
			throw new IOException("Matroska segment not found");
		}

		while (reader.position() < segmentEnd) {
			long elementStart = reader.position();
			long id = reader.readId();
			size = reader.readSize();
			long dataStart = reader.position();
			if (id == CLUSTER) {
				firstClusterPosition = elementStart;
				break;
			}
			if (size == EbmlReader.UNKNOWN_SIZE) {
				throw new IOException("Unexpected element of unknown size");
			}
			long end = dataStart + size;
			if (id == SEEK_HEAD) {
				readSeekHead(end, segmentStart);
			} else if (id == INFO) {
				readInfo(end);
			} else if (id == TRACKS) {
				readTracks(end);
			}
			reader.seek(end);
		}

		// Tracks or Info placed after the clusters (rare): use SeekHead
		if (!infoRead && infoPosition > 0) {
			readElementAt(infoPosition, INFO);
		}
		if (tracks == null && tracksPosition > 0) {
			readElementAt(tracksPosition, TRACKS);
		}
		if (tracks == null) {
			tracks = new ArrayList<MkvTrack>();
		}
	}

	private void readElementAt(long position, long expectedId)
			throws IOException {
		reader.seek(position);
		long id = reader.readId();
		long size = reader.readSize();
		if (id != expectedId || size == EbmlReader.UNKNOWN_SIZE) {
			return;
		}
		long end = reader.position() + size;
		if (id == INFO) {
			readInfo(end);
		} else if (id == TRACKS) {
			readTracks(end);
		}
	}

	private void readSeekHead(long end, long segmentStart) throws IOException {
		while (reader.position() < end) {
			long id = reader.readId();
			long size = reader.readSize();
			long childEnd = reader.position() + size;
			if (id == SEEK) {
				long seekId = -1;
				long seekPosition = -1;
				while (reader.position() < childEnd) {
					long sid = reader.readId();
					long ssize = reader.readSize();
					if (sid == SEEK_ID) {
						seekId = reader.readUnsigned(ssize);
					} else if (sid == SEEK_POSITION) {
						seekPosition = reader.readUnsigned(ssize);
					} else {
						reader.skip(ssize);
					}
				}
				if (seekPosition >= 0 && seekId == TRACKS) {
					tracksPosition = segmentStart + seekPosition;
				} else if (seekPosition >= 0 && seekId == INFO) {
					infoPosition = segmentStart + seekPosition;
				}
			}
			reader.seek(childEnd);
		}
	}

	private void readInfo(long end) throws IOException {
		infoRead = true;
		while (reader.position() < end) {
			long id = reader.readId();
			long size = reader.readSize();
			if (id == TIMESTAMP_SCALE) {
				long scale = reader.readUnsigned(size);
				if (scale > 0) {
					timestampScale = scale;
				}
			} else {
				reader.skip(size);
			}
		}
	}

	private void readTracks(long end) throws IOException {
		tracks = new ArrayList<MkvTrack>();
		while (reader.position() < end) {
			long id = reader.readId();
			long size = reader.readSize();
			long childEnd = reader.position() + size;
			if (id == TRACK_ENTRY) {
				MkvTrack track = new MkvTrack();
				long type = readTrackEntry(track, childEnd);
				if (type == TRACK_TYPE_SUBTITLE) {
					tracks.add(track);
				}
			}
			reader.seek(childEnd);
		}
	}

	private long readTrackEntry(MkvTrack track, long end) throws IOException {
		long type = -1;
		String bcp47 = null;
		while (reader.position() < end) {
			long id = reader.readId();
			long size = reader.readSize();
			long childEnd = reader.position() + size;
			if (id == TRACK_NUMBER) {
				track.setNumber(reader.readUnsigned(size));
			} else if (id == TRACK_TYPE) {
				type = reader.readUnsigned(size);
			} else if (id == CODEC_ID) {
				track.setCodecId(reader.readString(size));
			} else if (id == CODEC_PRIVATE) {
				track.setCodecPrivate(reader.readBytes(size));
			} else if (id == LANGUAGE) {
				track.setLanguage(reader.readString(size));
			} else if (id == LANGUAGE_BCP47) {
				bcp47 = reader.readString(size);
			} else if (id == NAME) {
				track.setName(reader.readString(size));
			} else if (id == FLAG_DEFAULT) {
				track.setDefaultTrack(reader.readUnsigned(size) == 1);
			} else if (id == FLAG_FORCED) {
				track.setForced(reader.readUnsigned(size) == 1);
			} else if (id == DEFAULT_DURATION) {
				track.setDefaultDurationNs(reader.readUnsigned(size));
			} else if (id == CONTENT_ENCODINGS) {
				readContentEncodings(track, childEnd);
			}
			reader.seek(childEnd);
		}
		if (bcp47 != null && !bcp47.isEmpty()) {
			// LanguageBCP47 takes precedence over Language when present
			track.setLanguage(bcp47);
		}
		return type;
	}

	private void readContentEncodings(MkvTrack track, long end)
			throws IOException {
		while (reader.position() < end) {
			long id = reader.readId();
			long size = reader.readSize();
			long childEnd = reader.position() + size;
			if (id == CONTENT_ENCODING) {
				long encodingType = 0;
				int algo = MkvTrack.COMPRESSION_NONE;
				byte[] settings = null;
				while (reader.position() < childEnd) {
					long cid = reader.readId();
					long csize = reader.readSize();
					long cend = reader.position() + csize;
					if (cid == CONTENT_ENCODING_TYPE) {
						encodingType = reader.readUnsigned(csize);
					} else if (cid == CONTENT_COMPRESSION) {
						algo = MkvTrack.COMPRESSION_ZLIB; // default value
						while (reader.position() < cend) {
							long did = reader.readId();
							long dsize = reader.readSize();
							if (did == CONTENT_COMP_ALGO) {
								algo = (int) reader.readUnsigned(dsize);
							} else if (did == CONTENT_COMP_SETTINGS) {
								settings = reader.readBytes(dsize);
							} else {
								reader.skip(dsize);
							}
						}
					}
					reader.seek(cend);
				}
				if (encodingType == 1) {
					track.setEncrypted(true);
				} else {
					track.setCompression(algo);
					track.setCompressionSettings(settings);
				}
			}
			reader.seek(childEnd);
		}
	}

	// ------------------------------------------------------------------
	// Clusters (subtitle blocks)
	// ------------------------------------------------------------------

	public Map<Long, List<MkvSubtitle>> extract(Collection<Long> trackNumbers)
			throws IOException {
		Map<Long, List<MkvSubtitle>> out = new LinkedHashMap<Long, List<MkvSubtitle>>();
		Map<Long, MkvTrack> wanted = new LinkedHashMap<Long, MkvTrack>();
		Map<Long, List<long[]>> times = new LinkedHashMap<Long, List<long[]>>();
		Map<Long, List<String>> texts = new LinkedHashMap<Long, List<String>>();
		for (Long number : trackNumbers) {
			MkvTrack track = getTrack(number);
			if (track == null || !track.isSupported()) {
				throw new IOException("Subtitle track #" + number
						+ " not found or not supported");
			}
			wanted.put(number, track);
			times.put(number, new ArrayList<long[]>());
			texts.put(number, new ArrayList<String>());
		}

		if (firstClusterPosition >= 0) {
			reader.seek(firstClusterPosition);
			while (reader.position() < segmentEnd) {
				long id = reader.readId();
				long size = reader.readSize();
				long dataStart = reader.position();
				if (id == CLUSTER) {
					long end = size == EbmlReader.UNKNOWN_SIZE ? segmentEnd
							: Math.min(segmentEnd, dataStart + size);
					readCluster(end, size == EbmlReader.UNKNOWN_SIZE, wanted,
							times, texts);
				} else if (size == EbmlReader.UNKNOWN_SIZE) {
					break;
				} else {
					reader.seek(dataStart + size);
				}
			}
		}

		for (Long number : wanted.keySet()) {
			out.put(number, buildSubtitles(times.get(number),
					texts.get(number)));
		}
		return out;
	}

	private void readCluster(long end, boolean unknownSize,
			Map<Long, MkvTrack> wanted, Map<Long, List<long[]>> times,
			Map<Long, List<String>> texts) throws IOException {
		long clusterTimestamp = 0;
		while (reader.position() < end) {
			long childStart = reader.position();
			long id = reader.readId();
			long size = reader.readSize();
			if (unknownSize && TOP_LEVEL_IDS.contains(id)) {
				// Next top-level element: the cluster is over
				reader.seek(childStart);
				return;
			}
			if (size == EbmlReader.UNKNOWN_SIZE) {
				throw new IOException("Unexpected element of unknown size");
			}
			long dataStart = reader.position();
			long childEnd = dataStart + size;
			if (id == TIMESTAMP) {
				clusterTimestamp = reader.readUnsigned(size);
			} else if (id == SIMPLE_BLOCK) {
				readBlock(size, clusterTimestamp, -1, wanted, times, texts);
			} else if (id == BLOCK_GROUP) {
				long blockPosition = -1;
				long blockSize = 0;
				long duration = -1;
				while (reader.position() < childEnd) {
					long gid = reader.readId();
					long gsize = reader.readSize();
					if (gid == BLOCK) {
						blockPosition = reader.position();
						blockSize = gsize;
						reader.skip(gsize);
					} else if (gid == BLOCK_DURATION) {
						duration = reader.readUnsigned(gsize);
					} else {
						reader.skip(gsize);
					}
				}
				if (blockPosition >= 0) {
					reader.seek(blockPosition);
					readBlock(blockSize, clusterTimestamp, duration, wanted,
							times, texts);
				}
			}
			reader.seek(childEnd);
		}
		reader.seek(end);
	}

	private void readBlock(long size, long clusterTimestamp, long duration,
			Map<Long, MkvTrack> wanted, Map<Long, List<long[]>> times,
			Map<Long, List<String>> texts) throws IOException {
		long blockStart = reader.position();
		long trackNumber = reader.readVint();
		MkvTrack track = wanted.get(trackNumber);
		if (track == null) {
			return; // video, audio or not selected track
		}
		short relative = (short) reader.readUnsigned(2);
		int flags = reader.readByte();
		if (((flags >> 1) & 0x03) != 0) {
			log.warn("Laced subtitle block in track {} ignored", trackNumber);
			return;
		}
		long dataSize = size - (reader.position() - blockStart);
		byte[] data = decode(track, reader.readBytes(dataSize));

		long startNs = (clusterTimestamp + relative) * timestampScale;
		long durationNs;
		if (duration >= 0) {
			durationNs = duration * timestampScale;
		} else if (track.getDefaultDurationNs() > 0) {
			durationNs = track.getDefaultDurationNs();
		} else {
			durationNs = -1;
		}
		long startMs = startNs / 1000000;
		long endMs = durationNs < 0 ? -1 : (startNs + durationNs) / 1000000;

		String text = toText(track, data);
		if (text != null && !text.trim().isEmpty()) {
			times.get(trackNumber).add(new long[] { startMs, endMs });
			texts.get(trackNumber).add(text);
		}
	}

	private static byte[] decode(MkvTrack track, byte[] data)
			throws IOException {
		switch (track.getCompression()) {
		case MkvTrack.COMPRESSION_NONE:
			return data;
		case MkvTrack.COMPRESSION_HEADER_STRIPPING:
			byte[] header = track.getCompressionSettings();
			if (header == null || header.length == 0) {
				return data;
			}
			byte[] out = new byte[header.length + data.length];
			System.arraycopy(header, 0, out, 0, header.length);
			System.arraycopy(data, 0, out, header.length, data.length);
			return out;
		case MkvTrack.COMPRESSION_ZLIB:
			return inflate(data);
		default:
			throw new IOException("Unsupported compression algorithm "
					+ track.getCompression() + " in track #"
					+ track.getNumber());
		}
	}

	private static byte[] inflate(byte[] data) throws IOException {
		Inflater inflater = new Inflater();
		try {
			inflater.setInput(data);
			ByteArrayOutputStream out = new ByteArrayOutputStream(
					data.length * 4);
			byte[] buffer = new byte[4096];
			while (!inflater.finished()) {
				int n = inflater.inflate(buffer);
				if (n == 0 && (inflater.needsInput()
						|| inflater.needsDictionary())) {
					break;
				}
				out.write(buffer, 0, n);
			}
			return out.toByteArray();
		} catch (DataFormatException e) {
			throw new IOException("Invalid zlib data in subtitle block", e);
		} finally {
			inflater.end();
		}
	}

	/**
	 * Converts the payload of a block into plain subtitle text, using "\n" as
	 * line separator. Returns null when the event must be discarded.
	 */
	public static String toText(MkvTrack track, byte[] data) {
		String text = new String(data, StandardCharsets.UTF_8);
		if (track.isAss()) {
			return assToText(text);
		}
		return text.replace("\r\n", "\n").replace('\r', '\n').trim();
	}

	/**
	 * In Matroska, each ASS/SSA block contains the fields "ReadOrder, Layer,
	 * Style, Name, MarginL, MarginR, MarginV, Effect, Text".
	 */
	static String assToText(String block) {
		String[] fields = block.split(",", 9);
		String text = fields.length == 9 ? fields[8] : block;
		if (ASS_DRAWING.matcher(text).find()) {
			return null; // vector drawing, not text
		}
		text = ASS_OVERRIDE.matcher(text).replaceAll("");
		text = text.replace("\\N", "\n").replace("\\n", "\n")
				.replace("\\h", " ");
		text = text.replace("\r", "");
		StringBuilder sb = new StringBuilder();
		for (String line : text.split("\n")) {
			line = line.trim();
			if (!line.isEmpty()) {
				if (sb.length() > 0) {
					sb.append('\n');
				}
				sb.append(line);
			}
		}
		return sb.toString();
	}

	private static List<MkvSubtitle> buildSubtitles(List<long[]> times,
			List<String> texts) {
		List<Integer> order = new ArrayList<Integer>();
		for (int i = 0; i < times.size(); i++) {
			order.add(i);
		}
		final List<long[]> t = times;
		Collections.sort(order, new Comparator<Integer>() {
			@Override
			public int compare(Integer a, Integer b) {
				return Long.compare(t.get(a)[0], t.get(b)[0]);
			}
		});

		List<MkvSubtitle> out = new ArrayList<MkvSubtitle>();
		for (int k = 0; k < order.size(); k++) {
			int i = order.get(k);
			long start = times.get(i)[0];
			long end = times.get(i)[1];
			if (end < start) {
				// No duration: until next subtitle, with a maximum
				end = start + FALLBACK_DURATION_MS;
				for (int j = k + 1; j < order.size(); j++) {
					long next = times.get(order.get(j))[0];
					if (next > start) {
						end = Math.min(end, next);
						break;
					}
				}
			}
			out.add(new MkvSubtitle(start, end, texts.get(i)));
		}
		return out;
	}

	@Override
	public void close() throws IOException {
		reader.close();
	}
}
