/*
 * (C) Copyright 2017 Boni Garcia (https://bonigarcia.dev/)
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
import java.awt.Dimension;
import java.awt.Font;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.prefs.Preferences;

import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.WindowConstants;

import io.github.bonigarcia.dualsub.translate.TranslationProvider;
import io.github.bonigarcia.dualsub.translate.Translator;
import io.github.bonigarcia.dualsub.util.I18N;
import io.github.bonigarcia.dualsub.util.I18N.Html;

/**
 * Configuration of the translation service (provider, key, and server URL).
 *
 * @author Boni Garcia
 * @since 1.2.0
 */
public class KeyTranslationDialog extends HelpParent {

	private static final long serialVersionUID = 1L;

	private JComboBox<TranslationProvider> providerComboBox;
	private JTextField keyValue;
	private JTextField urlValue;
	private JLabel urlLabel;
	private TranslationProvider currentProvider;
	private boolean loading;

	public KeyTranslationDialog(DualSub parent, boolean modal) {
		super(parent, modal);
		setHeight(330);
		parent.setKeyTranslationDialog(this);
		load();
	}

	@Override
	protected void initComponents() {
		final int marginLeft = 30;
		final int labelWidth = 110;
		final int fieldWidth = 435 - labelWidth;
		this.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
		this.setResizable(false);
		getContentPane().setLayout(new BorderLayout());
		JPanel panel = new JPanel();
		panel.setLayout(null);
		panel.setPreferredSize(new Dimension(getWidth(), 300));
		panel.setBackground(parent.getBackground());
		JScrollPane scroll = new JScrollPane(panel,
				JScrollPane.VERTICAL_SCROLLBAR_NEVER,
				JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
		getContentPane().add(scroll);

		// Title
		setTitle(I18N.getText("Window.name.text"));
		JLabel lblTitle = new JLabel(
				I18N.getHtmlText("KeyTranslation.border.text"));
		lblTitle.setFont(new Font("Lucida", Font.BOLD, 20));
		lblTitle.setBounds(marginLeft, 21, 435, 25);
		panel.add(lblTitle);

		// Content
		JLabel lblContent = new JLabel(
				I18N.getHtmlText("KeyTranslation.help.01"));
		lblContent.setVerticalAlignment(SwingConstants.TOP);
		lblContent.setBounds(marginLeft, 55, 435, 90);
		panel.add(lblContent);

		// Provider
		JLabel providerLabel = new JLabel(
				I18N.getHtmlText("KeyTranslation.provider.text"));
		providerLabel.setBounds(marginLeft, 160, labelWidth, 22);
		panel.add(providerLabel);
		providerComboBox = new JComboBox<TranslationProvider>(
				new DefaultComboBoxModel<TranslationProvider>(
						TranslationProvider.values()));
		providerComboBox.setBounds(marginLeft + labelWidth, 160, 150, 22);
		providerComboBox.setCursor(parent.getCursor());
		panel.add(providerComboBox);

		JButton helpLink = new JButton(
				I18N.getHtmlText("KeyTranslation.help.02", Html.LINK));
		helpLink.setHorizontalAlignment(SwingConstants.LEFT);
		helpLink.setBorderPainted(false);
		helpLink.setFocusPainted(false);
		helpLink.setOpaque(false);
		helpLink.setCursor(parent.getCursor());
		helpLink.setBackground(parent.getBackground());
		helpLink.setBounds(marginLeft + labelWidth + 155, 160, 185, 22);
		helpLink.addActionListener(e -> new UrlOpener(
				getSelectedProvider().getHelpUrl()).actionPerformed(e));
		panel.add(helpLink);

		// Key
		JLabel keyLabel = new JLabel(
				I18N.getHtmlText("KeyTranslation.key.text"));
		keyLabel.setBounds(marginLeft, 192, labelWidth, 22);
		panel.add(keyLabel);
		keyValue = new JTextField();
		keyValue.setBounds(marginLeft + labelWidth, 192, fieldWidth, 22);
		panel.add(keyValue);

		// URL (LibreTranslate)
		urlLabel = new JLabel(I18N.getHtmlText("KeyTranslation.url.text"));
		urlLabel.setBounds(marginLeft, 224, labelWidth, 22);
		panel.add(urlLabel);
		urlValue = new JTextField();
		urlValue.setBounds(marginLeft + labelWidth, 224, fieldWidth, 22);
		panel.add(urlValue);

		providerComboBox.addActionListener(e -> {
			if (loading) {
				return;
			}
			// Keep the key typed for the previous provider, and show the key
			// stored for the new one
			Preferences preferences = parent.getPreferences();
			if (currentProvider != null) {
				preferences.put(currentProvider.getKeyPreference(),
						keyValue.getText().trim());
			}
			currentProvider = getSelectedProvider();
			keyValue.setText(Translator.getKey(preferences, currentProvider));
			updateUrlField();
		});

		addWindowListener(new WindowAdapter() {
			@Override
			public void windowClosed(WindowEvent e) {
				save();
				parent.getPanelTranslation().updateLang();
			}
		});
	}

	/**
	 * Loads the values stored in the preferences.
	 */
	public void load() {
		Preferences preferences = parent.getPreferences();
		TranslationProvider provider = Translator.getProvider(preferences);
		loading = true;
		providerComboBox.setSelectedItem(provider);
		loading = false;
		currentProvider = provider;
		keyValue.setText(Translator.getKey(preferences, provider));
		urlValue.setText(Translator.getLibreTranslateUrl(preferences));
		updateUrlField();
	}

	private void save() {
		Preferences preferences = parent.getPreferences();
		TranslationProvider provider = getSelectedProvider();
		preferences.put(TranslationProvider.PROVIDER_PREFERENCE,
				provider.name());
		preferences.put(provider.getKeyPreference(), keyValue.getText().trim());
		String url = urlValue.getText().trim();
		if (url.isEmpty()) {
			url = TranslationProvider.LIBRETRANSLATE_DEFAULT_URL;
		}
		preferences.put(TranslationProvider.LIBRETRANSLATE_URL_PREFERENCE, url);
	}

	private void updateUrlField() {
		boolean libre = getSelectedProvider() == TranslationProvider.LIBRETRANSLATE;
		urlLabel.setEnabled(libre);
		urlValue.setEnabled(libre);
	}

	private TranslationProvider getSelectedProvider() {
		return (TranslationProvider) providerComboBox.getSelectedItem();
	}

}
