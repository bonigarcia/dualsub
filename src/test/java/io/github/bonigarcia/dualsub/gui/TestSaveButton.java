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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.function.Predicate;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.LookAndFeel;
import javax.swing.UIManager;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.FlatLightLaf;

/**
 * The save button is blue in every state: it keeps the focus after saving, and
 * the default focus color of the look and feel is almost white.
 */
class TestSaveButton {

	private LookAndFeel previous;

	@BeforeEach
	void setup() {
		previous = UIManager.getLookAndFeel();
	}

	@AfterEach
	void teardown() throws Exception {
		UIManager.setLookAndFeel(previous);
	}

	@ParameterizedTest
	@ValueSource(booleans = { false, true })
	void testColor(boolean dark) {
		FlatLaf.setup(dark ? new FlatDarkLaf() : new FlatLightLaf());
		JButton save = new PreviewPanel(() -> {
		}, () -> {
		}).getSaveButton();
		save.setText("");
		save.setEnabled(true);
		save.setSize(110, 30);
		Color accent = UIManager.getColor("Component.accentColor");
		assertEquals(accent, background(save), "normal");

		focus(save, true);
		assertEquals(accent, background(save), "focused");

		save.getModel().setRollover(true);
		assertBlue(background(save), "hover");
		save.getModel().setArmed(true);
		save.getModel().setPressed(true);
		assertBlue(background(save), "pressed");
	}

	private static void focus(JComponent component, boolean focused) {
		component.putClientProperty(FlatClientProperties.COMPONENT_FOCUS_OWNER,
				(Predicate<JComponent>) c -> focused);
	}

	private static void assertBlue(Color color, String state) {
		assertTrue(color.getBlue() - color.getRed() > 80,
				state + ": " + color);
	}

	private static Color background(JButton button) {
		BufferedImage image = new BufferedImage(button.getWidth(),
				button.getHeight(), BufferedImage.TYPE_INT_RGB);
		Graphics2D g = image.createGraphics();
		button.paint(g);
		g.dispose();
		return new Color(image.getRGB(button.getWidth() / 2,
				button.getHeight() / 2));
	}

}
