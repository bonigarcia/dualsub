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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.bonigarcia.dualsub.srt.Srt;
import io.github.bonigarcia.dualsub.translate.SubtitleText;
import io.github.bonigarcia.dualsub.translate.local.LocalTranslationService;
import io.github.bonigarcia.dualsub.translate.local.ModelRegistry;

/**
 * Local translation: preparation of the text, routes of models and (if the
 * engine is available, see {@link LocalTranslationService#findEngine()}) a real
 * translation.
 */
public class TestLocalTranslation {

	@TempDir
	Path tmp;

	@Test
	public void testSentenceInTwoLines() {
		SubtitleText text = new SubtitleText(
				Arrays.asList("I told you, I don't", "want to talk about it."));
		assertEquals(List.of("I told you, I don't want to talk about it."),
				text.getParts());
		assertEquals(List.of("Te lo dije,", "no quiero hablar de eso."), text
				.fromTranslation(List.of("Te lo dije, no quiero hablar de eso.")));
	}

	@Test
	public void testDialogueAndItalics() {
		SubtitleText dialogue = new SubtitleText(
				Arrays.asList("- Hey!", "- What is up?"));
		assertEquals(List.of("Hey!", "What is up?"), dialogue.getParts());
		assertEquals(List.of("- ¡Oye!", "- ¿Qué pasa?"),
				dialogue.fromTranslation(List.of("¡Oye!", "¿Qué pasa?")));
		SubtitleText italic = new SubtitleText(Arrays.asList("<i>Previously on",
				"<font color=\"#fff\">the show...</font></i>"));
		assertEquals(List.of("Previously on the show..."), italic.getParts());
		assertEquals(List.of("<i>Anteriormente...</i>"),
				italic.fromTranslation(List.of("Anteriormente...")));
	}

	@Test
	public void testSplitLine() {
		assertEquals(List.of("Short line"), SubtitleText.splitLine("Short line"));
		assertEquals(
				List.of("We need to get out of here,",
						"before the police arrive."),
				SubtitleText.splitLine(
						"We need to get out of here, before the police arrive."));
	}

	@Test
	public void testGuessLanguage() throws Exception {
		String en = "src/test/resources/Breaking Bad 5x09 - Blood Money (English).srt";
		String es = "src/test/resources/Breaking Bad 5x09 - Blood Money (Spanish).srt";
		assertEquals("en", SubtitleText.guessLanguage(lines(en), en));
		assertEquals("en", SubtitleText.guessLanguage(lines(en), "movie.srt"));
		assertEquals("es", SubtitleText.guessLanguage(lines(es), "movie.srt"));
		assertEquals("es", SubtitleText.guessLanguage(List.of(), "movie.es.srt"));
		assertEquals(null, SubtitleText.guessLanguage(List.of(), "movie.srt"));
	}

	private static List<List<String>> lines(String file) throws Exception {
		List<List<String>> out = new java.util.ArrayList<>();
		new Srt(file).getSubtitles().values()
				.forEach(e -> out.add(e.getSubtitleLines()));
		return out;
	}

	private static final String REGISTRY = "{\"models\":{"
			+ "\"en-es\":[{\"releaseStatus\":\"Release\",\"files\":{\"model\":{\"path\":\"models/en-es/r1/exported/model.enes.intgemm.alphas.bin.gz\"},\"lexicalShortlist\":{\"path\":\"models/en-es/r1/exported/lex.bin.gz\"},\"vocab\":{\"path\":\"models/en-es/r1/exported/vocab.enes.spm.gz\"}}}],"
			+ "\"es-en\":[{\"releaseStatus\":\"Release\",\"files\":{\"model\":{\"path\":\"models/es-en/r2/exported/m.bin.gz\"},\"lexicalShortlist\":{\"path\":\"models/es-en/r2/exported/l.bin.gz\"},\"vocab\":{\"path\":\"models/es-en/r2/exported/v.spm.gz\"}}}],"
			+ "\"en-fr\":[{\"releaseStatus\":\"Dev\",\"files\":{}},{\"releaseStatus\":\"Release\",\"files\":{\"model\":{\"path\":\"models/en-fr/r3/exported/m.bin.gz\"},\"lexicalShortlist\":{\"path\":\"models/en-fr/r3/exported/l.bin.gz\"},\"vocab\":{\"path\":\"models/en-fr/r3/exported/v.spm.gz\"}}}],"
			+ "\"en-zh_hant\":[{\"releaseStatus\":\"Release\",\"files\":{\"model\":{\"path\":\"models/en-zh_hant/r4/exported/m.bin.gz\"},\"lexicalShortlist\":{\"path\":\"models/en-zh_hant/r4/exported/l.bin.gz\"},\"srcVocab\":{\"path\":\"models/en-zh_hant/r4/exported/s.spm.gz\"},\"trgVocab\":{\"path\":\"models/en-zh_hant/r4/exported/t.spm.gz\"}}}]"
			+ "}}";

	@Test
	public void testRoutes() throws Exception {
		Files.writeString(tmp.resolve("models.json"), REGISTRY);
		ModelRegistry registry = new ModelRegistry(tmp);
		assertEquals(1, registry.route("en", "es").size());
		assertEquals(2, registry.route("es", "fr").size());
		assertEquals(2, registry.route("es", "zh-tw").size());
		assertTrue(registry.route("fr", "es").isEmpty());
		assertTrue(registry.route("es", "es").isEmpty());
		assertEquals(List.of("en", "es", "fr", "zh-tw"),
				registry.getLanguages());
		assertFalse(registry.isDownloaded(registry.route("en", "es")));
	}

	@Test
	public void testRealTranslation() throws Exception {
		assumeTrue(LocalTranslationService.findEngine() != null
				&& System.getenv("DUALSUB_TEST_LOCAL_TRANSLATION") != null,
				"Local translation engine not available");
		LocalTranslationService service = LocalTranslationService
				.getInstance();
		Srt srt = new Srt(
				"src/test/resources/Game of Thrones 1x01 - Winter Is Coming (English)(short).srt");
		Srt translated = Srt.translate(srt, "en", "es", service, 128);
		assertEquals(srt.getSubtitles().size(),
				translated.getSubtitles().size());
		StringBuilder all = new StringBuilder();
		translated.getSubtitles().values()
				.forEach(e -> all.append(e.getSubtitleLines()).append('\n'));
		System.out.println(all);
		assertTrue(all.toString().matches("(?s).*\\b(el|la|de|que)\\b.*"),
				all.toString());
		service.stop();
	}

}
