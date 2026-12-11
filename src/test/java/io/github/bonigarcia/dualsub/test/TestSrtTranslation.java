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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import io.github.bonigarcia.dualsub.srt.Entry;
import io.github.bonigarcia.dualsub.srt.Srt;
import io.github.bonigarcia.dualsub.translate.TranslationException;
import io.github.bonigarcia.dualsub.translate.TranslationService;

/**
 * Translation of a subtitle (with a fake translation service).
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
public class TestSrtTranslation {

	private final List<List<String>> requests = new ArrayList<>();

	private final TranslationService upperCase = new TranslationService() {
		@Override
		public List<String> translate(List<String> texts, String from,
				String to) {
			requests.add(new ArrayList<>(texts));
			return texts.stream().map(String::toUpperCase)
					.collect(Collectors.toList());
		}

		@Override
		public int getMaxBatch() {
			return 3;
		}
	};

	private Srt srt(int entries) {
		Map<String, Entry> subtitles = new LinkedHashMap<>();
		for (int i = 0; i < entries; i++) {
			Entry entry = new Entry();
			entry.add("line " + i);
			entry.add("second " + i);
			subtitles.put(String.format("00:00:%02d,000 --> 00:00:%02d,500", i,
					i), entry);
		}
		return new Srt("movie.srt", subtitles, "UTF-8");
	}

	@Test
	public void testTranslateInBatches() {
		Srt translated = Srt.translate(srt(7), "en", "es", upperCase, 128);

		// Batches limited by the service (3 texts per request)
		assertEquals(Arrays.asList(3, 3, 1), requests.stream()
				.map(List::size).collect(Collectors.toList()));
		// The lines of each entry are joined
		assertEquals("line 0 second 0", requests.get(0).get(0));

		assertEquals(7, translated.getSubtitles().size());
		assertEquals(Arrays.asList("LINE 6 SECOND 6"), translated
				.getSubtitles().get("00:00:06,000 --> 00:00:06,500")
				.getSubtitleLines());
		// No file name, so the merged name is taken from the original
		assertNull(translated.getFileName());
	}

	@Test
	public void testBatchLimitedByProperties() {
		Srt.translate(srt(5), "en", "es", upperCase, 2);
		assertEquals(Arrays.asList(2, 2, 1), requests.stream()
				.map(List::size).collect(Collectors.toList()));
	}

	@Test
	public void testMissingTranslations() {
		TranslationService missing = new TranslationService() {
			@Override
			public List<String> translate(List<String> texts, String from,
					String to) {
				return texts.subList(1, texts.size());
			}

			@Override
			public int getMaxBatch() {
				return 10;
			}
		};
		assertThrows(TranslationException.class,
				() -> Srt.translate(srt(3), "en", "es", missing, 128));
	}

}
