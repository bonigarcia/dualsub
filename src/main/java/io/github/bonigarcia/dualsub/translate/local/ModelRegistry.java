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
package io.github.bonigarcia.dualsub.translate.local;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.LongConsumer;
import java.util.zip.GZIPInputStream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import io.github.bonigarcia.dualsub.translate.TranslationCanceled;
import io.github.bonigarcia.dualsub.translate.TranslationException;

/**
 * Models of Firefox Translations (Mozilla, MPL-2.0), downloaded on demand from
 * the Mozilla model registry and kept in the folder of DualSub
 * (~/.dualsub/models). There are models from and to English for many
 * languages; English is the pivot between two other languages.
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
public class ModelRegistry {

	private static final Logger log = LoggerFactory
			.getLogger(ModelRegistry.class);

	public static final String REGISTRY = "https://storage.googleapis.com/moz-fx-translations-data--303e-prod-translations-data";
	private static final Duration REFRESH = Duration.ofDays(7);
	private static final String PIVOT = "en";

	/** DualSub language codes that are different in the registry. */
	private static final Map<String, String> CODES = Map.of("zh-cn", "zh",
			"zh-tw", "zh_hant", "iw", "he", "no", "nb");

	private final Path dir;
	private final HttpClient http;
	private Map<String, Model> models;

	/** A model of the registry (one direction, e.g. en-es). */
	public static class Model {
		final String pair;
		final String run;
		final Map<String, String> files = new LinkedHashMap<>();
		String modelHash;
		long size;

		Model(String pair, String run) {
			this.pair = pair;
			this.run = run;
		}
	}

	public ModelRegistry() {
		this(Paths.get(System.getProperty("user.home"), ".dualsub", "models"));
	}

	public ModelRegistry(Path dir) {
		this.dir = dir;
		this.http = HttpClient.newBuilder()
				.followRedirects(HttpClient.Redirect.NORMAL)
				.connectTimeout(Duration.ofSeconds(20)).build();
	}

	public Path getDir() {
		return dir;
	}

	/** Code of a language in the registry (e.g. "zh" for "zh-cn"). */
	public static String toRegistry(String code) {
		String lower = code.toLowerCase();
		return CODES.getOrDefault(lower, lower);
	}

	/** Code of a language in DualSub (e.g. "zh-cn" for "zh"). */
	public static String fromRegistry(String code) {
		for (Map.Entry<String, String> e : CODES.entrySet()) {
			if (e.getValue().equals(code)) {
				return e.getKey();
			}
		}
		return code;
	}

	/**
	 * Index of the models (the registry is read again once a week; if it
	 * cannot be read, the last copy is used).
	 */
	public synchronized Map<String, Model> getModels() {
		if (models != null) {
			return models;
		}
		Path index = dir.resolve("models.json");
		String json = null;
		try {
			boolean old = !Files.exists(index) || Files.getLastModifiedTime(index)
					.toInstant().isBefore(Instant.now().minus(REFRESH));
			if (old) {
				HttpResponse<String> res = http.send(HttpRequest
						.newBuilder(URI.create(REGISTRY + "/db/models.json"))
						.timeout(Duration.ofSeconds(60)).build(),
						HttpResponse.BodyHandlers
								.ofString(StandardCharsets.UTF_8));
				if (res.statusCode() == 200) {
					json = res.body();
					Files.createDirectories(dir);
					Files.writeString(index, json);
				} else {
					log.warn("Model registry answered {}", res.statusCode());
				}
			}
		} catch (IOException e) {
			log.warn("Model registry not available: {}", e.toString());
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new TranslationCanceled();
		}
		try {
			if (json == null && Files.exists(index)) {
				json = Files.readString(index);
			}
		} catch (IOException e) {
			log.warn("Cannot read {}", index, e);
		}
		if (json == null) {
			throw new TranslationException(
					"The list of translation models could not be downloaded (no Internet connection?)");
		}
		models = parse(json);
		return models;
	}

	static Map<String, Model> parse(String json) {
		Map<String, Model> out = new LinkedHashMap<>();
		JsonObject all = JsonParser.parseString(json).getAsJsonObject()
				.getAsJsonObject("models");
		for (Map.Entry<String, JsonElement> pair : all.entrySet()) {
			for (JsonElement candidate : pair.getValue().getAsJsonArray()) {
				JsonObject m = candidate.getAsJsonObject();
				JsonElement status = m.get("releaseStatus");
				if (status == null || !status.isJsonPrimitive()
						|| !"Release".equals(status.getAsString())) {
					continue;
				}
				JsonObject files = m.getAsJsonObject("files");
				String modelPath = files.getAsJsonObject("model").get("path")
						.getAsString();
				Model model = new Model(pair.getKey(), modelPath.split("/")[2]);
				model.files.put("model", modelPath);
				model.files.put("lex", files.getAsJsonObject("lexicalShortlist")
						.get("path").getAsString());
				for (String vocab : new String[] { "vocab", "srcVocab",
						"trgVocab" }) {
					if (files.has(vocab)) {
						model.files.put(vocab,
								files.getAsJsonObject(vocab).get("path")
										.getAsString());
					}
				}
				JsonObject modelFile = files.getAsJsonObject("model");
				if (modelFile.has("uncompressedHash")) {
					model.modelHash = modelFile.get("uncompressedHash")
							.getAsString();
				}
				if (modelFile.has("uncompressedSize")) {
					model.size = modelFile.get("uncompressedSize").getAsLong();
				}
				if (model.files.containsKey("vocab")
						|| model.files.containsKey("srcVocab")
								&& model.files.containsKey("trgVocab")) {
					out.put(pair.getKey(), model);
					break;
				}
			}
		}
		return out;
	}

	/**
	 * Models to translate between two languages (DualSub codes): the direct
	 * model, or two models through English; empty if there is no route.
	 */
	public List<Model> route(String from, String to) {
		Map<String, Model> all = getModels();
		String f = toRegistry(from);
		String t = toRegistry(to);
		if (f.equals(t)) {
			return Collections.emptyList();
		}
		Model direct = all.get(f + "-" + t);
		if (direct != null) {
			return List.of(direct);
		}
		Model first = all.get(f + "-" + PIVOT);
		Model second = all.get(PIVOT + "-" + t);
		if (first != null && second != null) {
			return List.of(first, second);
		}
		return Collections.emptyList();
	}

	/** Languages with models (DualSub codes), from and to English. */
	public List<String> getLanguages() {
		TreeSet<String> out = new TreeSet<>();
		for (String pair : getModels().keySet()) {
			for (String code : pair.split("-")) {
				out.add(fromRegistry(code));
			}
		}
		return new ArrayList<>(out);
	}

	/** True if the models of a route are already downloaded. */
	public boolean isDownloaded(List<Model> route) {
		for (Model m : route) {
			if (!Files.exists(config(m))) {
				return false;
			}
		}
		return true;
	}

	/** Approximate bytes to download for a route (compressed size). */
	public long downloadSize(List<Model> route) {
		long size = 0;
		for (Model m : route) {
			if (!Files.exists(config(m))) {
				// The models compress to about 72 %
				size += m.size * 72 / 100 + 3_000_000;
			}
		}
		return size;
	}

	private Path modelDir(Model m) {
		return dir.resolve(m.pair).resolve(m.run);
	}

	private Path config(Model m) {
		return modelDir(m).resolve("config.yml");
	}

	/**
	 * Downloads (if needed) the models of a route.
	 *
	 * @param progress
	 *            receives the number of bytes downloaded in each step
	 * @return configuration file of each model, for the engine
	 */
	public List<Path> download(List<Model> route, LongConsumer progress) {
		List<Path> configs = new ArrayList<>();
		for (Model m : route) {
			Path config = config(m);
			if (!Files.exists(config)) {
				try {
					downloadModel(m, progress);
				} catch (InterruptedIOException e) {
					throw new TranslationCanceled();
				} catch (IOException e) {
					throw new TranslationException(
							"The translation model " + m.pair
									+ " could not be downloaded: "
									+ e.getMessage(),
							e);
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
					throw new TranslationCanceled();
				}
			}
			configs.add(config);
		}
		return configs;
	}

	private void downloadModel(Model m, LongConsumer progress)
			throws IOException, InterruptedException {
		Path target = modelDir(m);
		Path tmp = dir.resolve(m.pair).resolve(m.run + ".part");
		deleteTree(tmp);
		Files.createDirectories(tmp);
		Map<String, String> names = new LinkedHashMap<>();
		for (Map.Entry<String, String> file : m.files.entrySet()) {
			String path = file.getValue();
			String name = path.substring(path.lastIndexOf('/') + 1)
					.replaceAll("\\.gz$", "");
			names.put(file.getKey(), name);
			HttpResponse<InputStream> res = http.send(
					HttpRequest.newBuilder(URI.create(REGISTRY + "/" + path))
							.timeout(Duration.ofMinutes(10)).build(),
					HttpResponse.BodyHandlers.ofInputStream());
			if (res.statusCode() != 200) {
				res.body().close();
				throw new IOException("HTTP " + res.statusCode() + " " + path);
			}
			try (InputStream raw = new CountingStream(res.body(), progress);
					InputStream in = path.endsWith(".gz")
							? new GZIPInputStream(raw, 1 << 16)
							: raw) {
				Files.copy(in, tmp.resolve(name),
						StandardCopyOption.REPLACE_EXISTING);
			}
		}
		if (m.modelHash != null) {
			String hash = sha256(tmp.resolve(names.get("model")));
			if (!hash.equalsIgnoreCase(m.modelHash)) {
				throw new IOException("wrong checksum");
			}
		}
		String vocabs = names.containsKey("vocab")
				? "- " + names.get("vocab") + "\n- " + names.get("vocab")
				: "- " + names.get("srcVocab") + "\n- " + names.get("trgVocab");
		String yml = "relative-paths: true\nmodels:\n- " + names.get("model")
				+ "\nvocabs:\n" + vocabs + "\nshortlist:\n- "
				+ names.get("lex") + "\n- false\n" + "beam-size: 1\n"
				+ "normalize: 1.0\n" + "word-penalty: 0\n"
				+ "max-length-break: 128\n" + "mini-batch-words: 1024\n"
				+ "workspace: 128\n" + "max-length-factor: 2.0\n"
				+ "skip-cost: true\n" + "cpu-threads: 0\n" + "quiet: true\n"
				+ "quiet-translation: true\n"
				+ "gemm-precision: int8shiftAlphaAll\n" + "alignment: soft\n";
		Files.writeString(tmp.resolve("config.yml"), yml);
		deleteTree(target);
		Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE);
		// Old versions of the same pair
		try (var others = Files.list(dir.resolve(m.pair))) {
			for (Path other : (Iterable<Path>) others::iterator) {
				if (!other.equals(target)) {
					deleteTree(other);
				}
			}
		}
	}

	private static String sha256(Path file) throws IOException {
		try (InputStream in = Files.newInputStream(file)) {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			byte[] buffer = new byte[1 << 16];
			int n;
			while ((n = in.read(buffer)) > 0) {
				digest.update(buffer, 0, n);
			}
			return HexFormat.of().formatHex(digest.digest());
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	private static void deleteTree(Path path) throws IOException {
		if (!Files.exists(path)) {
			return;
		}
		try (var walk = Files.walk(path)) {
			List<Path> all = new ArrayList<>(walk.toList());
			Collections.reverse(all);
			for (Path p : all) {
				Files.deleteIfExists(p);
			}
		}
	}

	/** Stream that tells how many bytes are read (and can be interrupted). */
	private static class CountingStream extends InputStream {
		private final InputStream in;
		private final LongConsumer progress;

		CountingStream(InputStream in, LongConsumer progress) {
			this.in = in;
			this.progress = progress == null ? n -> {
			} : progress;
		}

		@Override
		public int read() throws IOException {
			byte[] one = new byte[1];
			return read(one, 0, 1) == -1 ? -1 : one[0] & 0xff;
		}

		@Override
		public int read(byte[] b, int off, int len) throws IOException {
			if (Thread.currentThread().isInterrupted()) {
				throw new InterruptedIOException("canceled");
			}
			int n = in.read(b, off, len);
			if (n > 0) {
				progress.accept(n);
			}
			return n;
		}

		@Override
		public void close() throws IOException {
			in.close();
		}
	}
}
