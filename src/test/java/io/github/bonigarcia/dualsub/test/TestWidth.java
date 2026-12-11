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

import io.github.bonigarcia.dualsub.gui.FontMeasurer;
import io.github.bonigarcia.dualsub.srt.Layout;
import io.github.bonigarcia.dualsub.srt.MergeOptions;

/**
 * TestWidth.
 * 
 * @author Boni Garcia (boni.gg@gmail.com)
 * @since 1.0.0
 */
public class TestWidth {

	@Test
	public void testFontWidth() {
		FontMeasurer measurer = new FontMeasurer("Tahoma", 17);
		int shortWidth = measurer.width("12345678901234");
		int longWidth = measurer.width("1234567890123456789012345678");
		assertTrue(shortWidth > 0);
		assertTrue(longWidth > shortWidth);
		assertEquals(0, measurer.width(""));
	}

	@Test
	public void testLayout() {
		// 624 px minus a guard of 24 px, 10 px per character
		Layout layout = new Layout(
				new MergeOptions(text -> text.length() * 10).width(624)
						.guard(24).horizontal(false));
		assertEquals(50, layout.getWidth("Hello"));
		assertEquals(600, layout.getMaxWidth());
		assertEquals(10, layout.getSpaceWidth());
		// Half of the screen minus a gap of two spaces
		assertEquals(280, layout.getHalfWidth());
	}

}
