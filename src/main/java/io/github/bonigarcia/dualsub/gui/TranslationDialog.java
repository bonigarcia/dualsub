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

import java.util.prefs.Preferences;

import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.WindowConstants;

import io.github.bonigarcia.dualsub.translate.TranslationProvider;
import io.github.bonigarcia.dualsub.translate.Translator;
import io.github.bonigarcia.dualsub.util.I18N;
import net.miginfocom.swing.MigLayout;

/**
 * Settings of the translation service (local translation, or an online
 * provider with its API key and the URL of the LibreTranslate server).
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
class TranslationDialog extends JDialog {

	private static final long serialVersionUID = 1L;

	private final Preferences preferences;
	private final JComboBox<TranslationProvider> provider = new JComboBox<TranslationProvider>(
			new DefaultComboBoxModel<TranslationProvider>(
					TranslationProvider.values()));
	private final JPasswordField key = new JPasswordField(28);
	private final JLabel urlLabel = new JLabel(I18N.getText("ui.serviceUrl"));
	private final JTextField url = new JTextField(28);
	private final JLabel keyLabel = new JLabel(I18N.getText("ui.apiKey"));
	private JButton getKey;
	private TranslationProvider current;
	private boolean saved;

	TranslationDialog(JFrame frame, Preferences preferences) {
		super(frame, I18N.getText("ui.translationService"), true);
		this.preferences = preferences;
		setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
		JPanel panel = new JPanel(new MigLayout("insets 20, wrap 2, hidemode 3",
				"[][grow,fill]", "[]14[]8[]8[]8[]18[]"));
		JLabel text = new JLabel("<html><p style='width:330'>"
				+ I18N.getText("ui.translationHelp") + "</p></html>");
		panel.add(text, "span 2");
		panel.add(new JLabel(I18N.getText("ui.service")));
		panel.add(provider);
		getKey = Ui.link(I18N.getText("ui.getKey"));
		getKey.addActionListener(e -> UrlOpener.open(
				((TranslationProvider) provider.getSelectedItem())
						.getHelpUrl()));
		panel.add(getKey, "skip 1, left");
		panel.add(keyLabel);
		panel.add(key);
		panel.add(urlLabel);
		panel.add(url);
		JButton ok = new JButton(I18N.getText("ui.ok"));
		JButton cancel = new JButton(I18N.getText("ui.cancel"));
		ok.addActionListener(e -> {
			save();
			saved = true;
			dispose();
		});
		cancel.addActionListener(e -> dispose());
		panel.add(ok, "span 2, split 2, right, tag ok");
		panel.add(cancel, "tag cancel");
		getRootPane().setDefaultButton(ok);
		setContentPane(panel);

		current = Translator.getProvider(preferences);
		provider.setSelectedItem(current);
		key.setText(Translator.getKey(preferences, current));
		url.setText(Translator.getLibreTranslateUrl(preferences));
		provider.addActionListener(e -> {
			// Keep the key typed for each provider
			preferences.put(current.getKeyPreference(),
					new String(key.getPassword()).trim());
			current = (TranslationProvider) provider.getSelectedItem();
			key.setText(Translator.getKey(preferences, current));
			updateUrl();
		});
		updateUrl();
		pack();
		setResizable(false);
		setLocationRelativeTo(frame);
	}

	/** @return true if the user saved the settings */
	boolean showDialog() {
		setVisible(true);
		return saved;
	}

	private void updateUrl() {
		TranslationProvider selected = (TranslationProvider) provider
				.getSelectedItem();
		boolean libre = selected == TranslationProvider.LIBRETRANSLATE;
		boolean local = selected == TranslationProvider.LOCAL;
		urlLabel.setVisible(libre);
		url.setVisible(libre);
		keyLabel.setVisible(!local);
		key.setVisible(!local);
		getKey.setVisible(!local);
		pack();
	}

	private void save() {
		TranslationProvider selected = (TranslationProvider) provider
				.getSelectedItem();
		preferences.put(TranslationProvider.PROVIDER_PREFERENCE,
				selected.name());
		preferences.put(selected.getKeyPreference(),
				new String(key.getPassword()).trim());
		String u = url.getText().trim();
		preferences.put(TranslationProvider.LIBRETRANSLATE_URL_PREFERENCE,
				u.isEmpty() ? TranslationProvider.LIBRETRANSLATE_DEFAULT_URL
						: u);
	}

}
