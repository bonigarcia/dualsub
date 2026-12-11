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
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.UIManager;

import net.miginfocom.swing.MigLayout;

/**
 * Small helpers shared by the components of the interface.
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
final class Ui {

	/** Color of the first (top) subtitle in badges. */
	static final Color ONE = new Color(0x2f7ae5);

	/** Color of the second (bottom) subtitle in badges. */
	static final Color TWO = new Color(0xe0a10b);

	static final Cursor HAND = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR);

	private Ui() {
	}

	/**
	 * A card: panel with rounded border and some padding, like the boxes of
	 * DualSub online.
	 */
	static JPanel card(String layoutConstraints, String columns,
			String rows) {
		JPanel panel = new JPanel(new MigLayout(layoutConstraints, columns,
				rows));
		panel.putClientProperty("FlatLaf.style",
				"arc: 14; border: 1,1,1,1,$Component.borderColor,1,14;"
						+ " background: $List.background");
		return panel;
	}

	static JLabel title(String text) {
		JLabel label = new JLabel(text);
		label.putClientProperty("FlatLaf.styleClass", "h3");
		return label;
	}

	static JLabel hint(String text) {
		JLabel label = new JLabel(text);
		label.putClientProperty("FlatLaf.styleClass", "small");
		label.setForeground(UIManager.getColor("Label.disabledForeground"));
		return label;
	}

	/** Button that looks like a link. */
	static JButton link(String text) {
		JButton button = new JButton(text);
		button.putClientProperty("JButton.buttonType", "borderless");
		button.setForeground(UIManager.getColor("Component.accentColor"));
		button.setCursor(HAND);
		button.setBorder(BorderFactory.createEmptyBorder(4, 0, 4, 0));
		button.setContentAreaFilled(false);
		button.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
		return button;
	}

	/** Small round button with a symbol (e.g. remove or swap). */
	static JButton round(String symbol, String tooltip) {
		JButton button = new JButton(symbol);
		button.putClientProperty("JButton.buttonType", "roundRect");
		button.setToolTipText(tooltip);
		button.setCursor(HAND);
		button.setFocusable(false);
		return button;
	}

	static void enable(JComponent component, boolean enabled) {
		component.setEnabled(enabled);
		for (Component child : component.getComponents()) {
			if (child instanceof JComponent) {
				enable((JComponent) child, enabled);
			}
		}
	}

	static String toHex(Color color) {
		return String.format("#%02x%02x%02x", color.getRed(),
				color.getGreen(), color.getBlue());
	}

	static Color fromHex(String hex, Color fallback) {
		try {
			return Color.decode(hex);
		} catch (RuntimeException e) {
			return fallback;
		}
	}

	/** Round badge with the number of a subtitle (1 or 2). */
	static final class Badge implements Icon {
		private final int number;
		private final int size;

		Badge(int number, int size) {
			this.number = number;
			this.size = size;
		}

		@Override
		public void paintIcon(Component c, Graphics g, int x, int y) {
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
					RenderingHints.VALUE_ANTIALIAS_ON);
			g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
					RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			g2.setColor(number == 1 ? ONE : TWO);
			g2.fillOval(x, y, size, size);
			g2.setColor(Color.WHITE);
			g2.setFont(c.getFont().deriveFont(Font.BOLD, size * 0.62f));
			FontMetrics fm = g2.getFontMetrics();
			String text = String.valueOf(number);
			g2.drawString(text, x + (size - fm.stringWidth(text)) / 2,
					y + (size - fm.getHeight()) / 2 + fm.getAscent());
			g2.dispose();
		}

		@Override
		public int getIconWidth() {
			return size;
		}

		@Override
		public int getIconHeight() {
			return size;
		}
	}

}
