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

import io.github.bonigarcia.dualsub.srt.DesyncMode;
import io.github.bonigarcia.dualsub.srt.DualSrt;
import io.github.bonigarcia.dualsub.gui.FontMeasurer;
import io.github.bonigarcia.dualsub.srt.MergeOptions;
import io.github.bonigarcia.dualsub.srt.Merger;
import io.github.bonigarcia.dualsub.srt.Srt;
import io.github.bonigarcia.dualsub.util.Charset;

import java.io.IOException;
import java.io.InputStream;
import java.text.ParseException;
import java.util.Properties;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * TestSynchronization.
 * 
 * @author Boni Garcia (boni.gg@gmail.com)
 * @since 1.0.0
 */
public class TestSynchronization {

	private Properties properties;

	@BeforeEach
	public void setup() throws IOException {
		properties = new Properties();
		InputStream inputStream = Thread.currentThread()
				.getContextClassLoader()
				.getResourceAsStream("dualsub.properties");
		properties.load(inputStream);
	}

	@Test
	public void testDesynchronization() throws ParseException, IOException {
		// Input subtitles
		Srt srtLeft = new Srt("Exceptions (English).srt");
		Srt srtRight = new Srt("Exceptions (Spanish).srt");

		// Merge
		Merger merger = new Merger(".",
				new MergeOptions(new FontMeasurer("Tahoma", 17))
						.properties(properties).width(624).separator(".")
						.horizontal(false).desync(DesyncMode.MAX)
						.charset(Charset.ISO88591));

		DualSrt dualSrt1 = merger.mergeSubs(srtLeft, srtRight);
		String mergedFileName1 = merger.getMergedFileName(srtLeft, srtRight);

		DualSrt dualSrt2 = merger.mergeSubs(srtRight, srtLeft);
		String mergedFileName2 = merger.getMergedFileName(srtRight, srtLeft);

		Assertions.assertEquals(dualSrt1.size(), dualSrt2.size());
		Assertions.assertEquals(mergedFileName1, mergedFileName2);
	}

}
