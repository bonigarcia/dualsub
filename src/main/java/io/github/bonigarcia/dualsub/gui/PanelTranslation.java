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
package io.github.bonigarcia.dualsub.gui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.Collections;
import java.util.Vector;
import java.util.prefs.Preferences;

import net.miginfocom.swing.MigLayout;

import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.DefaultComboBoxModel;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.UIManager;
import javax.swing.border.Border;
import javax.swing.border.TitledBorder;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.github.bonigarcia.dualsub.translate.Translator;
import io.github.bonigarcia.dualsub.util.I18N;

/**
 * PanelTranslation.
 * 
 * @author Boni Garcia (boni.gg@gmail.com)
 * @since 1.0.0
 */
public class PanelTranslation extends JPanel {

	private static final Logger log = LoggerFactory
			.getLogger(PanelTranslation.class);

	private static final long serialVersionUID = 1L;

	// Parent
	private DualSub parent;

	// UI Elements
	private JCheckBox enableTranslation;
	private JComboBox<LangItem> fromComboBox;
	private JComboBox<LangItem> toComboBox;
	private JRadioButton rdbtnMerged;
	private JRadioButton rdbtnTranslated;

	public PanelTranslation(DualSub parent) {
		this.parent = parent;
		initialize();
	}

	private void initialize() {
		// MigLayout in an inner panel (layout problems with bordered containers)
		this.setLayout(new BorderLayout());
		JPanel content = new JPanel(new MigLayout("hidemode 3", "[][grow,fill][][grow,fill][]", "[]2[]2[]0[]"));
		content.setOpaque(false);
		this.add(content, BorderLayout.CENTER);
		this.setBorder(
				new TitledBorder(UIManager.getBorder("TitledBorder.border"),
						I18N.getHtmlText("PanelTranslation.border.text"),
						TitledBorder.LEADING, TitledBorder.TOP, null, null));
		this.setBackground(parent.getBackground());

		// Enable translation
		enableTranslation = new JCheckBox(
				I18N.getHtmlText("PanelTranslation.enable.text"));
		enableTranslation.setCursor(parent.getCursor());
		enableTranslation.setBackground(parent.getBackground());
		boolean savedTranslation = Boolean
				.parseBoolean(parent.getPreferences().get("translation",
						parent.getProperties().getProperty("translation")));
		enableTranslation.setSelected(savedTranslation);

		final Preferences preferences = this.parent.getPreferences();
		enableTranslation.addActionListener(new ActionListener() {
			@Override
			public void actionPerformed(ActionEvent arg0) {
				if (Translator.isConfigured(preferences)) {
					switchLang(getEnableTranslation().isSelected());
				} else {
					log.trace("Translation service not configured");
					openKeyDialog();
				}
			}
		});
		content.add(enableTranslation, "cell 0 0 4 1");

		// Languages
		JLabel fromLabel = new JLabel(
				I18N.getHtmlText("PanelTranslation.from.text"));
		content.add(fromLabel, "cell 0 1");
		fromComboBox = new JComboBox<LangItem>();
		fromComboBox.setCursor(parent.getCursor());
		content.add(fromComboBox, "cell 1 1, w 70:110");

		String savedLangFrom = parent.getPreferences().get("langFrom",
				parent.getProperties().getProperty("langFrom"));
		String savedLangTo = parent.getPreferences().get("langTo",
				parent.getProperties().getProperty("langTo"));
		LangItem langFrom = null, langTo = null, item = null;
		String[] languages = parent.getProperties().getProperty("languages")
				.split(",");
		Vector<LangItem> langVector = new Vector<LangItem>();
		for (String s : languages) {
			item = new LangItem(s, I18N.getHtmlText(
					"PanelTranslation." + s.toLowerCase() + ".text"));
			langVector.add(item);
			if (s.equals(savedLangFrom)) {
				langFrom = item;
			} else if (s.equals(savedLangTo)) {
				langTo = item;
			}
		}
		Collections.sort(langVector);

		fromComboBox.setModel(new DefaultComboBoxModel<LangItem>(langVector));
		if (langFrom != null) {
			fromComboBox.setSelectedItem(langFrom);
		}

		JLabel toLabel = new JLabel(
				I18N.getHtmlText("PanelTranslation.to.text"));
		content.add(toLabel, "cell 2 1");
		toComboBox = new JComboBox<LangItem>();
		toComboBox.setCursor(parent.getCursor());
		content.add(toComboBox, "cell 3 1, w 70:110");
		toComboBox.setModel(new DefaultComboBoxModel<LangItem>(langVector));
		if (langTo != null) {
			toComboBox.setSelectedItem(langTo);
		}

		// Output
		JLabel separatorLabel = new JLabel(
				I18N.getHtmlText("PanelTranslation.output.text"));
		content.add(separatorLabel, "cell 0 2");

		boolean savedMergeTranslation = Boolean.parseBoolean(
				parent.getPreferences().get("mergeTranslation", parent
						.getProperties().getProperty("mergeTranslation")));
		rdbtnMerged = new JRadioButton(
				I18N.getHtmlText("PanelTranslation.merged.text"));
		rdbtnMerged.setCursor(parent.getCursor());
		rdbtnMerged.setBackground(parent.getBackground());
		rdbtnMerged.setSelected(savedMergeTranslation);
		rdbtnMerged.addActionListener(new ActionListener() {
			@Override
			public void actionPerformed(ActionEvent arg0) {
				switchButtonText(getEnableTranslation().isSelected());
			}
		});
		content.add(rdbtnMerged, "cell 1 2 3 1");

		rdbtnTranslated = new JRadioButton(
				I18N.getHtmlText("PanelTranslation.just.text"));
		rdbtnTranslated.setCursor(parent.getCursor());
		rdbtnTranslated.setBackground(parent.getBackground());
		rdbtnTranslated.setSelected(!savedMergeTranslation);
		rdbtnTranslated.addActionListener(new ActionListener() {
			@Override
			public void actionPerformed(ActionEvent arg0) {
				switchButtonText(getEnableTranslation().isSelected());
			}
		});
		content.add(rdbtnTranslated, "cell 1 3 3 1");

		ButtonGroup groupExtension = new ButtonGroup();
		groupExtension.add(rdbtnMerged);
		groupExtension.add(rdbtnTranslated);

		switchLang(getEnableTranslation().isSelected()
				&& Translator.isConfigured(parent.getPreferences()));

		// Help
		JButton buttonHelpSub = new JButton(
				new ImageIcon(ClassLoader.getSystemResource("img/help.png")));
		buttonHelpSub.setCursor(parent.getCursor());
		buttonHelpSub.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				HelpTranslationDialog helpTranslationDialog = parent
						.getHelpTranslation();
				if (helpTranslationDialog == null) {
					helpTranslationDialog = new HelpTranslationDialog(parent,
							true);
				}
				helpTranslationDialog.setVisible();
			}
		});
		content.add(buttonHelpSub, "cell 4 3");

		// Lock
		JButton buttonLock = new JButton(
				new ImageIcon(ClassLoader.getSystemResource("img/lock.gif")));
		buttonLock.setCursor(parent.getCursor());
		buttonLock.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				openKeyDialog();
			}
		});
		content.add(buttonLock, "cell 4 0");

		// Borders (for debug purposes)
		if (log.isTraceEnabled()) {
			Border border = BorderFactory.createLineBorder(Color.black);
			fromLabel.setBorder(border);
			toLabel.setBorder(border);
			separatorLabel.setBorder(border);
			enableTranslation.setBorderPainted(true);
			rdbtnMerged.setBorderPainted(true);
			rdbtnTranslated.setBorderPainted(true);
		}
	}

	private void openKeyDialog() {
		KeyTranslationDialog keyTranslationDialog = parent
				.getKeyTranslationDialog();
		if (keyTranslationDialog == null) {
			keyTranslationDialog = new KeyTranslationDialog(parent, true);
		}

		keyTranslationDialog.load();
		keyTranslationDialog.setVisible();
	}

	public void updateLang() {
		// Check if the translation service has been configured by user
		if (Translator.isConfigured(parent.getPreferences())) {
			switchLang(true);
		} else {
			switchLang(false);
		}
	}

	public JCheckBox getEnableTranslation() {
		return enableTranslation;
	}

	public JComboBox<LangItem> getFromComboBox() {
		return fromComboBox;
	}

	public JComboBox<LangItem> getToComboBox() {
		return toComboBox;
	}

	public JRadioButton getRdbtnMerged() {
		return rdbtnMerged;
	}

	public JRadioButton getRdbtnTranslated() {
		return rdbtnTranslated;
	}

	private void switchLang(boolean enable) {
		enableTranslation.setSelected(enable);
		getFromComboBox().setEnabled(enable);
		getToComboBox().setEnabled(enable);
		getRdbtnMerged().setEnabled(enable);
		getRdbtnTranslated().setEnabled(enable);

		switchButtonText(enable);
	}

	private void switchButtonText(boolean enable) {
		if (enable) {
			if (rdbtnTranslated.isSelected()) {
				parent.getMergeButton().setText(
						I18N.getHtmlText("Window.translateButton.text"));
			} else {
				parent.getMergeButton().setText(
						I18N.getHtmlText("Window.mergeTranslateButton.text"));
			}
		} else {
			parent.getMergeButton()
					.setText(I18N.getHtmlText("Window.mergeButton.text"));
		}
	}

}