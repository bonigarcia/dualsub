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
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.font.FontRenderContext;
import java.awt.font.TextLayout;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import javax.swing.JComponent;
import javax.swing.UIManager;

import io.github.bonigarcia.dualsub.srt.DualSrt.Cue;

/**
 * Simulated player screen (16:9) that shows a merged subtitle as a video
 * player would do.
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
class ScreenView extends JComponent {

	private static final long serialVersionUID = 1L;

	/** Layouts of the merged subtitle. */
	enum Mode {
		STACKED, SIDE, SCREEN
	}

	private Cue cue;
	private Mode mode = Mode.STACKED;
	private Color topColor = Color.WHITE;
	private Color bottomColor = Color.WHITE;
	private boolean keepPosition;
	private String separator;
	private String fontFamily = "Arial";
	private int fontSize = 25;
	private int playerWidth = 720;
	private String emptyText = "";

	ScreenView() {
		setPreferredSize(new Dimension(640, 360));
		setMinimumSize(new Dimension(320, 180));
	}

	void show(Cue cue) {
		this.cue = cue;
		repaint();
	}

	void setStyle(Mode mode, Color topColor, Color bottomColor,
			boolean keepPosition, String separator, String fontFamily,
			int fontSize, int playerWidth) {
		this.mode = mode;
		this.topColor = topColor == null ? Color.WHITE : topColor;
		this.bottomColor = bottomColor == null ? Color.WHITE : bottomColor;
		this.keepPosition = keepPosition;
		this.separator = separator;
		this.fontFamily = fontFamily;
		this.fontSize = fontSize;
		this.playerWidth = Math.max(200, playerWidth);
		repaint();
	}

	void setEmptyText(String emptyText) {
		this.emptyText = emptyText;
		repaint();
	}

	@Override
	protected void paintComponent(Graphics g) {
		Graphics2D g2 = (Graphics2D) g.create();
		g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
				RenderingHints.VALUE_ANTIALIAS_ON);
		g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
				RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL,
				RenderingHints.VALUE_STROKE_PURE);

		// 16:9 screen centered in the component
		int w = getWidth();
		int h = getHeight();
		int sw = w;
		int sh = Math.round(sw * 9f / 16f);
		if (sh > h) {
			sh = h;
			sw = Math.round(sh * 16f / 9f);
		}
		int sx = (w - sw) / 2;
		int sy = (h - sh) / 2;
		RoundRectangle2D screen = new RoundRectangle2D.Float(sx, sy, sw, sh,
				12, 12);
		g2.setPaint(new GradientPaint(sx, sy, new Color(0x2b3442), sx,
				sy + sh, new Color(0x121418)));
		g2.fill(screen);
		g2.setClip(screen);
		g2.setPaint(new RadialGradientPaint(
				new Point2D.Float(sx + sw * 0.8f, sy + sh * 0.75f), sw * 0.35f,
				new float[] { 0f, 1f }, new Color[] { new Color(80, 60, 40, 90),
						new Color(0, 0, 0, 0) }));
		g2.fill(screen);

		if (cue == null) {
			g2.setColor(new Color(0xb8c0cc));
			g2.setFont(UIManager.getFont("Label.font"));
			FontMetrics fm = g2.getFontMetrics();
			g2.drawString(emptyText, sx + (sw - fm.stringWidth(emptyText)) / 2,
					sy + sh / 2);
			g2.dispose();
			return;
		}

		// Text, scaled from the player size to the preview size
		float scale = sw / (float) (mode == Mode.SIDE ? playerWidth : 720);
		int size = mode == Mode.SIDE ? fontSize : 25;
		Font font = new Font(fontFamily, Font.PLAIN,
				Math.max(6, Math.round(size * scale)));
		float margin = sh * 0.06f;

		List<Line> bottom = new ArrayList<Line>();
		List<Line> top = new ArrayList<Line>();
		if (mode == Mode.SCREEN) {
			add(top, cue.getTop(), topColor);
			add(bottom, cue.getBottom(), bottomColor);
		} else if (mode == Mode.SIDE) {
			for (int i = 0; i < cue.getTop().size(); i++) {
				Line line = new Line();
				line.add(clean(cue.getTop().get(i)), topColor);
				line.add(clean(cue.getBottom().get(i)), bottomColor);
				bottom.add(line);
			}
		} else {
			List<String> t = cue.getTop();
			List<String> b = cue.getBottom();
			if (keepPosition) {
				if (t.isEmpty() && !b.isEmpty()) {
					t = Collections.singletonList(" ");
				} else if (b.isEmpty() && !t.isEmpty()) {
					b = Collections.singletonList(" ");
				}
			}
			add(bottom, t, topColor);
			if (separator != null && !cue.getTop().isEmpty()
					&& !cue.getBottom().isEmpty()) {
				add(bottom, Collections.singletonList(separator), Color.WHITE);
			}
			add(bottom, b, bottomColor);
		}

		FontRenderContext frc = g2.getFontRenderContext();
		float lineHeight = font.getSize2D() * 1.25f;
		float y = sy + sh - margin - lineHeight * (bottom.size() - 1);
		for (Line line : bottom) {
			draw(g2, line, font, frc, sx, sw, y);
			y += lineHeight;
		}
		y = sy + margin + font.getSize2D();
		for (Line line : top) {
			draw(g2, line, font, frc, sx, sw, y);
			y += lineHeight;
		}

		g2.dispose();
	}

	private static void add(List<Line> lines, List<String> texts,
			Color color) {
		for (String text : texts) {
			Line line = new Line();
			line.add(clean(text), color);
			lines.add(line);
		}
	}

	/** Text as shown by a player: without tags and with normal spaces. */
	static String clean(String text) {
		return text.replaceAll("<[^>]*>", "").replace("\\h", " ")
				.replace("&nbsp;", " ");
	}

	private static void draw(Graphics2D g2, Line line, Font font,
			FontRenderContext frc, int sx, int sw, float y) {
		float width = 0;
		List<TextLayout> layouts = new ArrayList<TextLayout>();
		for (String part : line.parts) {
			if (part.isEmpty()) {
				layouts.add(null);
				continue;
			}
			TextLayout layout = new TextLayout(part, font, frc);
			layouts.add(layout);
			width += layout.getAdvance();
		}
		float x = sx + (sw - width) / 2;
		for (int i = 0; i < layouts.size(); i++) {
			TextLayout layout = layouts.get(i);
			if (layout == null) {
				continue;
			}
			Shape shape = layout.getOutline(
					AffineTransform.getTranslateInstance(x, y));
			g2.setColor(new Color(0, 0, 0, 200));
			g2.setStroke(new BasicStroke(Math.max(1.5f, font.getSize2D() / 9f),
					BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			g2.draw(shape);
			g2.setColor(line.colors.get(i));
			g2.fill(shape);
			x += layout.getAdvance();
		}
	}

	/** Line of the screen: parts with different colors. */
	private static final class Line {
		final List<String> parts = new ArrayList<String>();
		final List<Color> colors = new ArrayList<Color>();

		void add(String text, Color color) {
			parts.add(text);
			colors.add(color);
		}
	}

}
