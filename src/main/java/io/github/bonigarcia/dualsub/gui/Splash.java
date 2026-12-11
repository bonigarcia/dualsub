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
import java.awt.Graphics;
import java.awt.Image;
import java.awt.Toolkit;
import java.net.URL;

import javax.swing.ImageIcon;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JWindow;
import javax.swing.Timer;

/**
 * Splash screen shown while the main window is created.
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

	private final long shownAt;

	public Splash(URL pic) {
		Image image = new ImageIcon(pic).getImage();
		JComponent content = new JComponent() {
			private static final long serialVersionUID = 1L;

			@Override
			protected void paintComponent(Graphics g) {
				g.drawImage(image, 0, 0, getWidth(), getHeight(), this);
				g.setColor(new Color(0, 0, 0, 40));
				g.drawRect(0, 0, getWidth() - 1, getHeight() - 1);
			}
		};
		setContentPane(content);
		setSize(image.getWidth(null), image.getHeight(null));
		setLocationRelativeTo(null);
		setAlwaysOnTop(true);
		setVisible(true);
		// Paint it now: the event dispatch thread is busy until the main
		// window is ready
		content.paintImmediately(0, 0, getWidth(), getHeight());
		Toolkit.getDefaultToolkit().sync();
		shownAt = System.currentTimeMillis();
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
