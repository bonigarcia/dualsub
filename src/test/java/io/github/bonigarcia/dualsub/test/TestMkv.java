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
package io.github.bonigarcia.dualsub.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.nio.file.Files;

import org.junit.jupiter.api.Test;

import io.github.bonigarcia.dualsub.mkv.MkvParser;
import io.github.bonigarcia.dualsub.mkv.MkvSubtitle;
import io.github.bonigarcia.dualsub.mkv.MkvSubtitleFile;
import io.github.bonigarcia.dualsub.mkv.MkvTrack;
import io.github.bonigarcia.dualsub.mkv.MkvTrackSelector;
import io.github.bonigarcia.dualsub.srt.DesyncMode;
import io.github.bonigarcia.dualsub.srt.DualSrt;
import io.github.bonigarcia.dualsub.srt.Entry;
import io.github.bonigarcia.dualsub.srt.Merger;
import io.github.bonigarcia.dualsub.srt.Srt;
import io.github.bonigarcia.dualsub.srt.SrtUtils;

/**
 * Tests for the subtitle extraction from MKV files. The sample files were
 * created with ffmpeg (H.264 video, AAC audio, SRT and ASS subtitles, plus
 * WebVTT in sample-live.mkv). sample-unknown-size.mkv is sample.mkv with
 * segment and cluster sizes set to "unknown", as in live streams.
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
public class TestMkv {

	private File resource(String name) throws URISyntaxException {
		return new File(Thread.currentThread().getContextClassLoader()
				.getResource("mkv/" + name).toURI());
	}

	@Test
	public void testListTracks() throws Exception {
		List<MkvTrack> tracks = MkvParser
				.listSubtitleTracks(resource("sample.mkv"));
		assertEquals(2, tracks.size());

		MkvTrack eng = tracks.get(0);
		assertEquals("eng", eng.getLanguage());
		assertEquals("English", eng.getName());
		assertEquals("SRT", eng.getFormat());
		assertTrue(eng.isSupported());

		MkvTrack spa = tracks.get(1);
		assertEquals("spa", spa.getLanguage());
		assertEquals("Español", spa.getName());
		assertEquals("ASS", spa.getFormat());
		assertTrue(spa.isSupported());
		assertEquals("#" + spa.getNumber() + " spa - Español [ASS]",
				spa.getLabel());
	}

	@Test
	public void testExtractSrtAndAss() throws Exception {
		checkSample(resource("sample.mkv"));
	}

	@Test
	public void testUnknownSizes() throws Exception {
		checkSample(resource("sample-unknown-size.mkv"));
	}

	private void checkSample(File mkv) throws IOException {
		List<MkvTrack> tracks = MkvParser.listSubtitleTracks(mkv);
		long eng = tracks.get(0).getNumber();
		long spa = tracks.get(1).getNumber();
		Map<Long, List<MkvSubtitle>> subs = MkvParser.extract(mkv,
				Arrays.asList(eng, spa));

		List<MkvSubtitle> engSubs = subs.get(eng);
		assertEquals(3, engSubs.size());
		assertEquals(1000, engSubs.get(0).getStart());
		assertEquals(3500, engSubs.get(0).getEnd());
		assertEquals("Hello, <i>world</i>!", engSubs.get(0).getText());
		assertEquals("Second line one\nSecond line two",
				engSubs.get(1).getText());
		assertEquals(65250, engSubs.get(2).getStart());
		assertEquals(67000, engSubs.get(2).getEnd());

		// The ASS drawing is discarded
		List<MkvSubtitle> spaSubs = subs.get(spa);
		assertEquals(3, spaSubs.size());
		assertEquals("¡Hola, mundo!", spaSubs.get(0).getText());
		assertEquals("Segunda línea uno\nSegunda línea dos",
				spaSubs.get(1).getText());
		assertEquals("Subtítulo tardío", spaSubs.get(2).getText());
	}

	@Test
	public void testWebVtt() throws Exception {
		File mkv = resource("sample-live.mkv");
		List<MkvTrack> tracks = MkvParser.listSubtitleTracks(mkv);
		assertEquals(3, tracks.size());
		MkvTrack vtt = tracks.get(2);
		assertEquals("fre", vtt.getLanguage());
		assertEquals("WebVTT", vtt.getFormat());

		Srt srt = new MkvSubtitleFile(mkv, vtt).toSrt();
		Map<String, Entry> entries = srt.getSubtitles();
		assertEquals(3, entries.size());
		Entry first = entries.get("00:00:01,000 --> 00:00:03,500");
		assertEquals(Arrays.asList("Hello, world!"), first.getSubtitleLines());
	}

	@Test
	public void testToSrt() throws Exception {
		File mkv = resource("sample.mkv");
		MkvTrack spa = MkvParser.listSubtitleTracks(mkv).get(1);
		MkvSubtitleFile file = new MkvSubtitleFile(mkv, spa);
		Srt srt = file.toSrt();

		assertTrue(srt.getFileName().endsWith("sample.srt"));
		assertEquals("UTF-8", srt.getCharset());
		Map<String, Entry> entries = srt.getSubtitles();
		assertEquals(3, entries.size());
		assertEquals(
				Arrays.asList("Segunda línea uno", "Segunda línea dos"),
				entries.get("00:00:04,000 --> 00:00:06,000")
						.getSubtitleLines());
		assertTrue(entries.containsKey("00:01:05,250 --> 00:01:07,000"));
	}

	@Test
	public void testMergeTracks() throws Exception {
		File mkv = resource("sample.mkv");
		List<MkvTrack> tracks = MkvParser.listSubtitleTracks(mkv);
		Srt left = new MkvSubtitleFile(mkv, tracks.get(0)).toSrt();
		Srt right = new MkvSubtitleFile(mkv, tracks.get(1)).toSrt();

		Properties properties = new Properties();
		properties.load(Thread.currentThread().getContextClassLoader()
				.getResourceAsStream("dualsub.properties"));
		SrtUtils.init("624", "Tahoma", 17, true, true, ".", 50, false, null,
				null);
		File outputFolder = Files.createTempDirectory("dualsub").toFile();
		Merger merger = new Merger(outputFolder.getAbsolutePath(), false,
				1000, false, properties, "UTF-8", DesyncMode.LEFT, false, true);
		DualSrt dualSrt = merger.mergeSubs(left, right);
		String mergedFileName = merger.getMergedFileName(left, right);
		assertEquals(new File(outputFolder, "sample.srt").getAbsolutePath(),
				mergedFileName);
		dualSrt.writeSrt(mergedFileName, "UTF-8", false, true);

		String merged = new String(Files.readAllBytes(new File(mergedFileName)
				.toPath()), StandardCharsets.UTF_8);
		assertTrue(merged.contains("Hello, world!"));
		assertTrue(merged.contains("\u00a1Hola, mundo!"));
		assertTrue(merged.contains("Subt\u00edtulo tard\u00edo"));
	}

	@Test
	public void testFormats() {
		MkvTrack pgs = new MkvTrack();
		pgs.setCodecId("S_HDMV/PGS");
		assertFalse(pgs.isSupported());
		assertEquals("PGS", pgs.getFormat());

		MkvTrack vobsub = new MkvTrack();
		vobsub.setCodecId("S_VOBSUB");
		assertFalse(vobsub.isSupported());

		MkvTrack srt = new MkvTrack();
		srt.setCodecId("S_TEXT/UTF8");
		srt.setEncrypted(true);
		assertFalse(srt.isSupported());
	}

	@Test
	public void testAssConversion() {
		MkvTrack ass = new MkvTrack();
		ass.setCodecId("S_TEXT/ASS");
		assertEquals("Line one\nLine  two",
				toText(ass, "3,0,Default,,0,0,0,,{\\an8}Line one\\NLine\\h two"));
		assertEquals("Commas, are, kept",
				toText(ass, "4,0,Default,Bob,0,0,0,,Commas, are, kept"));
		assertNull(toText(ass, "5,0,Default,,0,0,0,,{\\p2}m 0 0 l 1 1"));
	}

	private String toText(MkvTrack track, String block) {
		return MkvParser.toText(track, block.getBytes(StandardCharsets.UTF_8));
	}

	private MkvTrack track(long number, String language, String name,
			String codec, boolean forced) {
		MkvTrack t = new MkvTrack();
		t.setNumber(number);
		t.setLanguage(language);
		t.setName(name);
		t.setCodecId(codec);
		t.setForced(forced);
		return t;
	}

	@Test
	public void testTrackSelector() {
		MkvTrack pgs = track(3, "eng", "", "S_HDMV/PGS", false);
		MkvTrack engForced = track(4, "eng", "Forced", "S_TEXT/UTF8", true);
		MkvTrack eng = track(5, "eng", "Full", "S_TEXT/UTF8", false);
		MkvTrack spa = track(6, "spa", "", "S_TEXT/ASS", false);
		List<MkvTrack> tracks = Arrays.asList(pgs, engForced, eng, spa);

		// No previous choice: first full track and another language
		MkvTrack[] sel = MkvTrackSelector.preselect(tracks, "", "", true);
		assertEquals(eng, sel[0]);
		assertEquals(spa, sel[1]);
		sel = MkvTrackSelector.preselect(tracks, "", "", false);
		assertEquals(spa, sel[0]);
		assertEquals(eng, sel[1]);

		// Previous choice (languages) is remembered
		sel = MkvTrackSelector.preselect(tracks, "spa", "eng", true);
		assertEquals(spa, sel[0]);
		assertEquals(eng, sel[1]);

		// Same choice in another episode, with different track numbers
		List<MkvTrack> other = Arrays.asList(
				track(2, "spa", "", "S_TEXT/ASS", false),
				track(7, "eng", "Forced", "S_TEXT/UTF8", true),
				track(8, "eng", "Full", "S_TEXT/UTF8", false));
		assertEquals(8, MkvTrackSelector.match(other, eng).getNumber());
		assertEquals(7, MkvTrackSelector.match(other, engForced).getNumber());
		assertEquals(2, MkvTrackSelector.match(other, spa).getNumber());
		assertNull(MkvTrackSelector.match(other,
				track(9, "ger", "", "S_TEXT/UTF8", false)));
	}

	@Test
	public void testFormatTime() {
		assertEquals("00:00:00,000", MkvSubtitleFile.formatTime(0));
		assertEquals("01:02:03,004", MkvSubtitleFile.formatTime(3723004));
	}

	@Test
	public void testNotMkv() throws Exception {
		File srt = new File(Thread.currentThread().getContextClassLoader()
				.getResource("Exceptions (English).srt").toURI());
		assertThrows(IOException.class,
				() -> MkvParser.listSubtitleTracks(srt));
	}
}
