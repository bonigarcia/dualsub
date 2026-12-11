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
import io.github.bonigarcia.dualsub.srt.Merger;
import io.github.bonigarcia.dualsub.srt.Srt;
import io.github.bonigarcia.dualsub.srt.SrtUtils;
import io.github.bonigarcia.dualsub.util.Charset;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * TestSrt.
 * 
 * @author Boni Garcia (boni.gg@gmail.com)
 * @since 1.0.0
 */
public class TestSrt {

	private Srt srtEn;
	private Srt srtEs;
	private Merger merger;

	@BeforeEach
	public void setup() throws IOException {
		String srtEnFile = "Game of Thrones 1x01 - Winter Is Coming (English).srt";
		String srtEsFile = "Game of Thrones 1x01 - Winter Is Coming (Spanish).srt";

		SrtUtils.init("624", "Tahoma", 17, false, false, ".", 50, false, null,
				null);
		srtEn = new Srt(srtEnFile);
		srtEs = new Srt(srtEsFile);
		Properties properties = new Properties();
		InputStream inputStream = Thread.currentThread()
				.getContextClassLoader()
				.getResourceAsStream("dualsub.properties");
		properties.load(inputStream);
		merger = new Merger(".", true, 1000, true, properties,
				Charset.ISO88591, DesyncMode.LEFT, false, true);
	}

	@Test
	public void testMergedFileName() {
		String mergedFileName = merger.getMergedFileName(srtEs, srtEn);
		Assertions.assertEquals("." + File.separator
				+ "Game of Thrones 1x01 - Winter Is Coming.srt", mergedFileName);
	}

}
