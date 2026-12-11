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

import io.github.bonigarcia.dualsub.util.I18N;

import java.awt.Color;
import java.awt.event.KeyEvent;

import javax.swing.BorderFactory;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;
import javax.swing.UIManager;

import net.miginfocom.swing.MigLayout;

/**
 * Small "About" window: logo, version, a short description and links.
 *
 * @author Boni Garcia
 * @since v1.0
 */
public class AboutDialog {

	static final String WEB_URL = "https://bonigarcia.dev/dualsub/";
	static final String SOURCE_URL = "https://github.com/bonigarcia/dualsub";
	static final String LICENSE_URL = "https://www.gnu.org/licenses/gpl-3.0.html";

	private AboutDialog() {
	}

	static String version() {
		String version = AboutDialog.class.getPackage()
				.getImplementationVersion();
		return version != null ? I18N.getText("ui.aboutVersion", version)
				: I18N.getText("ui.aboutDevVersion");
	}

	public static void show(JFrame owner) {
		JDialog dialog = new JDialog(owner, I18N.getText("ui.about"), true);
		dialog.setResizable(false);

		JPanel content = new JPanel(
				new MigLayout("insets 0, gap 0, wrap 1", "[grow, fill]"));

		// White header, like the splash: the logo is drawn for a white
		// background
		JLabel logo = new JLabel(new ImageIcon(
				AboutDialog.class.getResource("/img/dualsub-about.png")));
		logo.setHorizontalAlignment(SwingConstants.CENTER);
		logo.setOpaque(true);
		logo.setBackground(Color.WHITE);
		logo.setBorder(BorderFactory.createCompoundBorder(
				BorderFactory.createMatteBorder(0, 0, 1, 0,
						UIManager.getColor("Component.borderColor")),
				BorderFactory.createEmptyBorder(6, 40, 6, 40)));
		content.add(logo);

		JPanel body = new JPanel(new MigLayout("insets 16 24 18 24, wrap 1",
				"[grow, center]", "[]2[]12[]8[]0[]0[]16[]"));
		JLabel version = new JLabel(version());
		version.putClientProperty("FlatLaf.styleClass", "h4");
		body.add(version);
		body.add(Ui.hint(I18N.getText("ui.aboutAuthor")));
		body.add(new JLabel("<html><p style='width:300; text-align:center'>"
				+ I18N.getText("ui.aboutText") + "</p></html>"));
		body.add(center(Ui.link(I18N.getText("ui.aboutWeb")), WEB_URL));
		body.add(center(Ui.link(I18N.getText("ui.aboutSource")), SOURCE_URL));
		body.add(center(Ui.link(I18N.getText("ui.aboutLicense")),
				LICENSE_URL));

		JButton close = new JButton(I18N.getText("ui.close"));
		close.addActionListener(e -> dialog.dispose());
		body.add(close, "gaptop 6");
		content.add(body);

		dialog.setContentPane(content);
		dialog.getRootPane().setDefaultButton(close);
		dialog.getRootPane().registerKeyboardAction(e -> dialog.dispose(),
				KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
				JComponent.WHEN_IN_FOCUSED_WINDOW);
		dialog.pack();
		dialog.setLocationRelativeTo(owner);
		dialog.setVisible(true);
	}

	private static JButton center(JButton link, String url) {
		link.setHorizontalAlignment(SwingConstants.CENTER);
		link.setBorder(BorderFactory.createEmptyBorder(3, 8, 3, 8));
		link.setToolTipText(url);
		link.addActionListener(e -> UrlOpener.open(url));
		return link;
	}

}
