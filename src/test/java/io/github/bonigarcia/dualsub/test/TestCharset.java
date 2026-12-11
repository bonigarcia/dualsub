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

import java.io.IOException;
import java.io.InputStream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.github.bonigarcia.dualsub.util.Charset;

/**
 * TestCharset.
 * 
 * @author Boni Garcia (boni.gg@gmail.com)
 * @since 1.0.0
 */
public class TestCharset {

	@ParameterizedTest
	@CsvSource(delimiter = ';', value = {
			"Game of Thrones 1x01 - Winter Is Coming (English).srt;UTF-8",
			"Game of Thrones 1x01 - Winter Is Coming (Spanish).srt;WINDOWS-1252",
			"Breaking Bad 5x09 - Blood Money (English).srt;UTF-8",
			"Breaking Bad 5x09 - Blood Money (Spanish).srt;WINDOWS-1252",
			"Exceptions (English).srt;US-ASCII" })
	public void testDetectCharset(String file, String expectedCharset)
			throws IOException {
		try (InputStream inputStream = Thread.currentThread()
				.getContextClassLoader().getResourceAsStream(file)) {
			assertEquals(expectedCharset, Charset.detect(inputStream));
		}
	}

}
