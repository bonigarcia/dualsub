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
package io.github.bonigarcia.dualsub.translate;

import java.util.List;

/**
 * Online service used to translate subtitles.
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
public interface TranslationService {

	/**
	 * Translates a list of texts.
	 *
	 * @param texts
	 *            texts to be translated
	 * @param languageFrom
	 *            source language (code as used in DualSub, e.g. "en", "zh-cn")
	 * @param languageTo
	 *            target language
	 * @return translated texts, in the same order as the input
	 * @throws TranslationException
	 *             if the service cannot translate the texts
	 */
	List<String> translate(List<String> texts, String languageFrom,
			String languageTo);

	/**
	 * @return maximum number of texts accepted in a single request
	 */
	int getMaxBatch();

}
