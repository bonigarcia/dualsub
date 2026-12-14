/*
 * (C) Copyright 2014 Boni Garcia (http://bonigarcia.github.io/)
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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.bonigarcia.dualsub.srt.DualSrt;
import io.github.bonigarcia.dualsub.srt.Entry;
import io.github.bonigarcia.dualsub.srt.MergeOptions;
import io.github.bonigarcia.dualsub.srt.Merger;
import io.github.bonigarcia.dualsub.srt.OutputFormat;
import io.github.bonigarcia.dualsub.srt.Srt;
import io.github.bonigarcia.dualsub.srt.Synchronizer;

/**
 * Output formats (WebVTT and ASS), layout options of DualSub 2.0 (lines,
 * position, screen), ASS input, and estimation of the delay.
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
public class TestOutputFormats {

	private static final String EN = "1\n00:00:01,000 --> 00:00:03,000\n"
			+ "Hello\nmy friend\n\n2\n00:00:05,000 --> 00:00:06,000\n"
			+ "Only English\n";
	private static final String ES = "1\n00:00:01,000 --> 00:00:03,000\n"
			+ "Hola, amigo & compañero < 3\n";

	@TempDir
	Path tempDir;

	private static MergeOptions options() {
		return new MergeOptions(text -> text.length() * 10)
				.colors(null, "#ffd966");
	}

	private static DualSrt merge(MergeOptions options) {
		return new Merger(".", options).mergeSubs(
				Srt.fromString("movie.en.srt", EN),
				Srt.fromString("movie.es.srt", ES));
	}

	private static String srt(MergeOptions options) {
		return merge(options).toSrt().replace("\r\n", "\n");
	}

	@Test
	public void testJoinLinesAndKeepPosition() {
		String joined = srt(options());
		assertTrue(joined.contains("Hello my friend\n"
				+ "<font color=\"#ffd966\">Hola, amigo & compañero < 3</font>"),
				joined);

		String lines = srt(options().joinLines(false).keepPosition(true));
		assertTrue(lines.contains("Hello\nmy friend\n<font"), lines);
		// Blank line in place of the missing Spanish subtitle
		assertTrue(lines.contains("Only English\n&nbsp;\n"), lines);
	}

	@Test
	public void testNoSignature() {
		assertTrue(srt(options()).contains("Subtitles merged by DualSub"));
		assertFalse(srt(options().signature(false))
				.contains("Subtitles merged by DualSub"));
	}

	@Test
	public void testVtt() {
		String vtt = merge(options().format(OutputFormat.VTT)).format();
		assertTrue(vtt.startsWith("WEBVTT\n\nSTYLE\n"
				+ "::cue(.bottom) { color: #ffd966; }\n\n"), vtt);
		assertTrue(vtt.contains("00:00:01.000 --> 00:00:03.000\n"
				+ "Hello my friend\n"
				+ "<c.bottom>Hola, amigo &amp; compañero &lt; 3</c>\n"), vtt);
		assertTrue(vtt.contains("Subtitles merged by DualSub"), vtt);
	}

	@Test
	public void testAss() {
		String ass = merge(options().format(OutputFormat.ASS)
				.playerFont("Verdana", 20)).format();
		assertTrue(ass.startsWith("[Script Info]"), ass);
		assertTrue(ass.contains("Style: Bottom,Verdana,36,&H0066D9FF,"), ass);
		assertTrue(ass.contains("Dialogue: 0,0:00:01.00,0:00:03.00,Bottom,,"
				+ "0,0,0,,{\\c&HFFFFFF&}Hello my friend\\N"
				+ "{\\c&H66D9FF&}Hola, amigo & compañero < 3"), ass);

		String screen = merge(options().screen(true)).format();
		assertTrue(screen.contains("Style: Top,Arial,45,&H00FFFFFF,"), screen);
		assertTrue(screen.contains(",8,40,40,30,1"), screen);
		assertTrue(screen.contains(",Top,,0,0,0,,Hello my friend"), screen);
		assertTrue(screen.contains(",Bottom,,0,0,0,,Hola, amigo"), screen);
	}

	@Test
	public void testUtf8Bom() throws Exception {
		Path file = tempDir.resolve("out.srt");
		merge(options().charset(DualSrt.UTF8_BOM)).write(file.toString());
		byte[] bytes = Files.readAllBytes(file);
		assertEquals((byte) 0xEF, bytes[0]);
		assertEquals((byte) 0xBB, bytes[1]);
		assertEquals((byte) 0xBF, bytes[2]);
		assertTrue(new String(bytes, StandardCharsets.UTF_8)
				.contains("compañero"));
	}

	@Test
	public void testUtf8BomByDefault() throws Exception {
		Path file = tempDir.resolve("default.srt");
		merge(options()).write(file.toString());
		byte[] bytes = Files.readAllBytes(file);
		assertEquals((byte) 0xEF, bytes[0]);
		assertEquals((byte) 0xBB, bytes[1]);
		assertEquals((byte) 0xBF, bytes[2]);

		// The BOM is ignored when the file is read again
		Srt reread = new Srt(file.toString());
		assertEquals("UTF-8", reread.getCharset().toUpperCase());
		Entry first = reread.getSubtitles().values().iterator().next();
		assertTrue(String.join("\n", first.getSubtitleLines())
				.contains("Hello my friend"), first.toString());
	}

	@Test
	public void testUtf8WithoutBom() throws Exception {
		Path file = tempDir.resolve("plain.srt");
		merge(options().charset("UTF-8")).write(file.toString());
		assertEquals((byte) '1', Files.readAllBytes(file)[0]);
	}

	@Test
	public void testFileName() {
		Merger merger = new Merger("out",
				options().format(OutputFormat.ASS));
		String name = merger.getMergedFileName(
				Srt.fromString("Movie.en.srt", EN),
				Srt.fromString("Movie.es.vtt", ES));
		assertTrue(name.endsWith("Movie.ass"), name);
		assertEquals("movie.srt",
				Merger.compareNames("movie.mkv", "movie.mkv"));
	}

	@Test
	public void testAssInput() throws Exception {
		String ass = "[Script Info]\nTitle: test\n\n[V4+ Styles]\n"
				+ "Format: Name, Fontname\nStyle: Default,Arial\n\n"
				+ "[Events]\n"
				+ "Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\n"
				+ "Dialogue: 0,0:00:01.50,0:00:03.00,Default,,0,0,0,,{\\i1}Hello,{\\i0} world\\Nsecond line\n"
				+ "Comment: 0,0:00:02.00,0:00:03.00,Default,,0,0,0,,Ignored\n"
				+ "Dialogue: 0,0:00:04.00,0:00:05.25,Default,,0,0,0,,{\\p1}m 0 0 l 10 10{\\p0}\n"
				+ "Dialogue: 0,1:00:04.00,1:00:05.00,Default,,0,0,0,,Bye\n";
		Path file = tempDir.resolve("movie.ass");
		Files.write(file, ass.getBytes(StandardCharsets.UTF_8));
		Srt srt = new Srt(file.toString());
		assertEquals(Arrays.asList("00:00:01,500 --> 00:00:03,000",
				"01:00:04,000 --> 01:00:05,000"),
				new ArrayList<>(srt.getSubtitles().keySet()));
		List<String> texts = new ArrayList<>();
		for (Entry e : srt.getSubtitles().values()) {
			texts.add(String.join("|", e.getSubtitleLines()));
		}
		assertEquals(Arrays.asList("Hello, world|second line", "Bye"), texts);
	}

	@Test
	public void testEstimateOffset() {
		StringBuilder top = new StringBuilder();
		StringBuilder bottom = new StringBuilder();
		long[] starts = { 1000, 4200, 9000, 15300, 21000, 26500, 33000, 40100,
				47000, 52000 };
		for (int i = 0; i < starts.length; i++) {
			long s = starts[i];
			top.append(i + 1).append('\n').append(timing(s, s + 2000))
					.append("\nText ").append(i).append("\n\n");
			// The bottom subtitle is 2.3 seconds late (with some jitter)
			long b = s + 2300 + (i % 3) * 20;
			bottom.append(i + 1).append('\n').append(timing(b, b + 2000))
					.append("\nTexto ").append(i).append("\n\n");
		}
		long offset = Synchronizer.estimateOffset(
				Srt.fromString("a.srt", top.toString()).getSubtitles(),
				Srt.fromString("b.srt", bottom.toString()).getSubtitles());
		assertTrue(offset <= -2300 && offset >= -2340, "offset " + offset);
	}

	private static String timing(long start, long end) {
		return io.github.bonigarcia.dualsub.srt.SrtTime.timing(start, end);
	}

}
