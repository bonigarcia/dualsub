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
package io.github.bonigarcia.dualsub.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import io.github.bonigarcia.dualsub.srt.DesyncMode;
import io.github.bonigarcia.dualsub.srt.Srt;
import io.github.bonigarcia.dualsub.srt.SrtTime;
import io.github.bonigarcia.dualsub.srt.Synchronizer;
import io.github.bonigarcia.dualsub.srt.Synchronizer.Cue;
import io.github.bonigarcia.dualsub.srt.Synchronizer.Segment;

/**
 * Synchronization of subtitles timed in a different way (the same cases as
 * the tests of DualSub online).
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
public class TestSynchronizer {

	private static Srt srt(Object... cues) {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < cues.length; i += 3) {
			sb.append(i / 3 + 1).append('\n')
					.append(SrtTime.timing(((Number) cues[i]).longValue(),
							((Number) cues[i + 1]).longValue()))
					.append('\n').append(cues[i + 2]).append("\n\n");
		}
		return Srt.fromString("test.srt", sb.toString());
	}

	private static String text(List<Cue> cues) {
		return cues.stream()
				.map(c -> String.join(" ", c.getEntry().getSubtitleLines()))
				.collect(Collectors.joining("|"));
	}

	private static List<String> summary(List<Segment> segments) {
		List<String> out = new ArrayList<>();
		for (Segment s : segments) {
			out.add(s.getStart() + "-" + s.getEnd() + " " + text(s.getTop())
					+ "/" + text(s.getBottom()));
		}
		return out;
	}

	@Test
	public void testOneCueAndTwoCuesAreNotPiledUp() {
		Srt top = srt(1000, 2000, "One", 4000, 6000, "Two", 6500, 8000,
				"Three", 12000, 13000, "Four");
		Srt bottom = srt(1000, 2000, "Uno", 3800, 7000, "Dos y tres", 9000,
				10000, "Entre medias", 12000, 13000, "Cuatro");
		assertEquals(List.of("1000-2000 One/Uno", "3800-6500 Two/Dos y tres",
				"6500-8000 Three/Dos y tres", "9000-10000 /Entre medias",
				"12000-13000 Four/Cuatro"),
				summary(Synchronizer.merge(top.getSubtitles(),
						bottom.getSubtitles(), DesyncMode.AUTO)));
	}

	@Test
	public void testContiguousCuesSplitDifferentlyArePairedOneToOne() {
		// Same structure as a real pair: one subtitle is contiguous (end =
		// next start - 1) and splits a sentence in two entries
		Srt top = srt(16124, 18625, "PLANET 9", 34666, 35875, "A1", 35958,
				37666, "A2", 38625, 39625, "A3", 39708, 41583, "A4", 43916,
				46833, "A5", 46916, 48583, "A6", 49458, 51125, "A7");
		Srt bottom = srt(34583, 35874, "B1", 35875, 37624, "B2", 37625,
				39374, "B3", 39375, 41540, "B4", 43750, 45499, "B5a", 45500,
				46832, "B5b", 46833, 48750, "B6", 49500, 51125, "B7");
		List<String> texts = Synchronizer
				.merge(top.getSubtitles(), bottom.getSubtitles(),
						DesyncMode.AUTO)
				.stream().map(s -> text(s.getTop()) + "/" + text(s.getBottom()))
				.collect(Collectors.toList());
		assertEquals(List.of("PLANET 9/", "A1/B1", "A2/B2", "A3/B3", "A4/B4",
				"A5/B5a", "A5/B5b", "A6/B6", "A7/B7"), texts);
	}

	@Test
	public void testMissingTranslationIsHeldWhileItsSentenceIsShown() {
		Srt top = srt(0, 4000, "A long sentence");
		Srt bottom = srt(0, 2500, "Una frase larga", 6000, 7000, "Otra");
		assertEquals(
				List.of("0-4000 A long sentence/Una frase larga",
						"6000-7000 /Otra"),
				summary(Synchronizer.merge(top.getSubtitles(),
						bottom.getSubtitles(), DesyncMode.AUTO)));
	}

	@ParameterizedTest
	@EnumSource(DesyncMode.class)
	public void testRealSubtitlesAreNeverPiledUp(DesyncMode mode)
			throws Exception {
		for (String name : List.of("Django Unchained",
				"Game of Thrones 1x01 - Winter Is Coming", "Exceptions")) {
			Srt top = new Srt(name + " (English).srt");
			Srt bottom = new Srt(name + " (Spanish).srt");
			List<Segment> segments = Synchronizer.merge(top.getSubtitles(),
					bottom.getSubtitles(), mode);
			long previousEnd = 0;
			for (Segment s : segments) {
				assertTrue(s.getTop().size() <= 1 && s.getBottom().size() <= 1,
						name + " " + mode + ": piled up entries at "
								+ SrtTime.format(s.getStart()));
				assertTrue(s.getStart() >= previousEnd,
						name + " " + mode + ": overlapping segments");
				previousEnd = s.getEnd();
			}
		}
	}

}
