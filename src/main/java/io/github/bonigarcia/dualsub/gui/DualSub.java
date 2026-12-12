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
package io.github.bonigarcia.dualsub.gui;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.event.ActionListener;
import java.awt.event.KeyEvent;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.TreeMap;
import java.util.concurrent.ExecutionException;
import java.util.prefs.Preferences;

import javax.swing.ButtonGroup;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JEditorPane;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.JScrollPane;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.UIManager;
import javax.swing.filechooser.FileNameExtensionFilter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.FlatLightLaf;

import io.github.bonigarcia.dualsub.srt.DualSrt;
import io.github.bonigarcia.dualsub.srt.Entry;
import io.github.bonigarcia.dualsub.srt.MergeOptions;
import io.github.bonigarcia.dualsub.srt.Merger;
import io.github.bonigarcia.dualsub.srt.Srt;
import io.github.bonigarcia.dualsub.srt.Synchronizer;
import io.github.bonigarcia.dualsub.translate.TranslationCanceled;
import io.github.bonigarcia.dualsub.translate.TranslationException;
import io.github.bonigarcia.dualsub.translate.TranslationProvider;
import io.github.bonigarcia.dualsub.translate.local.LocalTranslationService;
import io.github.bonigarcia.dualsub.translate.local.ModelRegistry;
import io.github.bonigarcia.dualsub.translate.TranslationService;
import io.github.bonigarcia.dualsub.translate.Translator;
import io.github.bonigarcia.dualsub.util.I18N;
import net.miginfocom.layout.PlatformDefaults;
import net.miginfocom.swing.MigLayout;

/**
 * Main window of DualSub: the two input subtitles at the top, the preview of
 * the merged subtitle on the left, and the options on the right (the same
 * layout as DualSub online). The preview is updated every time an input or
 * an option changes.
 *
 * @author Boni Garcia (boni.gg@gmail.com)
 * @since 1.0.0
 */
public class DualSub {

	private static final Logger log = LoggerFactory.getLogger(DualSub.class);

	public static final String THEME_PREFERENCE = "theme";
	public static final String THEME_LIGHT = "light";
	public static final String THEME_DARK = "dark";
	public static final String LOCALE_PREFERENCE = "locale";

	private static final String LAST_FOLDER = "lastFolder";
	private static final String ONLINE_URL = "https://bonigarcia.dev/dualsub/online/";
	/** Approximate size of the translation engine, when it is downloaded. */
	private static final long ENGINE_SIZE = 11_000_000;
	private static final String ISSUES_URL = "https://github.com/bonigarcia/dualsub/issues";

	private final Preferences preferences = Preferences
			.userNodeForPackage(DualSub.class);
	private final Properties properties = new Properties();

	private JFrame frame;
	private final SubtitleSlot[] slots = new SubtitleSlot[2];
	private PreviewPanel preview;
	private OptionsPanel options;
	private Timer refreshTimer;

	public DualSub() throws IOException {
		this(null);
	}

	/**
	 * @param previous
	 *            window to replace (e.g. after changing the language), whose
	 *            files are loaded again; null for none
	 */
	private DualSub(DualSub previous) throws IOException {
		setupLookAndFeel(isDarkTheme(preferences));
		Splash splash = previous == null
				? new Splash(ClassLoader.getSystemResource("img/splash.png"))
				: null;
		loadProperties();
		I18N.setLanguage(preferences.get(LOCALE_PREFERENCE,
				properties.getProperty("locale")));
		initialize();
		if (previous != null) {
			frame.setBounds(previous.frame.getBounds());
			for (int i = 0; i < 2; i++) {
				SubtitleSlot old = previous.slots[i];
				if (old.getFile() != null) {
					slots[i].load(old.getFile());
				}
			}
			previous.frame.dispose();
		}
		if (splash != null) {
			splash.close(frame);
		} else {
			frame.setVisible(true);
			frame.toFront();
		}
	}

	static boolean isDarkTheme(Preferences preferences) {
		return THEME_DARK.equals(preferences.get(THEME_PREFERENCE, THEME_LIGHT));
	}

