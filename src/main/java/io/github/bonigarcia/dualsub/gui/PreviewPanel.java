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

import java.util.Collections;
import java.util.List;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSlider;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

import io.github.bonigarcia.dualsub.srt.DualSrt.Cue;
import io.github.bonigarcia.dualsub.srt.SrtTime;
import io.github.bonigarcia.dualsub.util.I18N;
import net.miginfocom.swing.MigLayout;

/**
 * Preview of the merged subtitle: a simulated player screen, a slider to move
 * through the subtitles, statistics, and the name of the file to save.
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
class PreviewPanel extends JPanel {

	private static final long serialVersionUID = 1L;

	private final ScreenView screen = new ScreenView();
	private final JSlider slider = new JSlider(0, 0, 0);
	private final JButton prev = Ui.round("\u25C0", I18N.getText("ui.prev"));
	private final JButton next = Ui.round("\u25B6", I18N.getText("ui.next"));
	private final JLabel stats = Ui.hint(" ");
	private final JLabel time = Ui.hint(" ");
	private final JTextField fileName = new JTextField();
	private final JButton save = new JButton(I18N.getText("ui.save"));
	private final JLabel status = Ui.hint(" ");
	private List<Cue> cues = Collections.emptyList();
	private boolean fileNameEdited;
	private boolean settingName;

	PreviewPanel(Runnable onSave, Runnable onHelp) {
		super(new MigLayout("insets 11 13 11 13, wrap 1, fill, hidemode 3",
				"[grow,fill]", "[][grow,fill]6[]2[]10[]2[]4[]4[]"));
		putClientProperty("FlatLaf.style",
				"arc: 14; border: 1,1,1,1,$Component.borderColor,1,14;"
						+ " background: $List.background");
		add(Ui.title(I18N.getText("ui.preview")));
		screen.setEmptyText(I18N.getText("ui.previewEmpty"));
		add(screen, "wmin 320, hmin 180");

		JPanel scrub = new JPanel(new MigLayout("insets 0, gap 8",
				"[][grow,fill][]", "[center]"));
		scrub.setOpaque(false);
		scrub.add(prev, "w 32!, h 32!");
		slider.setOpaque(false);
		slider.addChangeListener(e -> showCurrent());
		scrub.add(slider);
		scrub.add(next, "w 32!, h 32!");
		prev.addActionListener(e -> step(-1));
		next.addActionListener(e -> step(1));
		add(scrub);
		time.setFont(new java.awt.Font(java.awt.Font.MONOSPACED,
				java.awt.Font.PLAIN, stats.getFont().getSize()));
		add(stats, "split 2, growx");
		add(time, "right");

		add(new JLabel(I18N.getText("ui.fileName")));
		JPanel saveRow = new JPanel(new MigLayout("insets 0, gap 8",
				"[grow,fill][]", "[]"));
		saveRow.setOpaque(false);
		saveRow.add(fileName);
		save.putClientProperty("FlatLaf.style",
				"background: $Component.accentColor;"
						+ " focusedBackground: $Component.accentColor;"
						+ " foreground: #ffffff; font: bold");
		save.setCursor(Ui.HAND);
		save.addActionListener(e -> onSave.run());
		saveRow.add(save, "wmin 110");
		add(saveRow);
		add(status, "wmin 0");
		fileName.getDocument().addDocumentListener(new DocumentListener() {
			@Override
			public void insertUpdate(DocumentEvent e) {
				edited();
			}

			@Override
			public void removeUpdate(DocumentEvent e) {
				edited();
			}

			@Override
			public void changedUpdate(DocumentEvent e) {
				edited();
			}
		});

		JButton help = Ui.link(I18N.getText("ui.help"));
		help.addActionListener(e -> onHelp.run());
		add(help, "left");
		setCues(Collections.<Cue> emptyList(), null);
	}

	private void edited() {
		if (!settingName) {
			fileNameEdited = true;
		}
	}

	ScreenView getScreen() {
		return screen;
	}

	JButton getSaveButton() {
		return save;
	}

	void setCues(List<Cue> newCues, String statsText) {
		int current = slider.getValue();
		cues = newCues;
		boolean ready = !cues.isEmpty();
		slider.setMaximum(Math.max(0, cues.size() - 1));
		slider.setValue(Math.min(current, Math.max(0, cues.size() - 1)));
		slider.setEnabled(ready);
		prev.setEnabled(ready);
		next.setEnabled(ready);
		save.setEnabled(ready);
		stats.setText(statsText == null || statsText.isEmpty() ? " "
				: statsText);
		showCurrent();
	}

	private void step(int delta) {
		slider.setValue(Math.max(0,
				Math.min(cues.size() - 1, slider.getValue() + delta)));
	}

	void showCurrent() {
		if (cues.isEmpty()) {
			screen.show(null);
			time.setText(" ");
			return;
		}
		Cue cue = cues.get(Math.min(slider.getValue(), cues.size() - 1));
		screen.show(cue);
		time.setText(time(cue.getStart()) + " \u2192 " + time(cue.getEnd()));
	}

	private static String time(long ms) {
		return SrtTime.format(ms).replace(',', '.');
	}

	/**
	 * Proposes a file name, unless the user has written one (then only the
	 * extension is changed).
	 */
	void proposeFileName(String name, String extension) {
		settingName = true;
		if (!fileNameEdited || fileName.getText().trim().isEmpty()) {
			fileName.setText(name == null ? "" : name);
			fileNameEdited = false;
		} else {
			String current = fileName.getText().trim()
					.replaceAll("(?i)\\.(srt|vtt|ass)$", "");
			fileName.setText(current + extension);
		}
		settingName = false;
	}

	void resetFileName() {
		fileNameEdited = false;
	}

	String getFileName() {
		return fileName.getText().trim();
	}

	void setStatus(String text) {
		status.setText(text == null || text.isEmpty() ? " " : text);
	}

}
