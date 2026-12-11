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

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.Properties;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import io.github.bonigarcia.dualsub.util.I18N;

/**
 * Texts of the interface: every supported language has the same texts as
 * the default one (English).
 *
 * @author Boni Garcia
 * @since 1.0.0
 */
public class TestLocale {

	@Test
	public void testSameKeys() throws IOException {
		Properties base = load("lang/messages.properties");
		for (String lang : I18N.LANGUAGES) {
			if (lang.equals("en")) {
				continue;
			}
			Properties translation = load(
					"lang/messages_" + lang + ".properties");
			Assertions.assertEquals(base.keySet(), translation.keySet(),
					"Texts of " + lang);
		}
	}

	@Test
	public void testNoFallbackToSystemLanguage() {
		Locale previous = Locale.getDefault();
		try {
			Locale.setDefault(new Locale("es"));
			I18N.setLanguage("en");
			Assertions.assertEquals("Preview", I18N.getText("ui.preview"));
			I18N.setLanguage("es");
			Assertions.assertEquals("Vista previa",
					I18N.getText("ui.preview"));
			Assertions.assertEquals("12 subtítulos",
					I18N.getText("ui.cues", 12));
		} finally {
			Locale.setDefault(previous);
			I18N.setLanguage("en");
		}
	}

	private static Properties load(String resource) throws IOException {
		Properties properties = new Properties();
		try (InputStream in = TestLocale.class.getClassLoader()
				.getResourceAsStream(resource)) {
			Assertions.assertNotNull(in, resource);
			properties.load(in);
		}
		return properties;
	}

}
