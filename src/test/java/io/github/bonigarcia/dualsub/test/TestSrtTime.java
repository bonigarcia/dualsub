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
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import io.github.bonigarcia.dualsub.srt.SrtTime;

/**
 * Conversion of SRT times.
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
public class TestSrtTime {

	@Test
	public void testParseAndFormat() {
		assertEquals(0, SrtTime.parse("00:00:00,000"));
		assertEquals(5_025_678, SrtTime.parse("01:23:45,678"));
		assertEquals(5_025_678, SrtTime.parse("01:23:45.678"));
		assertEquals("01:23:45,678", SrtTime.format(5_025_678));
		// More than 24 hours does not wrap around
		assertEquals("25:00:00,001", SrtTime.format(SrtTime.parse("25:00:00,001")));
	}

	@Test
	public void testTiming() {
		String timing = "00:00:01,500 --> 00:00:02,250";
		assertEquals(1_500, SrtTime.start(timing));
		assertEquals(2_250, SrtTime.end(timing));
		assertEquals(timing, SrtTime.timing(1_500, 2_250));
	}

	@Test
	public void testWrongTime() {
		assertThrows(IllegalArgumentException.class,
				() -> SrtTime.parse("00:01"));
		assertThrows(IllegalArgumentException.class,
				() -> SrtTime.start("00:00:01,000"));
	}

}
