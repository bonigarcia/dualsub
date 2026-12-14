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

import java.awt.Color;
import java.awt.Toolkit;

import javax.swing.BorderFactory;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JWindow;
import javax.swing.SwingConstants;
import javax.swing.Timer;
import javax.swing.UIManager;

import io.github.bonigarcia.dualsub.util.I18N;
import net.miginfocom.swing.MigLayout;

/**
 * Splash screen shown while the main window is created.
 *
 * It is drawn with components of the current look and feel (no image apart
 * from the icon), so it follows the theme (light or dark) and the language,
 * and shows the current version.
 *
 * Everything runs in the event dispatch thread, so the splash is painted
 * immediately (otherwise it would be painted after the main window is
 * created, i.e., when it is not needed anymore), and it stays on screen a
 * minimum time so it does not just flicker.
 *
 * @author Boni Garcia (boni.gg@gmail.com)
 * @since 1.0.0
 */
public class Splash extends JWindow {

	private static final long serialVersionUID = 1L;

	/** Minimum time (ms) the splash is shown. */
	private static final int MIN_TIME = 1200;

	static final String WEB = "bonigarcia.dev/dualsub";

	private final long shownAt;

	public Splash() {
		JPanel content = createContent();
		setContentPane(content);
		pack();
		setLocationRelativeTo(null);
		setAlwaysOnTop(true);
		setVisible(true);
		// Paint it now: the event dispatch thread is busy until the main
		// window is ready
		content.paintImmediately(0, 0, getWidth(), getHeight());
		Toolkit.getDefaultToolkit().sync();
		shownAt = System.currentTimeMillis();
	}

	static JPanel createContent() {
		Color border = UIManager.getColor("Component.borderColor");

		JPanel top = new JPanel(new MigLayout("insets 40 36 30 36, wrap 1",
				"[400!, center]", "[]18[]6[]"));
		top.setBackground(UIManager.getColor("List.background"));
		top.add(new Logo(96));
		JLabel text = new JLabel("<html><p style='width:270px;"
				+ " text-align:center'>" + I18N.getText("ui.aboutText")
				+ "</p></html>", SwingConstants.CENTER);
		top.add(text);
		top.add(Ui.hint(AboutDialog.version()));

		JPanel footer = new JPanel(new MigLayout("insets 12 20 14 20",
				"[grow]push[]", "[]"));
		footer.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, border));
		footer.add(Ui.hint(WEB));
		footer.add(Ui.hint(I18N.getText("ui.aboutLicense")));

		JPanel content = new JPanel(
				new MigLayout("insets 0, gap 0, wrap 1", "[grow, fill]"));
		content.setBorder(BorderFactory.createLineBorder(border));
		content.add(top);
		content.add(footer);
		return content;
	}

	/**
	 * Shows the main window and closes the splash, once it has been shown
	 * for the minimum time.
	 */
	public void close(JFrame frame) {
		long remaining = MIN_TIME - (System.currentTimeMillis() - shownAt);
		Timer timer = new Timer((int) Math.max(1, remaining), e -> {
			frame.setVisible(true);
			frame.toFront();
			setVisible(false);
			dispose();
		});
		timer.setRepeats(false);
		timer.start();
	}

}
