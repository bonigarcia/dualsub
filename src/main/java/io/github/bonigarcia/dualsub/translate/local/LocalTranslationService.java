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

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.LongConsumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.github.bonigarcia.dualsub.translate.TranslationCanceled;
import io.github.bonigarcia.dualsub.translate.TranslationException;
import io.github.bonigarcia.dualsub.translate.TranslationService;
import io.github.bonigarcia.dualsub.translate.local.ModelRegistry.Model;

/**
 * Local translation, in this computer: the engine of Firefox Translations
 * (bergamot-translator, built as the small program dualsub-translator that is
 * installed with DualSub) and the models of Mozilla, downloaded the first time
 * that each language is used. It needs no key, it is free and the subtitles
 * are not sent anywhere.
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
public class LocalTranslationService implements TranslationService {

	private static final Logger log = LoggerFactory
			.getLogger(LocalTranslationService.class);

	public static final String ENGINE_PROPERTY = "dualsub.translator";
	public static final String ENGINE_ENV = "DUALSUB_TRANSLATOR";
	private static final int BATCH = 32;
	/**
	 * Where the engine is downloaded from when DualSub runs from the JAR
	 * alone: the files attached to the latest release of DualSub.
	 */
	public static final String ENGINE_DOWNLOAD = System.getProperty(
			"dualsub.translator.download",
			"https://github.com/bonigarcia/dualsub/releases/latest/download/");

	private static LocalTranslationService instance;

	private final ModelRegistry registry;
	private Path engine;
	private Process process;
	private String processRoute;
	private BufferedWriter toEngine;
	private BufferedReader fromEngine;
	private LongConsumer downloadProgress;

	public static synchronized LocalTranslationService getInstance() {
		if (instance == null) {
			instance = new LocalTranslationService(new ModelRegistry(),
					findEngine());
			Runtime.getRuntime().addShutdownHook(new Thread(() -> {
				synchronized (instance) {
					instance.stop();
				}
			}));
		}
		return instance;
	}

	public LocalTranslationService(ModelRegistry registry, Path engine) {
		this.registry = registry;
		this.engine = engine;
	}

	public ModelRegistry getRegistry() {
		return registry;
	}

	/**
	 * @return true if the engine is installed, or it can be downloaded for
	 *         this system
	 */
	public boolean isAvailable() {
		return engine != null || engineAsset() != null;
	}

	/** @return true if the engine must be downloaded before translating */
	public boolean isEngineMissing() {
		return engine == null;
	}

	/**
	 * Name of the engine for this system in the releases of DualSub (e.g.
	 * dualsub-translator-windows-x64.exe), or null if there is none.
	 */
	public static String engineAsset() {
		String os = System.getProperty("os.name").toLowerCase(Locale.ROOT);
		String arch = System.getProperty("os.arch").toLowerCase(Locale.ROOT);
		boolean x64 = arch.equals("amd64") || arch.equals("x86_64");
		boolean arm64 = arch.equals("aarch64") || arch.equals("arm64");
		if (os.contains("win") && x64) {
			return "dualsub-translator-windows-x64.exe";
		}
		if (os.contains("mac") && arm64) {
			return "dualsub-translator-macos-arm64";
		}
		if (os.contains("linux") && x64) {
			return "dualsub-translator-linux-x64";
		}
		return null;
	}

	private static Path downloadedEngine() {
		boolean windows = System.getProperty("os.name")
				.toLowerCase(Locale.ROOT).contains("win");
		return Paths.get(System.getProperty("user.home"), ".dualsub",
				"translator",
				windows ? "dualsub-translator.exe" : "dualsub-translator");
	}

	/**
	 * Downloads the engine into ~/.dualsub/translator (only when DualSub runs
	 * from the JAR alone; the installers include it).
	 */
	synchronized void downloadEngine(LongConsumer progress) {
		if (engine != null) {
			return;
		}
		String asset = engineAsset();
		if (asset == null) {
			throw new TranslationException(
					"The local translation engine is not available for this system");
		}
		Path target = downloadedEngine();
		Path tmp = target.resolveSibling(target.getFileName() + ".part");
		try {
			Files.createDirectories(target.getParent());
			HttpClient http = HttpClient.newBuilder()
					.followRedirects(HttpClient.Redirect.NORMAL)
					.connectTimeout(Duration.ofSeconds(20)).build();
			log.info("Downloading the translation engine from {}{}",
					ENGINE_DOWNLOAD, asset);
			HttpResponse<InputStream> res = http.send(
					HttpRequest.newBuilder(URI.create(ENGINE_DOWNLOAD + asset))
							.timeout(Duration.ofMinutes(10)).build(),
					HttpResponse.BodyHandlers.ofInputStream());
			if (res.statusCode() != 200) {
				res.body().close();
				throw new IOException("HTTP " + res.statusCode() + " "
						+ ENGINE_DOWNLOAD + asset);
			}
			try (InputStream in = new ModelRegistry.CountingStream(res.body(),
					progress)) {
				Files.copy(in, tmp, StandardCopyOption.REPLACE_EXISTING);
			}
			if (!tmp.toFile().setExecutable(true)) {
				log.debug("Cannot set {} as executable", tmp);
			}
			Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
			engine = target;
		} catch (InterruptedIOException e) {
			throw new TranslationCanceled();
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new TranslationCanceled();
		} catch (IOException e) {
			throw new TranslationException(
					"The local translation engine could not be downloaded: "
							+ e.getMessage(),
					e);
		} finally {
			try {
				Files.deleteIfExists(tmp);
			} catch (IOException e) {
				log.debug("Cannot delete {}", tmp, e);
			}
		}
	}

	/** Receives the bytes downloaded while the models are downloaded. */
	public void setDownloadProgress(LongConsumer downloadProgress) {
		this.downloadProgress = downloadProgress;
	}

	/**
	 * Finds the engine: system property dualsub.translator, environment
	 * variable DUALSUB_TRANSLATOR, or the folder "translator" next to the JAR
	 * of DualSub (where the installers put it).
	 */
	public static Path findEngine() {
		String exe = System.getProperty("os.name").toLowerCase(Locale.ROOT)
				.contains("win") ? "dualsub-translator.exe"
						: "dualsub-translator";
		List<Path> candidates = new ArrayList<>();
		String property = System.getProperty(ENGINE_PROPERTY);
		if (property != null && !property.isBlank()) {
			candidates.add(Paths.get(property));
		}
		String env = System.getenv(ENGINE_ENV);
		if (env != null && !env.isBlank()) {
			candidates.add(Paths.get(env));
		}
		try {
			Path jar = Paths.get(LocalTranslationService.class
					.getProtectionDomain().getCodeSource().getLocation()
					.toURI());
			Path base = Files.isDirectory(jar) ? jar : jar.getParent();
			if (base != null) {
				candidates.add(base.resolve("translator").resolve(exe));
			}
		} catch (URISyntaxException | RuntimeException e) {
			log.debug("Location of DualSub not found", e);
		}
		candidates.add(downloadedEngine());
		for (Path candidate : candidates) {
			if (Files.isRegularFile(candidate)) {
				File file = candidate.toFile();
				if (!file.canExecute() && !file.setExecutable(true)) {
					log.warn("{} is not executable", candidate);
					continue;
				}
				log.debug("Translation engine: {}", candidate);
				return candidate;
			}
		}
		log.info("Local translation engine not found (looked in {})",
				candidates);
		return null;
	}

	@Override
	public int getMaxBatch() {
		return BATCH;
	}

	@Override
	public synchronized List<String> translate(List<String> texts,
			String languageFrom, String languageTo) {
		if (engine == null) {
			downloadEngine(downloadProgress);
		}
		List<Model> route = registry.route(languageFrom, languageTo);
		if (route.isEmpty()) {
			throw new TranslationException("There is no translation model from "
					+ languageFrom + " to " + languageTo);
		}
		List<Path> configs = registry.download(route, downloadProgress);
		String key = configs.toString();
		try {
			if (process == null || !process.isAlive()
					|| !key.equals(processRoute)) {
				start(configs, key);
			}
			for (String text : texts) {
				String line = text.replace('\r', ' ').replace('\n', ' ')
						.trim();
				toEngine.write(line.isEmpty() ? "." : line);
				toEngine.write('\n');
			}
			toEngine.write('\n');
			toEngine.flush();
			List<String> out = new ArrayList<>();
			while (true) {
				String line = readLine();
				if (line.isEmpty()) {
					break;
				}
				out.add(line);
			}
			for (int i = 0; i < out.size() && i < texts.size(); i++) {
				if (texts.get(i).trim().isEmpty()) {
					out.set(i, "");
				}
			}
			return out;
		} catch (TranslationCanceled e) {
			stop();
			throw e;
		} catch (IOException e) {
			stop();
			throw new TranslationException(
					"The local translation engine failed: " + e.getMessage(),
					e);
		}
	}

	private void start(List<Path> configs, String key) throws IOException {
		stop();
		List<String> command = new ArrayList<>();
		command.add(engine.toString());
		command.add("--threads");
		command.add(String.valueOf(Math.max(1,
				Math.min(4, Runtime.getRuntime().availableProcessors() - 1))));
		configs.forEach(c -> command.add(c.toString()));
		log.debug("Starting {}", command);
		ProcessBuilder builder = new ProcessBuilder(command);
		builder.redirectError(ProcessBuilder.Redirect.DISCARD);
		process = builder.start();
		processRoute = key;
		toEngine = new BufferedWriter(new OutputStreamWriter(
				process.getOutputStream(), StandardCharsets.UTF_8));
		fromEngine = new BufferedReader(new InputStreamReader(
				process.getInputStream(), StandardCharsets.UTF_8));
		String ready = readLine();
		if (!"ready".equals(ready)) {
			throw new IOException("unexpected answer " + ready);
		}
	}

	/** Reads a line of the engine, stopping it if the thread is interrupted. */
	private String readLine() throws IOException {
		while (!fromEngine.ready()) {
			if (Thread.currentThread().isInterrupted()) {
				throw new TranslationCanceled();
			}
			if (!process.isAlive() && !fromEngine.ready()) {
				throw new IOException("exit code " + process.exitValue());
			}
			try {
				Thread.sleep(5);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new TranslationCanceled();
			}
		}
		String line = fromEngine.readLine();
		if (line == null) {
			throw new IOException("the engine closed its output");
		}
		return line;
	}

	/** Stops the engine (it is started again when needed). */
	public synchronized void stop() {
		if (process != null) {
			process.destroy();
			process = null;
			processRoute = null;
		}
	}

}
