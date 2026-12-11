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

import java.awt.Cursor;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.File;

import net.miginfocom.swing.MigLayout;

import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JFrame;
import javax.swing.JList;

/**
 * LateralButtons.
 * 
 * @author Boni Garcia (boni.gg@gmail.com)
 * @since 1.0.0
 */
public class LateralButtons {

	private Cursor hand;
	private JFrame frame;
	private JList<File> subtitles;
	private AddFileListener fileListener;
	private JPanel panel;

	public LateralButtons(Cursor hand, JFrame frame, JList<File> subtitles,
			AddFileListener fileListener) {
		this.frame = frame;
		this.hand = hand;
		this.subtitles = subtitles;
		this.fileListener = fileListener;

		initialize();
	}

	private void initialize() {
		panel = new JPanel(new MigLayout("insets 0, wrap 1, gap 0 4"));
		panel.setOpaque(false);
		JButton rightUp = new JButton(new ImageIcon(
				ClassLoader.getSystemResource("img/up.png")));
		rightUp.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				Validator.goUp(subtitles);
			}
		});
		rightUp.setCursor(hand);
		panel.add(rightUp);

		JButton rightAdd = new JButton(new ImageIcon(
				ClassLoader.getSystemResource("img/add.png")));
		rightAdd.addActionListener(fileListener);
		rightAdd.setCursor(hand);
		panel.add(rightAdd);

		JButton rightDel = new JButton(new ImageIcon(
				ClassLoader.getSystemResource("img/remove.png")));
		rightDel.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				Validator.deleteSelected(subtitles);
			}
		});
		rightDel.setCursor(hand);
		panel.add(rightDel);

		JButton rightDown = new JButton(new ImageIcon(
				ClassLoader.getSystemResource("img/down.png")));
		rightDown.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				Validator.goDown(subtitles);
			}
		});
		rightDown.setCursor(hand);
		panel.add(rightDown);
	}

	public JPanel getPanel() {
		return panel;
	}

}
