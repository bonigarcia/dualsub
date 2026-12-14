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
package io.github.bonigarcia.dualsub.cli;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.concurrent.Callable;

import io.github.bonigarcia.dualsub.mkv.MkvParser;
import io.github.bonigarcia.dualsub.mkv.MkvSubtitleFile;
import io.github.bonigarcia.dualsub.mkv.MkvTrack;
import io.github.bonigarcia.dualsub.mkv.MkvTrackSelector;
import io.github.bonigarcia.dualsub.srt.DesyncMode;
import io.github.bonigarcia.dualsub.srt.DualSrt;
import io.github.bonigarcia.dualsub.srt.MergeOptions;
import io.github.bonigarcia.dualsub.srt.OutputFormat;
import io.github.bonigarcia.dualsub.srt.Merger;
import io.github.bonigarcia.dualsub.srt.Srt;
import io.github.bonigarcia.dualsub.srt.TextMeasurer;
import io.github.bonigarcia.dualsub.translate.DeepLService;
import io.github.bonigarcia.dualsub.translate.LibreTranslateService;
import io.github.bonigarcia.dualsub.translate.TranslationProvider;
import io.github.bonigarcia.dualsub.translate.TranslationService;
import io.github.bonigarcia.dualsub.translate.local.LocalTranslationService;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.IVersionProvider;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