	private static void setupLookAndFeel(boolean dark) {
		try {
			if (dark) {
				FlatDarkLaf.setup();
			} else {
				FlatLightLaf.setup();
			}
			// HTML labels do not support baseline alignment
			PlatformDefaults.setDefaultRowAlignmentBaseline(false);
			UIManager.put("TitlePane.unifiedBackground", true);
			UIManager.put("Component.arc", 8);
			UIManager.put("Button.arc", 8);
			UIManager.put("TextComponent.arc", 8);
			UIManager.put("Component.accentColor", new Color(0x1a73e8));
		} catch (Exception e) {
			log.warn(e.getMessage());
		}
	}

	private void loadProperties() throws IOException {
		try (InputStream inputStream = Thread.currentThread()
				.getContextClassLoader()
				.getResourceAsStream("dualsub.properties");
				Reader reader = new InputStreamReader(inputStream,
						StandardCharsets.ISO_8859_1)) {
			properties.load(reader);
		}
	}

	// ------------------------------------------------------------- window

	private void initialize() {
		frame = new JFrame(I18N.getText("Window.name.text"));
		frame.setIconImage(
				new ImageIcon(ClassLoader.getSystemResource("img/dualsub.png"))
						.getImage());
		frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
		Alert.setFrame(frame);

		refreshTimer = new Timer(150, e -> refresh());
		refreshTimer.setRepeats(false);

		slots[0] = new SubtitleSlot(this, 0);
		slots[1] = new SubtitleSlot(this, 1);
		loadTranslationLanguages();
		preview = new PreviewPanel(this::save, this::showHelp);
		options = new OptionsPanel(preferences, this::scheduleRefresh);
		options.getEstimateButton().addActionListener(e -> estimate());

		JButton swap = Ui.round("\u21C4", I18N.getText("ui.swap"));
		swap.addActionListener(e -> swap());

		JPanel inputs = new JPanel(new MigLayout("insets 0, fill",
				"[grow,fill,sg slot]10[]10[grow,fill,sg slot]", "[fill]"));
		inputs.setOpaque(false);
		inputs.add(slots[0]);
		inputs.add(swap, "aligny center, w 36!, h 36!");
		inputs.add(slots[1]);

		JScrollPane optionsScroll = new JScrollPane(options,
				JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
				JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
		optionsScroll.setBorder(null);
		optionsScroll.setOpaque(false);
		optionsScroll.getViewport().setOpaque(false);
		optionsScroll.getVerticalScrollBar().setUnitIncrement(16);

		JPanel content = new JPanel(new MigLayout("insets 14, fill, gap 12",
				"[grow,fill][370!]", "[][grow,fill]"));
		content.add(inputs, "span 2, growx, wrap");
		content.add(preview, "grow");
		content.add(optionsScroll, "grow");
		frame.setContentPane(content);
		frame.setJMenuBar(menu());

		frame.pack();
		Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment()
				.getMaximumWindowBounds();
		Dimension size = new Dimension(Math.min(1220, screen.width - 40),
				Math.min(900, screen.height - 40));
		frame.setMinimumSize(new Dimension(Math.min(900, size.width),
				Math.min(620, size.height)));
		frame.setSize(size);
		frame.setLocationRelativeTo(null);
		inputChanged();
	}

	private JMenuBar menu() {
		JMenuBar bar = new JMenuBar();
		int shortcut = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();

		JMenu file = new JMenu(I18N.getText("ui.menuFile"));
		file.add(item("ui.open1", KeyStroke.getKeyStroke(KeyEvent.VK_1,
				shortcut), e -> chooseFile(0)));
		file.add(item("ui.open2", KeyStroke.getKeyStroke(KeyEvent.VK_2,
				shortcut), e -> chooseFile(1)));
		file.add(item("ui.swap", null, e -> swap()));
		file.addSeparator();
		file.add(item("ui.saveMenu",
				KeyStroke.getKeyStroke(KeyEvent.VK_S, shortcut), e -> save()));
		file.addSeparator();
		file.add(item("ui.exit", KeyStroke.getKeyStroke(KeyEvent.VK_Q,
				shortcut), e -> frame.dispose()));
		bar.add(file);

		JMenu settings = new JMenu(I18N.getText("ui.menuSettings"));
		JMenu language = new JMenu(I18N.getText("ui.lang"));
		ButtonGroup languages = new ButtonGroup();
		for (String lang : I18N.LANGUAGES) {
			Locale locale = new Locale(lang);
			String name = locale.getDisplayLanguage(locale);
			JRadioButtonMenuItem item = new JRadioButtonMenuItem(
					Character.toUpperCase(name.charAt(0)) + name.substring(1));
			item.setSelected(lang.equals(I18N.getLocale().getLanguage()));
			item.addActionListener(e -> changeLanguage(lang));
			languages.add(item);
			language.add(item);
		}
		settings.add(language);
		JMenu theme = new JMenu(I18N.getText("ui.theme"));
		ButtonGroup themes = new ButtonGroup();
		for (String t : new String[] { THEME_LIGHT, THEME_DARK }) {
			JRadioButtonMenuItem item = new JRadioButtonMenuItem(
					I18N.getText(t.equals(THEME_DARK) ? "ui.themeDark"
							: "ui.themeLight"));
			item.setSelected(t.equals(THEME_DARK) == isDarkTheme(preferences));
			item.addActionListener(e -> changeTheme(t));
			themes.add(item);
			theme.add(item);
		}
		settings.add(theme);
		settings.addSeparator();
		settings.add(item("ui.translationService", null, e -> {
			if (new TranslationDialog(frame, preferences).showDialog()) {
				loadTranslationLanguages();
			}
		}));
		bar.add(settings);

		JMenu help = new JMenu(I18N.getText("ui.menuHelp"));
		help.add(item("ui.help", KeyStroke.getKeyStroke(KeyEvent.VK_F1, 0),
				e -> showHelp()));
		help.add(item("ui.online", null, e -> UrlOpener.open(ONLINE_URL)));
		help.add(item("ui.report", null, e -> UrlOpener.open(ISSUES_URL)));
		help.addSeparator();
		help.add(item("ui.about", null,
				e -> AboutDialog.show(frame)));
		bar.add(help);
		return bar;
	}

	private static JMenuItem item(String key, KeyStroke accelerator,
			ActionListener action) {
		JMenuItem item = new JMenuItem(I18N.getText(key));
		if (accelerator != null) {
			item.setAccelerator(accelerator);
		}
		item.addActionListener(action);
		return item;
	}

	private void changeLanguage(String lang) {
		if (lang.equals(I18N.getLocale().getLanguage())) {
			return;
		}
		preferences.put(LOCALE_PREFERENCE, lang);
		try {
			new DualSub(this);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private void changeTheme(String theme) {
		preferences.put(THEME_PREFERENCE, theme);
		setupLookAndFeel(THEME_DARK.equals(theme));
		FlatLaf.updateUI();
		preview.repaint();
	}

	// ------------------------------------------------------------- inputs

	SubtitleSlot getSlot(int index) {
		return slots[index];
	}

	Properties getProperties() {
		return properties;
	}

	Preferences getPreferences() {
		return preferences;
	}

	public JFrame getFrame() {
		return frame;
	}

	public Color getBackground() {
		return UIManager.getColor("Panel.background");
	}

	void chooseFile(int index) {
		JFileChooser chooser = new JFileChooser(
				preferences.get(LAST_FOLDER, System.getProperty("user.home")));
		chooser.setDialogTitle(
				I18N.getText(index == 0 ? "ui.open1" : "ui.open2"));
		chooser.setFileFilter(new FileNameExtensionFilter(
				I18N.getText("ui.formats"), "srt", "vtt", "ass", "ssa", "sub",
				"txt", "mkv", "mks", "webm"));
		chooser.setMultiSelectionEnabled(true);
		if (chooser.showOpenDialog(frame) == JFileChooser.APPROVE_OPTION) {
			dropped(index, java.util.Arrays.asList(chooser.getSelectedFiles()));
		}
	}

	/**
	 * Loads the given files: the first one in the given card, and the second
	 * one (if any) in the other card if it is empty.
	 */
	void dropped(int index, List<File> files) {
		if (files.isEmpty()) {
			return;
		}
		File first = files.get(0);
		if (first.getParentFile() != null) {
			preferences.put(LAST_FOLDER, first.getParentFile().getPath());
		}
		slots[index].load(first);
		if (files.size() > 1 && slots[1 - index].isEmpty()) {
			slots[1 - index].load(files.get(1));
		}
		preview.resetFileName();
		inputChanged();
	}

	/** Called when an input subtitle changes. */
	void inputChanged() {
		for (int i = 0; i < 2; i++) {
			SubtitleSlot other = slots[1 - i];
			slots[i].setTranslatable(other.getSrt() != null,
					other.getLanguage());
		}
		options.setEstimateEnabled(
				slots[0].getSrt() != null && slots[1].getSrt() != null);
		scheduleRefresh();
	}

	void scheduleRefresh() {
		refreshTimer.restart();
	}

	// ------------------------------------------------------------- merge

	/**
	 * Merges the current subtitles with the current options.
	 *
	 * @return the merged subtitle, or null if there are no subtitles
	 */
	private DualSrt merge() {
		Srt top = slots[0].getSrt();
		Srt bottom = slots[1].getSrt();
		if (top == null && bottom == null) {
			return null;
		}
		boolean translate = slots[0].isTranslation()
				|| slots[1].isTranslation();
		MergeOptions mergeOptions = options.toMergeOptions(properties,
				translate, top != null && bottom != null);
		Merger merger = new Merger(".", mergeOptions);
		return merger.mergeSubs(shift(top, options.getDelayTop()),
				shift(bottom, options.getDelayBottom()));
	}

	private static Srt shift(Srt srt, long millis) {
		if (srt == null) {
			return new Srt(null, new TreeMap<String, Entry>(), "UTF-8");
		}
		return srt.shift(millis);
	}

	private void refresh() {
		ScreenView screen = preview.getScreen();
		screen.setStyle(options.getMode(), options.getTopColor(),
				options.getBottomColor(), options.isKeepPosition(),
				options.getSeparator(), options.getFontFamily(),
				options.getFontSize(), options.getPlayerWidth());
		DualSrt merged;
		try {
			merged = merge();
		} catch (RuntimeException e) {
			log.warn("Error merging the subtitles", e);
			merged = null;
		}
		if (merged == null) {
			preview.setCues(java.util.Collections.<DualSrt.Cue> emptyList(),
					null);
			preview.proposeFileName("", "");
			return;
		}
		List<DualSrt.Cue> cues = merged.getCues();
		String stats;
		if (slots[0].getSrt() != null && slots[1].getSrt() != null) {
			stats = I18N.getText("ui.stats", cues.size(),
					Math.round(merged.getBilingualRatio() * 100));
		} else {
			stats = I18N.getText("ui.cues", cues.size());
		}
		preview.setCues(cues, stats);
		preview.proposeFileName(proposedName(), options.getFormat()
				.extension());
	}

	private String proposedName() {
		String a = slots[0].getDisplayName();
		String b = slots[1].getDisplayName();
		if (a == null) {
			a = b;
		}
		if (b == null) {
			b = a;
		}
		String name = Merger.compareNames(a, b);
		name = name.substring(0, name.lastIndexOf('.'));
		// Never the name of an input file
		for (SubtitleSlot slot : slots) {
			File file = slot.getFile();
			if (file != null && file.getName().equalsIgnoreCase(
					name + options.getFormat().extension())) {
				name += " " + I18N.getText("Merger.merged.text");
			}
		}
		return name + options.getFormat().extension();
	}

	private void save() {
		DualSrt merged = merge();
		if (merged == null) {
			return;
		}
		File folder = null;
		for (SubtitleSlot slot : slots) {
			if (folder == null && slot.getFile() != null) {
				folder = slot.getFile().getAbsoluteFile().getParentFile();
			}
		}
		if (folder == null) {
			folder = new File(preferences.get(LAST_FOLDER,
					System.getProperty("user.home")));
		}
		String name = preview.getFileName();
		if (name.isEmpty()) {
			name = proposedName();
		}
		JFileChooser chooser = new JFileChooser(folder);
		chooser.setDialogTitle(I18N.getText("ui.saveMenu"));
		chooser.setSelectedFile(new File(folder, name));
		if (chooser.showSaveDialog(frame) != JFileChooser.APPROVE_OPTION) {
			return;
		}
		File target = chooser.getSelectedFile();
		if (target.exists() && JOptionPane.showConfirmDialog(frame,
				I18N.getText("ui.overwrite", target.getName()),
				I18N.getText("Window.name.text"),
				JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
			return;
		}
		try {
			merged.write(target.getAbsolutePath());
			preview.setStatus(I18N.getText("ui.saved", target.getPath()));
			log.info("Merged subtitle saved in {}", target);
		} catch (IOException | RuntimeException e) {
			log.warn("Error saving {}", target, e);
			Alert.error(I18N.getText("ui.saveError", e.getMessage()));
		}
	}

	private void estimate() {
		Srt top = slots[0].getSrt();
		Srt bottom = slots[1].getSrt();
		if (top == null || bottom == null) {
			return;
		}
		long offset = Synchronizer.estimateOffset(
				top.shift(options.getDelayTop()).getSubtitles(),
				bottom.getSubtitles());
		options.setDelayBottom(offset, I18N.getText("ui.estimated", offset));
		scheduleRefresh();
	}

	private void swap() {
		SubtitleSlot.swap(slots[0], slots[1]);
		options.swap();
		preview.resetFileName();
		inputChanged();
	}

	// ------------------------------------------------------------- translation

	/**
	 * Translates the subtitle of the other card and puts the translation in
	 * the given card.
	 */
	private volatile List<String> localLanguages;

	/**
	 * Languages offered to translate: those with models of Firefox
	 * Translations (local translation, read in background) or the list of
	 * the properties (online services).
	 */
	List<String> getTranslationLanguages() {
		if (Translator.getProvider(preferences) == TranslationProvider.LOCAL
				&& localLanguages != null) {
			return localLanguages;
		}
		return Arrays.asList(
				properties.getProperty("languages").split(","));
	}

	private void loadTranslationLanguages() {
		if (Translator.getProvider(preferences) != TranslationProvider.LOCAL
				|| localLanguages != null) {
			refillLanguages();
			return;
		}
		Thread thread = new Thread(() -> {
			try {
				localLanguages = LocalTranslationService.getInstance()
						.getRegistry().getLanguages();
				SwingUtilities.invokeLater(this::refillLanguages);
			} catch (RuntimeException e) {
				log.warn("Languages of the local translation not available: {}",
						e.getMessage());
			}
		}, "translation-languages");
		thread.setDaemon(true);
		thread.start();
	}

	private void refillLanguages() {
		for (SubtitleSlot slot : slots) {
			slot.fillLanguages();
		}
	}

	void translate(int index, String from, String to) {
		if (!Translator.isConfigured(preferences)
				&& !new TranslationDialog(frame, preferences).showDialog()) {
			return;
		}
		if (!Translator.isConfigured(preferences)) {
			return;
		}
		boolean local = Translator
				.getProvider(preferences) == TranslationProvider.LOCAL;
		if (local && !LocalTranslationService.getInstance().isAvailable()) {
			Alert.error(I18N.getText("ui.localNotInstalled"));
			new TranslationDialog(frame, preferences).showDialog();
			return;
		}
		preferences.put("langFrom", from);
		preferences.put("langTo", to);
		SubtitleSlot source = slots[1 - index];
		SubtitleSlot target = slots[index];
		Srt srt = source.getSrt();
		if (srt == null) {
			return;
		}
		String sourceName = source.getDisplayName();
		TranslationService service = Translator.createService(preferences);
		int maxBatch = Integer
				.parseInt(properties.getProperty("maxTranslationBatch"));
		SwingWorker<Srt, Object[]> job = new SwingWorker<Srt, Object[]>() {
			@Override
			protected Srt doInBackground() {
				if (local) {
					LocalTranslationService engine = (LocalTranslationService) service;
					List<ModelRegistry.Model> route = engine.getRegistry()
							.route(from, to);
					if (route.isEmpty()) {
						throw new TranslationException(I18N.getText(
								"ui.noModel", Languages.name(from),
								Languages.name(to)));
					}
					long total = engine.getRegistry().downloadSize(route)
							+ (engine.isEngineMissing() ? ENGINE_SIZE : 0);
					long[] done = { 0 };
					int[] last = { -1 };
					engine.setDownloadProgress(n -> {
						done[0] += n;
						int p = (int) Math.min(99, done[0] * 100 / total);
						if (p != last[0]) {
							last[0] = p;
							publish(new Object[] { I18N.getText(
									"ui.downloadingModel", p), p });
						}
					});
					if (total > 0) {
						publish(new Object[] {
								I18N.getText("ui.downloadingModel", 0), 0 });
					}
				}
				return Srt.translate(srt, from, to, service, maxBatch,
						(n, total) -> {
							int p = total == 0 ? 0 : n * 100 / total;
							publish(new Object[] {
									I18N.getText("ui.translatingP", p), p });
						});
			}

			@Override
			protected void process(List<Object[]> chunks) {
				Object[] last = chunks.get(chunks.size() - 1);
				target.translationProgress((String) last[0],
						(Integer) last[1]);
			}

			@Override
			protected void done() {
				if (isCancelled()) {
					return;
				}
				try {
					target.translated(get(), translatedName(sourceName, to),
							to);
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				} catch (ExecutionException e) {
					Throwable cause = e.getCause();
					log.warn("Error translating", cause);
					target.translationFailed(cause instanceof TranslationCanceled
							? I18N.getText("ui.translationCanceled")
							: I18N.getText("ui.translationError",
									String.valueOf(cause.getMessage())));
				}
				preview.resetFileName();
				inputChanged();
			}
		};
		target.translating(sourceName, job);
		inputChanged();
		job.execute();
	}

	/**
	 * Name of a translation: "Movie (English).srt" gives "Movie
	 * (Spanish).srt", "movie.en.srt" gives "movie.es.srt".
	 */
	static String translatedName(String sourceName, String language) {
		String name = sourceName == null ? "" : sourceName;
		int dot = name.lastIndexOf('.');
		if (dot > 0 && name.length() - dot <= 5) {
			name = name.substring(0, dot);
		}
		String two = Languages.twoLetters(language);
		java.util.regex.Matcher marker = java.util.regex.Pattern
				.compile("^(.*?)\\s*[(\\[]\\s*([^()\\[\\]]+?)\\s*[)\\]]$")
				.matcher(name);
		if (marker.matches() && isLanguageName(marker.group(2))) {
			String english = Locale.forLanguageTag(two == null ? language : two)
					.getDisplayLanguage(Locale.ENGLISH);
			return marker.group(1) + " (" + english + ").srt";
		}
		java.util.regex.Matcher code = java.util.regex.Pattern
				.compile("^(.*)[._-]([a-zA-Z]{2,3})$").matcher(name);
		if (code.matches() && Languages.twoLetters(code.group(2)) != null
				&& isLanguageName(Locale.forLanguageTag(
						Languages.twoLetters(code.group(2)))
						.getDisplayLanguage(Locale.ENGLISH))) {
			return code.group(1) + "." + language + ".srt";
		}
		return name + "." + language + ".srt";
	}

	private static boolean isLanguageName(String text) {
		String t = text.trim().toLowerCase(Locale.ROOT);
		if (t.isEmpty()) {
			return false;
		}
		for (String code : Locale.getISOLanguages()) {
			Locale l = Locale.forLanguageTag(code);
			if (t.equals(l.getDisplayLanguage(Locale.ENGLISH)
					.toLowerCase(Locale.ROOT))
					|| t.equals(l.getDisplayLanguage(l).toLowerCase(Locale.ROOT))
					|| t.equals(l.getDisplayLanguage(new Locale("es"))
							.toLowerCase(Locale.ROOT))) {
				return true;
			}
		}
		return t.equals("latino") || t.equals("castellano");
	}

	// ------------------------------------------------------------- help

	private void showHelp() {
		JEditorPane text = new JEditorPane("text/html",
				"<html><body style='width:420'>" + I18N.getText("ui.helpText")
						+ "</body></html>");
		text.setEditable(false);
		text.setOpaque(false);
		text.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES,
				Boolean.TRUE);
		JOptionPane.showMessageDialog(frame, text, I18N.getText("ui.help"),
				JOptionPane.INFORMATION_MESSAGE);
	}

	/**
	 * Launch the application.
	 */
	public static void main(String[] args) {
		SwingUtilities.invokeLater(() -> {
			try {
				new DualSub();
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		});
	}

}
