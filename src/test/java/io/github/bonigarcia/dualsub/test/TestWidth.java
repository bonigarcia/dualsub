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
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import io.github.bonigarcia.dualsub.srt.SrtUtils;

/**
 * TestWidth.
 * 
 * @author Boni Garcia (boni.gg@gmail.com)
 * @since 1.0.0
 */
public class TestWidth {

	@Test
	public void testFontWidth() {
		SrtUtils.init("624", "Tahoma", 17, true, true, ".", 50, false, null,
				null);
		int shortWidth = SrtUtils.getWidth("12345678901234");
		int longWidth = SrtUtils.getWidth("1234567890123456789012345678");
		assertTrue(shortWidth > 0);
		assertTrue(longWidth > shortWidth);
		assertEquals(0, SrtUtils.getWidth(""));
	}

	@Test
	public void testCustomMeasurer() {
		// 624 px minus a guard of 24 px, 10 px per character
		SrtUtils.init("624", text -> text.length() * 10, true, false, ".", 24,
				false, null, null);
		assertEquals(50, SrtUtils.getWidth("Hello"));
		assertEquals(600, SrtUtils.getMaxWidth());
		assertEquals(10, SrtUtils.getSpaceWidth());
		// Half of the screen minus a gap of two spaces
		assertEquals(280, SrtUtils.getHalfWidth());
	}

}