/**
 * Command line interface of DualSub. It is used when DualSub is started with
 * arguments, e.g.:
 *
 * <pre>
 * java -jar dualsub.jar movie.en.srt movie.es.srt
 * java -jar dualsub.jar --translate en:es movie.en.srt
 * java -jar dualsub.jar --list-tracks movie.mkv
 * </pre>
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
@Command(name = "dualsub", mixinStandardHelpOptions = true, sortOptions = false, versionProvider = DualSubCli.Version.class, usageHelpWidth = 100, description = {
		"Merges two subtitles (SRT, WebVTT, ASS, or tracks of MKV videos) into a single file (SRT, WebVTT or ASS), "
				+ "so both are shown at the same time. "
				+ "Without arguments, DualSub opens its graphical interface.",
		"" }, footer = { "",
				"Examples:",
				"  dualsub movie.en.srt movie.es.srt",
				"  dualsub --layout vertical --sync max -o out.srt movie.en.vtt movie.es.vtt",
				"  dualsub --layout screen -o movie.ass movie.en.srt movie.es.srt",
				"  dualsub --top-track 3 --bottom-track 4 movie.mkv movie.mkv",
				"  dualsub --translate en:es --provider deepl --key <key> movie.en.srt" })
public class DualSubCli implements Callable<Integer> {

	@Parameters(index = "0", paramLabel = "TOP", description = "Subtitle shown at the top (or left in vertical layout): .srt, .vtt, .ass, or .mkv")
	File left;

	@Parameters(index = "1", arity = "0..1", paramLabel = "BOTTOM", description = "Subtitle shown at the bottom (or right). It can be omitted when translating")
	File right;

	@Option(names = { "-o",
			"--output" }, paramLabel = "PATH", description = "Output file (.srt, .vtt or .ass) or folder. By default, the folder of the TOP subtitle with a name built from the input names")
	File output;

	@Option(names = "--top-track", paramLabel = "N", description = "Track number of the TOP subtitle when it is a MKV video (see --list-tracks)")
	Long leftTrack;

	@Option(names = "--bottom-track", paramLabel = "N", description = "Track number of the BOTTOM subtitle when it is a MKV video")
	Long rightTrack;

	@Option(names = "--list-tracks", description = "Lists the subtitle tracks of the given MKV videos and exits")
	boolean listTracks;

	@Option(names = "--format", paramLabel = "FORMAT", description = "Format of the output: srt, vtt, or ass (default: the extension of --output, or srt)")
	String format;

	@Option(names = "--charset", paramLabel = "NAME", defaultValue = DualSrt.UTF8_BOM, description = "Charset of the output, only for SRT: UTF-8-BOM (UTF-8 with byte order mark, recognized by TVs), UTF-8, or any other Java charset (default: ${DEFAULT-VALUE})")
	String charset;

	@Option(names = "--layout", paramLabel = "MODE", defaultValue = "horizontal", description = "horizontal (one subtitle above the other), vertical (side by side), or screen (top and bottom of the screen, ASS only). Default: ${DEFAULT-VALUE}")
	String layout;

	@Option(names = "--keep-lines", description = "In horizontal layout, keeps the original lines of each subtitle instead of joining them in a single line")
	boolean keepLines;

	@Option(names = "--keep-position", description = "In horizontal layout, keeps each language in its place when the other one is missing")
	boolean keepPosition;

	@Option(names = "--no-credit", description = "Do not add a final subtitle with a credit to DualSub")
	boolean noCredit;

	@Option(names = "--width", paramLabel = "PX", defaultValue = "720", description = "Width of the player screen in pixels, used in vertical layout (default: ${DEFAULT-VALUE})")
	int width;

	@Option(names = "--font", paramLabel = "NAME", defaultValue = "Arial", description = "Font of the player, used in vertical layout and with --embed-font (default: ${DEFAULT-VALUE})")
	String font;

	@Option(names = "--size", paramLabel = "PT", defaultValue = "25", description = "Font size of the player (default: ${DEFAULT-VALUE})")
	int size;

	@Option(names = "--bottom-size", paramLabel = "PT", description = "Font size of the BOTTOM subtitle with --embed-font in horizontal layout (default: --size)")
	Integer bottomSize;

	@Option(names = "--embed-font", description = "Writes the font and sizes in the output with <font> tags")
	boolean embedFont;

	@Option(names = "--hard-space", description = "Pads with hard spaces (for VLC 2.x) instead of spaces in vertical layout")
	boolean hardSpace;

	@Option(names = "--separator", paramLabel = "TEXT", description = "Separator between subtitles (one character in vertical layout)")
	String separator;

	@Option(names = "--top-color", paramLabel = "#RRGGBB", description = "Color of the TOP subtitle")
	String leftColor;

	@Option(names = "--bottom-color", paramLabel = "#RRGGBB", description = "Color of the BOTTOM subtitle")
	String rightColor;

	@Option(names = "--sync", paramLabel = "MODE", defaultValue = "auto", description = "Timing when the subtitles start or end at slightly different times: auto, top, bottom, max, or min (default: ${DEFAULT-VALUE})")
	String sync;

	@Option(names = "--persistence", paramLabel = "SECONDS", defaultValue = "1", description = "Extends the duration of each subtitle up to these seconds, when there is a gap (0 = disabled, default: ${DEFAULT-VALUE})")
	int persistence;

	@Option(names = "--no-progressive", description = "Do not extend the subtitles progressively")
	boolean noProgressive;

	@Option(names = "--top-delay", paramLabel = "SECONDS", defaultValue = "0", description = "Delays (positive) or advances (negative) the TOP subtitle, e.g. 1.5")
	double leftDelay;

	@Option(names = "--bottom-delay", paramLabel = "SECONDS", defaultValue = "0", description = "Delays (positive) or advances (negative) the BOTTOM subtitle")
	double rightDelay;

	@Option(names = "--translate", paramLabel = "FROM:TO", description = "Translates the only input subtitle (e.g. en:es) and merges it with the translation")
	String translate;

	@Option(names = "--translation-only", description = "With --translate, writes only the translated subtitle")
	boolean translationOnly;

	@Option(names = "--provider", paramLabel = "NAME", defaultValue = "local", description = "Translation service: local (Firefox Translations, on this computer, no key), deepl or libretranslate (default: ${DEFAULT-VALUE})")
	String provider;

	@Option(names = "--key", paramLabel = "KEY", description = "API key of the translation service. By default, the environment variable DUALSUB_TRANSLATION_KEY")
	String key;

	@Option(names = "--libretranslate-url", paramLabel = "URL", defaultValue = TranslationProvider.LIBRETRANSLATE_DEFAULT_URL, description = "URL of the LibreTranslate server (default: ${DEFAULT-VALUE})")
	String libreTranslateUrl;

	@Option(names = { "-v", "--verbose" }, description = "Shows log messages")
	boolean verbose;

	// For testing (measures with a fixed width per character)
	TextMeasurer measurer;

	/**
	 * Runs the command line and returns the exit code.
	 */
	public static int run(String... args) {
		boolean verbose = false;
		for (String arg : args) {
			verbose |= arg.equals("-v") || arg.equals("--verbose");
		}
		if (!verbose) {
			System.setProperty("org.slf4j.simpleLogger.defaultLogLevel",
					"warn");
		}
		return newCommandLine(new DualSubCli()).execute(args);
	}

	static CommandLine newCommandLine(DualSubCli cli) {
		CommandLine commandLine = new CommandLine(cli);
		commandLine.setCaseInsensitiveEnumValuesAllowed(true);
		commandLine.setExecutionExceptionHandler((ex, cmd, parseResult) -> {
			cmd.getErr().println(cmd.getColorScheme()
					.errorText("Error: " + (ex.getMessage() != null
							? ex.getMessage()
							: ex.toString())));
			return 1;
		});
		return commandLine;
	}

	@Override
	public Integer call() throws Exception {
		PrintWriter out = new CommandLine(this).getOut();
		if (listTracks) {
			listTracks(out, left);
			if (right != null) {
				listTracks(out, right);
			}
			return 0;
		}

		boolean translating = translate != null;
		if (!translating && right == null) {
			throw new IllegalArgumentException(
					"Two subtitles are required (or one with --translate)");
		}
		if (translating && right != null) {
			throw new IllegalArgumentException(
					"Only one subtitle can be translated");
		}

		MergeOptions options = mergeOptions(translating);
		File outputFolder = outputFolder();
		Merger merger = new Merger(outputFolder.getAbsolutePath(), options);

		Srt[] srts = readSubtitles();
		Srt leftSrt = shift(srts[0], leftDelay);
		Srt rightSrt = shift(srts[1], rightDelay);
		if (translating) {
			String[] langs = translate.split(":");
			if (langs.length != 2) {
				throw new IllegalArgumentException(
						"The languages must be given as FROM:TO, e.g. en:es");
			}
			TranslationService service = translationService();
			rightSrt = Srt.translate(leftSrt, langs[0], langs[1], service,
					service.getMaxBatch());
			if (translationOnly) {
				leftSrt.resetSubtitles();
			}
		}

		String fileName = output != null && !output.isDirectory()
				? output.getAbsolutePath()
				: merger.getMergedFileName(leftSrt, rightSrt);
		DualSrt dualSrt = merger.mergeSubs(leftSrt, rightSrt);
		dualSrt.write(fileName);
		out.println(fileName);
		return 0;
	}

	MergeOptions mergeOptions(boolean translating) throws IOException {
		String mode = layout.toLowerCase(Locale.ROOT);
		boolean screen = mode.equals("screen");
		boolean horizontal = screen || parseLayout();
		if (measurer == null) {
			measurer = new HeadlessFontMeasurer(font, size);
		}
		MergeOptions options = new MergeOptions(measurer)
				.properties(defaultProperties()).width(width)
				.paddingSpace(!hardSpace).separator(separator)
				.horizontal(horizontal).colors(leftColor, rightColor)
				.desync(parseSync()).charset(charset)
				.translation(translating, !translationOnly);
		if (persistence > 0) {
			options.extension(persistence * 1000, !noProgressive);
		}
		options.format(parseFormat()).joinLines(!keepLines)
				.keepPosition(keepPosition).signature(!noCredit)
				.playerFont(font, size).screen(screen);
		if (embedFont) {
			options.font(font, size, bottomSize != null ? bottomSize : size);
		}
		return options;
	}

	private boolean parseLayout() {
		switch (layout.toLowerCase(Locale.ROOT)) {
		case "horizontal":
			return true;
		case "vertical":
			return false;
		default:
			throw new IllegalArgumentException("Unknown layout " + layout
					+ " (valid values: horizontal, vertical, screen)");
		}
	}

	private OutputFormat parseFormat() {
		if (format != null) {
			String name = format.toLowerCase(Locale.ROOT);
			if (!name.matches("srt|vtt|ass")) {
				throw new IllegalArgumentException("Unknown format " + format
						+ " (valid values: srt, vtt, ass)");
			}
			return OutputFormat.of(name);
		}
		if (output != null && !output.isDirectory()) {
			return OutputFormat.of(output.getName());
		}
		return OutputFormat.SRT;
	}

	private DesyncMode parseSync() {
		switch (sync.toLowerCase(Locale.ROOT)) {
		case "auto":
			return DesyncMode.AUTO;
		case "top":
		case "left":
			return DesyncMode.LEFT;
		case "bottom":
		case "right":
			return DesyncMode.RIGHT;
		case "max":
			return DesyncMode.MAX;
		case "min":
			return DesyncMode.MIN;
		default:
			throw new IllegalArgumentException("Unknown sync mode " + sync
					+ " (valid values: auto, top, bottom, max, min)");
		}
	}

	private File outputFolder() {
		if (output == null) {
			File parent = left.getAbsoluteFile().getParentFile();
			return parent != null ? parent : new File(".");
		}
		if (output.isDirectory()) {
			return output;
		}
		File parent = output.getAbsoluteFile().getParentFile();
		if (parent == null || !parent.isDirectory()) {
			throw new IllegalArgumentException(
					"The output folder does not exist: " + parent);
		}
		return parent;
	}

	private Srt[] readSubtitles() throws IOException {
		File leftFile = subtitleFile(left, leftTrack, rightTrack, true);
		File rightFile = right == null ? null
				: subtitleFile(right, rightTrack, leftTrack, false);
		return MkvSubtitleFile.readPair(leftFile, rightFile);
	}

	/**
	 * Returns the file to read: the same file for SRT/VTT, or a reference to
	 * a track for MKV (given by the user or preselected by language).
	 */
	private File subtitleFile(File file, Long track, Long otherTrack,
			boolean isLeft) throws IOException {
		if (!file.isFile()) {
			throw new IllegalArgumentException("File not found: " + file);
		}
		if (!MkvParser.isMkv(file)) {
			return file;
		}
		List<MkvTrack> tracks = MkvTrackSelector
				.supported(MkvParser.listSubtitleTracks(file));
		if (tracks.isEmpty()) {
			throw new IllegalArgumentException(
					"No supported subtitle tracks in " + file);
		}
		MkvTrack selected = null;
		if (track != null) {
			for (MkvTrack candidate : tracks) {
				if (candidate.getNumber() == track) {
					selected = candidate;
				}
			}
			if (selected == null) {
				throw new IllegalArgumentException("Track " + track
						+ " is not a supported subtitle track of " + file
						+ " (see --list-tracks)");
			}
		} else {
			MkvTrack[] preselected = MkvTrackSelector.preselect(tracks, null,
					null, true);
			selected = isLeft ? preselected[0] : preselected[1];
			if (selected == null) {
				selected = preselected[0];
			}
		}
		return new MkvSubtitleFile(file, selected);
	}

	private static void listTracks(PrintWriter out, File file)
			throws IOException {
		if (!MkvParser.isMkv(file)) {
			throw new IllegalArgumentException(file + " is not a MKV video");
		}
		out.println(file + ":");
		for (MkvTrack track : MkvParser.listSubtitleTracks(file)) {
			out.println("  " + track.getLabel()
					+ (track.isSupported() ? "" : " (not supported)"));
		}
	}

	private static Srt shift(Srt srt, double seconds) {
		return srt == null ? null : srt.shift(Math.round(seconds * 1000));
	}

	private TranslationService translationService() {
		String apiKey = key != null ? key
				: System.getenv("DUALSUB_TRANSLATION_KEY");
		String name = provider.toLowerCase(Locale.ROOT);
		if (!name.equals("local") && !name.equals("deepl")
				&& !name.equals("libretranslate")) {
			throw new IllegalArgumentException("Unknown provider " + provider
					+ " (valid values: local, deepl, libretranslate)");
		}
		if (name.equals("local")) {
			LocalTranslationService local = LocalTranslationService
					.getInstance();
			if (!local.isAvailable()) {
				throw new IllegalArgumentException(
						"The local translation engine (dualsub-translator) is not installed; set its path with the environment variable "
								+ LocalTranslationService.ENGINE_ENV
								+ " or use --provider deepl or libretranslate");
			}
			return local;
		}
		TranslationProvider translationProvider = TranslationProvider
				.fromName(name);
		if (translationProvider == TranslationProvider.LIBRETRANSLATE) {
			return new LibreTranslateService(libreTranslateUrl,
					apiKey == null ? "" : apiKey);
		}
		if (apiKey == null || apiKey.isEmpty()) {
			throw new IllegalArgumentException(
					"A DeepL API key is required (--key or the environment variable DUALSUB_TRANSLATION_KEY)");
		}
		return new DeepLService(apiKey);
	}

	static Properties defaultProperties() throws IOException {
		Properties properties = new Properties();
		try (InputStream in = DualSubCli.class.getClassLoader()
				.getResourceAsStream("dualsub.properties");
				Reader reader = new InputStreamReader(in,
						StandardCharsets.UTF_8)) {
			properties.load(reader);
		}
		return properties;
	}

	public static class Version implements IVersionProvider {
		@Override
		public String[] getVersion() {
			String version = DualSubCli.class.getPackage()
					.getImplementationVersion();
			return new String[] {
					"DualSub " + (version != null ? version : "(development)") };
		}
	}

}
