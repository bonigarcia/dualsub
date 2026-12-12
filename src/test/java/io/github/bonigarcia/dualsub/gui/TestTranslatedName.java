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
package io.github.bonigarcia.dualsub.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

public class TestTranslatedName {

	@Test
	public void testLanguageReplaced() {
		assertEquals("Movie (Spanish).srt",
				DualSub.translatedName("Movie (English).srt", "es"));
		assertEquals("Movie (English).srt",
				DualSub.translatedName("Movie [Español].srt", "en"));
		assertEquals("movie.es.srt",
				DualSub.translatedName("movie.en.srt", "es"));
		assertEquals("movie.fr.srt", DualSub.translatedName("movie.mkv", "fr"));
		assertEquals("Movie (2020).es.srt",
				DualSub.translatedName("Movie (2020).srt", "es"));
	}

}
