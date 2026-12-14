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

import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;

import javax.swing.ImageIcon;
import javax.swing.JComponent;
import javax.swing.UIManager;

/**
 * DualSub logo: the icon (two overlapping squares) followed by the word
 * "DualSub" written as text, in the colors of the current theme (light or
 * dark).
 *
 * @author Boni Garcia
 * @since 2.0.1
 */
class Logo extends JComponent {

	private static final long serialVersionUID = 1L;

	static final String NAME = "DualSub";

	private static final Image ICON = new ImageIcon(
			Logo.class.getResource("/img/dualsub.png")).getImage();

	private final int iconSize;
	private final int gap;

	/**
	 * @param iconSize
	 *            size of the icon (the text is scaled accordingly)
	 */
	Logo(int iconSize) {
		this.iconSize = iconSize;
		this.gap = Math.round(iconSize * 0.12f);
		Font base = UIManager.getFont("defaultFont");
		if (base == null) {
			base = UIManager.getFont("Label.font");
		}
		setFont(base.deriveFont(Font.BOLD, iconSize * 0.46f));
		setForeground(UIManager.getColor("Label.foreground"));
	}

	@Override
	public Dimension getPreferredSize() {
		FontMetrics fm = getFontMetrics(getFont());
		return new Dimension(iconSize + gap + fm.stringWidth(NAME), iconSize);
	}

	@Override
	protected void paintComponent(Graphics g) {
		Graphics2D g2 = (Graphics2D) g.create();
		try {
			g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
					RenderingHints.VALUE_INTERPOLATION_BICUBIC);
			g2.setRenderingHint(RenderingHints.KEY_RENDERING,
					RenderingHints.VALUE_RENDER_QUALITY);
			g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
					RenderingHints.VALUE_ANTIALIAS_ON);
			g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
					RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			g2.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS,
					RenderingHints.VALUE_FRACTIONALMETRICS_ON);

			Dimension size = getPreferredSize();
			int x = (getWidth() - size.width) / 2;
			int y = (getHeight() - size.height) / 2;
			g2.drawImage(ICON, x, y, iconSize, iconSize, this);

			FontMetrics fm = g2.getFontMetrics(getFont());
			int baseline = y + (iconSize + fm.getAscent() - fm.getDescent())
					/ 2;
			g2.setFont(getFont());
			g2.setColor(getForeground());
			g2.drawString(NAME, x + iconSize + gap, baseline);
		} finally {
			g2.dispose();
		}
	}

}
