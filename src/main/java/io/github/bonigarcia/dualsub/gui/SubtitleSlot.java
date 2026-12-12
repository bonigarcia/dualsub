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

import java.awt.BasicStroke;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.datatransfer.DataFlavor;
import java.io.File;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;

import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.SwingWorker;
import javax.swing.TransferHandler;
import javax.swing.UIManager;
import javax.swing.border.AbstractBorder;
import javax.swing.border.EmptyBorder;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.github.bonigarcia.dualsub.mkv.MkvParser;
import io.github.bonigarcia.dualsub.mkv.MkvSubtitle;
import io.github.bonigarcia.dualsub.mkv.MkvSubtitleFile;
import io.github.bonigarcia.dualsub.mkv.MkvTrack;
import io.github.bonigarcia.dualsub.mkv.MkvTrackSelector;
import io.github.bonigarcia.dualsub.srt.Ass;
import io.github.bonigarcia.dualsub.srt.Srt;
import io.github.bonigarcia.dualsub.srt.Vtt;
import io.github.bonigarcia.dualsub.translate.SubtitleText;
import io.github.bonigarcia.dualsub.util.I18N;
import net.miginfocom.swing.MigLayout;

/**
 * Card with one of the input subtitles: a drop zone when it is empty, and the
 * file (with its encoding, or its track if it is a MKV video) when it is
 * loaded. An empty card can also be filled with the translation of the other
 * subtitle.
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
class SubtitleSlot extends JPanel {

	private static final long serialVersionUID = 1L;

	private static final Logger log = LoggerFactory
			.getLogger(SubtitleSlot.class);

	/** Encodings offered for text subtitles. */
	static final String[] ENCODINGS = { "UTF-8", "UTF-16LE", "UTF-16BE",
			"windows-1252", "ISO-8859-1", "ISO-8859-15", "windows-1250",
			"ISO-8859-2", "windows-1251", "KOI8-R", "ISO-8859-5",
			"windows-1253", "ISO-8859-7", "windows-1254", "ISO-8859-9",
			"windows-1255", "ISO-8859-8", "windows-1256", "ISO-8859-6",
			"windows-1257", "ISO-8859-13", "windows-1258", "windows-874",
			"Shift_JIS", "EUC-JP", "ISO-2022-JP", "GBK", "GB18030", "Big5",
			"EUC-KR" };

	private static final String EMPTY = "empty";
	private static final String LOADED = "loaded";

	private final DualSub app;
	private final int index;

	// State
	private File file;
	private String name;
	private Srt srt;
	private String charset;
	private String format;
	private MkvData mkv;
	private MkvTrack track;
	private String translationOf;
	private boolean busy;
	private SwingWorker<?, ?> worker;

	// Components
	private final CardLayout cards = new CardLayout();
	private final JPanel body = new JPanel(cards);
	private final JButton remove;
	private final JLabel fileName = new JLabel();
	private final JLabel trackLabel = new JLabel();
	private final JComboBox<MkvTrack> trackCombo = new JComboBox<MkvTrack>();
	private final JLabel encodingLabel = new JLabel();
	private final JComboBox<String> encodingCombo = new JComboBox<String>();
	private final JLabel count = Ui.hint("");
	private final JProgressBar progress = new JProgressBar();
	private final JLabel error = new JLabel();
	private final JPanel translateRow;
	private final JComboBox<LangItem> fromLang = new JComboBox<LangItem>();
	private final JComboBox<LangItem> toLang = new JComboBox<LangItem>();
	private final JButton translate = new JButton();
	private boolean updating;

	SubtitleSlot(DualSub app, int index) {
		super(new MigLayout("insets 11 13 11 13, wrap 1, fill, hidemode 3",
				"[grow,fill]", "[]8[grow,fill]"));
		this.app = app;
		this.index = index;
		putClientProperty("FlatLaf.style",
				"arc: 14; border: 1,1,1,1,$Component.borderColor,1,14;"
						+ " background: $List.background");

		// Header
		JPanel head = new JPanel(new MigLayout("insets 0, gap 6",
				"[][][]push[]", "[center]"));
		head.setOpaque(false);
		head.add(new JLabel(new Ui.Badge(index + 1, 20)));
		head.add(Ui.title(I18N.getText(index == 0 ? "ui.sub1" : "ui.sub2")));
		head.add(Ui.hint(
				I18N.getText(index == 0 ? "ui.sub1Hint" : "ui.sub2Hint")));
		remove = Ui.round("\u2715", I18N.getText("ui.remove"));
		remove.addActionListener(e -> {
			clear();
			app.inputChanged();
		});
		head.add(remove, "w 28!, h 28!");
		add(head);

		// Empty: drop zone and translation
		JPanel empty = new JPanel(new MigLayout(
				"insets 0, wrap 1, fill, hidemode 3", "[grow,fill]",
				"[grow,fill]6[]"));
		empty.setOpaque(false);
		JPanel drop = new JPanel(new MigLayout("insets 14, wrap 1, fill",
				"[center]", "push[]2[]6[]push"));
		drop.setOpaque(false);
		drop.setBorder(new DashedBorder());
		drop.add(new JLabel(I18N.getText("ui.drop")));
		JButton choose = Ui.link(I18N.getText("ui.choose"));
		choose.addActionListener(e -> app.chooseFile(index));
		drop.add(choose);
		drop.add(Ui.hint(I18N.getText("ui.formats")));
		drop.setCursor(Ui.HAND);
		drop.addMouseListener(new java.awt.event.MouseAdapter() {
			@Override
			public void mouseClicked(java.awt.event.MouseEvent e) {
				app.chooseFile(index);
			}
		});
		empty.add(drop, "hmin 90");

		translateRow = new JPanel(new MigLayout("insets 0, gap 4",
				"[][grow,fill][][grow,fill][]", "[]"));
		translateRow.setOpaque(false);
		translateRow.add(new JLabel(I18N.getText("ui.translateFrom",
				index == 0 ? 2 : 1)));
		translateRow.add(fromLang, "wmin 60");
		translateRow.add(new JLabel(I18N.getText("ui.translateTo")));
		translateRow.add(toLang, "wmin 60");
		translate.setText(I18N.getText("ui.translate"));
		translate.setCursor(Ui.HAND);
		translate.addActionListener(e -> app.translate(index,
				((LangItem) fromLang.getSelectedItem()).getId(),
				((LangItem) toLang.getSelectedItem()).getId()));
		translateRow.add(translate);
		translateRow.setVisible(false);
		empty.add(translateRow);
		body.add(empty, EMPTY);

		// Loaded: file name, track or encoding, number of subtitles
		JPanel loaded = new JPanel(new MigLayout(
				"insets 0, wrap 1, hidemode 3, gap 0 6", "[grow,fill]", ""));
		loaded.setOpaque(false);
		fileName.putClientProperty("FlatLaf.styleClass", "semibold");
		loaded.add(fileName, "wmin 0");
		JPanel meta = new JPanel(new MigLayout("insets 0, gap 6, hidemode 3",
				"[][grow 0,fill][][grow 0,fill]push[]", "[]"));
		meta.setOpaque(false);
		trackLabel.setText(I18N.getText("ui.track"));
		meta.add(trackLabel);
		trackCombo.setRenderer(new DefaultListCellRenderer() {
			private static final long serialVersionUID = 1L;

			@Override
			public Component getListCellRendererComponent(JList<?> list,
					Object value, int index, boolean isSelected,
					boolean cellHasFocus) {
				String text = value instanceof MkvTrack
						? trackLabel((MkvTrack) value)
						: "";
				return super.getListCellRendererComponent(list, text, index,
						isSelected, cellHasFocus);
			}
		});
		trackCombo.addActionListener(e -> {
			if (!updating && trackCombo.getSelectedItem() != null) {
				selectTrack((MkvTrack) trackCombo.getSelectedItem());
				app.inputChanged();
			}
		});
		meta.add(trackCombo, "wmin 120, wmax 320");
		encodingLabel.setText(I18N.getText("ui.encoding"));
		meta.add(encodingLabel);
		encodingCombo.addActionListener(e -> {
			if (!updating && encodingCombo.getSelectedItem() != null) {
				reread((String) encodingCombo.getSelectedItem());
			}
		});
		meta.add(encodingCombo, "wmin 120");
		meta.add(count);
		loaded.add(meta);
		progress.setIndeterminate(true);
		loaded.add(progress, "h 6!");
		error.setForeground(new Color(0xd9534f));
		loaded.add(error, "wmin 0");
		body.add(loaded, LOADED);
		body.setOpaque(false);
		add(body);

		setTransferHandler(new FileDrop());
		fillLanguages();
		render();
	}

	// ------------------------------------------------------------- state

	boolean isEmpty() {
		return file == null && translationOf == null && !busy
				&& error.getText().isEmpty();
	}

	boolean isBusy() {
		return busy;
	}

	/** @return the subtitle, or null if it is not ready */
	Srt getSrt() {
		return busy ? null : srt;
	}

	String getDisplayName() {
		return name;
	}

	File getFile() {
		return file;
	}

	MkvTrack getTrack() {
		return track;
	}

	boolean isTranslation() {
		return translationOf != null;
	}

	/** @return language of the subtitle (two letters), if known */
	String getLanguage() {
		if (translationOf != null) {
			return translationOf;
		}
		if (track != null) {
			String code = Languages.twoLetters(track.getLanguage());
			if (code != null) {
				return code;
			}
		}
		if (srt == null) {
			return null;
		}
		if (guessedFor != srt) {
			List<List<String>> entries = new ArrayList<List<String>>();
			srt.getSubtitles().values()
					.forEach(e -> entries.add(e.getSubtitleLines()));
			guessed = SubtitleText.guessLanguage(entries, name);
			guessedFor = srt;
		}
		return guessed;
	}

	private Srt guessedFor;
	private String guessed;

	void clear() {
		if (worker != null) {
			worker.cancel(true);
			worker = null;
		}
		file = null;
		name = null;
		srt = null;
		charset = null;
		format = null;
		mkv = null;
		track = null;
		translationOf = null;
		busy = false;
		error.setText("");
		render();
	}

	/** Shows the translation row (if the other subtitle is ready). */
	void setTranslatable(boolean translatable, String otherLanguage) {
		boolean show = translatable && isEmpty();
		if (show && !translateRow.isVisible() && otherLanguage != null) {
			selectLanguage(fromLang, otherLanguage);
			LangItem to = (LangItem) toLang.getSelectedItem();
			if (to != null && to.getId().equalsIgnoreCase(otherLanguage)) {
				String ui = I18N.getLocale().getLanguage();
				selectLanguage(toLang, !ui.equals(otherLanguage) ? ui
						: otherLanguage.equals("en") ? "es" : "en");
			}
		}
		translateRow.setVisible(show);
	}

	// ------------------------------------------------------------- loading

	/** Loads a subtitle file or a MKV video in background. */
	void load(File newFile) {
		clear();
		file = newFile;
		name = newFile.getName();
		busy = true;
		count.setText(I18N.getText("ui.reading", name));
		render();
		boolean isMkv = MkvParser.isMkv(newFile);
		if (isMkv) {
			count.setText(I18N.getText("ui.scanning"));
		}
		worker = new SwingWorker<Object, Void>() {
			@Override
			protected Object doInBackground() throws Exception {
				if (isMkv) {
					return MkvData.read(newFile);
				}
				return new Srt(newFile.getAbsolutePath());
			}

			@Override
			protected void done() {
				if (isCancelled() || file != newFile) {
					return;
				}
				worker = null;
				busy = false;
				try {
					Object result = get();
					if (result instanceof MkvData) {
						loaded((MkvData) result);
					} else {
						srt = (Srt) result;
						charset = srt.getCharset();
						format = formatOf(newFile.getName());
						if (srt.getSubtitles().isEmpty()) {
							error.setText(I18N.getText("ui.noCues"));
						}
					}
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				} catch (ExecutionException e) {
					log.warn("Error reading {}", newFile, e.getCause());
					srt = null;
					error.setText(I18N.getText("ui.readError",
							String.valueOf(e.getCause().getMessage())));
				}
				render();
				app.inputChanged();
			}
		};
		worker.execute();
	}

	private void loaded(MkvData data) {
		mkv = data;
		if (data.srts.isEmpty()) {
			error.setText(I18N.getText("ui.noTracks"));
			return;
		}
		SubtitleSlot other = app.getSlot(1 - index);
		List<MkvTrack> supported = data.supported();
		MkvTrack[] preselected = MkvTrackSelector.preselect(supported, null,
				null, true);
		MkvTrack avoid = other.mkv != null && file.equals(other.file)
				? other.track
				: null;
		MkvTrack chosen = preselected[0];
		if (avoid != null) {
			chosen = null;
			for (MkvTrack t : supported) {
				if (t.getNumber() != avoid.getNumber() && chosen == null
						&& !t.getLanguage().equals(avoid.getLanguage())) {
					chosen = t;
				}
			}
			for (MkvTrack t : supported) {
				if (t.getNumber() != avoid.getNumber() && chosen == null) {
					chosen = t;
				}
			}
			if (chosen == null) {
				chosen = supported.get(0);
			}
		}
		selectTrack(chosen);
		// The same video in the other card, with another track
		if (other.isEmpty() && supported.size() > 1 && preselected[1] != null
				&& preselected[1] != chosen) {
			other.copyOf(this, preselected[1]);
		}
	}

	/** Fills this card with another track of the video of the other card. */
	private void copyOf(SubtitleSlot source, MkvTrack otherTrack) {
		clear();
		file = source.file;
		name = source.name;
		mkv = source.mkv;
		selectTrack(otherTrack);
		render();
	}

	private void selectTrack(MkvTrack selected) {
		track = selected;
		srt = mkv.srts.get(selected.getNumber());
		format = selected.getFormat();
		error.setText(srt.getSubtitles().isEmpty() ? I18N.getText("ui.noCues")
				: "");
		render();
	}

	private void reread(String newCharset) {
		try {
			srt = new Srt(file.getAbsolutePath(), newCharset);
			charset = newCharset;
			error.setText(srt.getSubtitles().isEmpty()
					? I18N.getText("ui.noCues")
					: "");
		} catch (Exception e) {
			error.setText(I18N.getText("ui.readError", e.getMessage()));
		}
		render();
		app.inputChanged();
	}

	/** Shows that a translation is being done in this card. */
	void translating(String source, SwingWorker<?, ?> job) {
		clear();
		name = source;
		busy = true;
		worker = job;
		progress.setIndeterminate(true);
		count.setText(I18N.getText("ui.translating"));
		render();
	}

	/** Shows the progress of a translation (percent < 0: unknown). */
	void translationProgress(String status, int percent) {
		if (!busy) {
			return;
		}
		count.setText(status);
		progress.setIndeterminate(percent < 0);
		if (percent >= 0) {
			progress.setValue(percent);
		}
	}

	/** Fills this card with a translation. */
	void translated(Srt translation, String displayName, String language) {
		busy = false;
		worker = null;
		progress.setIndeterminate(true);
		srt = translation;
		name = displayName;
		translationOf = language;
		format = null;
		render();
	}

	void translationFailed(String message) {
		busy = false;
		worker = null;
		progress.setIndeterminate(true);
		error.setText(message);
		render();
	}

	/** Swaps the content of two cards. */
	static void swap(SubtitleSlot a, SubtitleSlot b) {
		File file = a.file;
		String name = a.name;
		Srt srt = a.srt;
		String charset = a.charset;
		String format = a.format;
		MkvData mkv = a.mkv;
		MkvTrack track = a.track;
		String translationOf = a.translationOf;
		String errorText = a.error.getText();
		a.copyState(b.file, b.name, b.srt, b.charset, b.format, b.mkv, b.track,
				b.translationOf, b.error.getText());
		b.copyState(file, name, srt, charset, format, mkv, track,
				translationOf, errorText);
	}

	private void copyState(File file, String name, Srt srt, String charset,
			String format, MkvData mkv, MkvTrack track, String translationOf,
			String errorText) {
		this.file = file;
		this.name = name;
		this.srt = srt;
		this.charset = charset;
		this.format = format;
		this.mkv = mkv;
		this.track = track;
		this.translationOf = translationOf;
		this.error.setText(errorText);
		render();
	}

	// ------------------------------------------------------------- view

	private void render() {
		updating = true;
		boolean loaded = file != null || translationOf != null || busy
				|| !error.getText().isEmpty();
		cards.show(body, loaded ? LOADED : EMPTY);
		remove.setVisible(loaded);
		fileName.setText(name == null ? "" : name);
		fileName.setToolTipText(file == null ? null : file.getAbsolutePath());
		progress.setVisible(busy);
		error.setVisible(!error.getText().isEmpty());

		boolean isMkv = mkv != null && !busy && !mkv.srts.isEmpty();
		trackLabel.setVisible(isMkv);
		trackCombo.setVisible(isMkv);
		if (isMkv) {
			trackCombo.setModel(new DefaultComboBoxModel<MkvTrack>(
					mkv.supported().toArray(new MkvTrack[0])));
			trackCombo.setSelectedItem(track);
			trackCombo.setToolTipText(mkv.unsupportedNote());
		}
		boolean text = !busy && mkv == null && translationOf == null
				&& srt != null;
		encodingLabel.setVisible(text);
		encodingCombo.setVisible(text);
		if (text) {
			List<String> encodings = new ArrayList<String>(
					Arrays.asList(ENCODINGS));
			String selected = canonical(charset, encodings);
			encodingCombo.setModel(new DefaultComboBoxModel<String>(
					encodings.toArray(new String[0])));
			encodingCombo.setSelectedItem(selected);
		}
		if (!busy) {
			if (srt != null) {
				String n = I18N.getText("ui.cues", srt.getSubtitles().size());
				if (translationOf != null) {
					count.setText(n + " \u00B7 " + I18N.getText("ui.translation"));
				} else {
					count.setText(format == null ? n : n + " \u00B7 " + format);
				}
			} else {
				count.setText("");
			}
		}
		updating = false;
		revalidate();
		repaint();
	}

	/** Name of the charset as it is in the list (added if it is not). */
	private static String canonical(String charset, List<String> encodings) {
		if (charset == null) {
			return encodings.get(0);
		}
		String name = charset;
		try {
			name = Charset.forName(charset).name();
		} catch (RuntimeException e) {
			// Unknown name: shown as it is
		}
		if (name.equals("US-ASCII")) {
			name = "UTF-8";
		}
		for (String e : encodings) {
			if (e.equalsIgnoreCase(name) || e.equalsIgnoreCase(charset)) {
				return e;
			}
		}
		encodings.add(0, name);
		return name;
	}

	private static String formatOf(String fileName) {
		if (Vtt.isVtt(fileName)) {
			return "WebVTT";
		}
		if (Ass.isAss(fileName)) {
			return fileName.toLowerCase().endsWith(".ssa") ? "SSA" : "ASS";
		}
		return "SRT";
	}

	private static String trackLabel(MkvTrack track) {
		StringBuilder sb = new StringBuilder();
		String language = Languages.name(track.getLanguage());
		sb.append('#').append(track.getNumber()).append(" \u00B7 ")
				.append(language);
		if (track.getName() != null && !track.getName().isEmpty()
				&& !track.getName().equalsIgnoreCase(language)) {
			sb.append(" \u00B7 ").append(track.getName());
		}
		if (track.isForced()) {
			sb.append(" \u00B7 ").append(I18N.getText("ui.forced"));
		}
		sb.append(" [").append(track.getFormat()).append(']');
		return sb.toString();
	}

	void fillLanguages() {
		LangItem oldFrom = (LangItem) fromLang.getSelectedItem();
		List<String> codes = app.getTranslationLanguages();
		List<LangItem> items = new ArrayList<LangItem>();
		for (String code : codes) {
			items.add(new LangItem(code, Languages.name(code)));
		}
		Collections.sort(items);
		fromLang.setModel(new DefaultComboBoxModel<LangItem>(
				items.toArray(new LangItem[0])));
		toLang.setModel(new DefaultComboBoxModel<LangItem>(
				items.toArray(new LangItem[0])));
		selectLanguage(fromLang, app.getPreferences().get("langFrom",
				app.getProperties().getProperty("langFrom")));
		selectLanguage(toLang, app.getPreferences().get("langTo",
				app.getProperties().getProperty("langTo")));
		if (oldFrom != null) {
			selectLanguage(fromLang, oldFrom.getId());
		}
	}

	private static void selectLanguage(JComboBox<LangItem> combo,
			String code) {
		if (code == null) {
			return;
		}
		for (int i = 0; i < combo.getItemCount(); i++) {
			if (combo.getItemAt(i).getId().equalsIgnoreCase(code)) {
				combo.setSelectedIndex(i);
				return;
			}
		}
	}

	// ------------------------------------------------------------- helpers

	/** Subtitle tracks of a MKV video, read in a single pass. */
	static final class MkvData {
		final List<MkvTrack> tracks;
		final Map<Long, Srt> srts = new LinkedHashMap<Long, Srt>();

		private MkvData(List<MkvTrack> tracks) {
			this.tracks = tracks;
		}

		static MkvData read(File file) throws Exception {
			List<MkvTrack> tracks = MkvParser.listSubtitleTracks(file);
			MkvData data = new MkvData(tracks);
			List<MkvTrack> supported = MkvTrackSelector.supported(tracks);
			if (supported.isEmpty()) {
				return data;
			}
			List<Long> numbers = new ArrayList<Long>();
			for (MkvTrack t : supported) {
				numbers.add(t.getNumber());
			}
			Map<Long, List<MkvSubtitle>> subtitles = MkvParser.extract(file,
					numbers);
			for (MkvTrack t : supported) {
				List<MkvSubtitle> list = subtitles.get(t.getNumber());
				data.srts.put(t.getNumber(), new MkvSubtitleFile(file, t)
						.toSrt(list == null ? new ArrayList<MkvSubtitle>()
								: list));
			}
			return data;
		}

		List<MkvTrack> supported() {
			return MkvTrackSelector.supported(tracks);
		}

		String unsupportedNote() {
			int unsupported = tracks.size() - supported().size();
			return unsupported == 0 ? null
					: I18N.getText("ui.unsupportedTracks", unsupported);
		}
	}

	/** Drop of files on the card. */
	private final class FileDrop extends TransferHandler {
		private static final long serialVersionUID = 1L;

		@Override
		public boolean canImport(TransferSupport support) {
			return support.isDataFlavorSupported(DataFlavor.javaFileListFlavor);
		}

		@Override
		public boolean importData(TransferSupport support) {
			if (!canImport(support)) {
				return false;
			}
			try {
				@SuppressWarnings("unchecked")
				List<File> files = (List<File>) support.getTransferable()
						.getTransferData(DataFlavor.javaFileListFlavor);
				app.dropped(index, files);
				return true;
			} catch (Exception e) {
				log.warn("Error dropping files", e);
				return false;
			}
		}
	}

	/** Dashed rounded border of the drop zone. */
	private static final class DashedBorder extends AbstractBorder {
		private static final long serialVersionUID = 1L;

		@Override
		public void paintBorder(Component c, Graphics g, int x, int y,
				int width, int height) {
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
					RenderingHints.VALUE_ANTIALIAS_ON);
			g2.setColor(UIManager.getColor("Component.borderColor"));
			g2.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND,
					BasicStroke.JOIN_ROUND, 1f, new float[] { 6f, 5f }, 0f));
			g2.drawRoundRect(x + 1, y + 1, width - 3, height - 3, 12, 12);
			g2.dispose();
		}

		@Override
		public java.awt.Insets getBorderInsets(Component c) {
			return new EmptyBorder(4, 4, 4, 4).getBorderInsets();
		}
	}

}
