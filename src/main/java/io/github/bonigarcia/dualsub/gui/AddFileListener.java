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

import io.github.bonigarcia.dualsub.mkv.MkvParser;
import io.github.bonigarcia.dualsub.srt.Vtt;
import io.github.bonigarcia.dualsub.util.I18N;

import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.File;
import java.util.Arrays;

import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JList;
import javax.swing.filechooser.FileFilter;

/**
 * AddFileListener.
 * 
 * @author Boni Garcia (boni.gg@gmail.com)
 * @since 1.0.0
 */
public class AddFileListener implements ActionListener {

	private JFrame frame;
	private JList<File> leftList;
	private JList<File> rightList;
	private boolean left;

	/**
	 * @param frame
	 *            parent frame
	 * @param leftList
	 *            left subtitle list
	 * @param rightList
	 *            right subtitle list
	 * @param left
	 *            true if this listener adds files to the left list
	 */
	public AddFileListener(JFrame frame, JList<File> leftList,
			JList<File> rightList, boolean left) {
		this.frame = frame;
		this.leftList = leftList;
		this.rightList = rightList;
		this.left = left;
	}

	@Override
	public void actionPerformed(ActionEvent arg0) {
		JFileChooser fileChooser = new JFileChooser();
		fileChooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
		fileChooser.setMultiSelectionEnabled(true);

		fileChooser.setFileFilter(new FileFilter() {
			public boolean accept(File f) {
				return f.getName().toLowerCase().endsWith(".srt")
						|| Vtt.isVtt(f.getName())
						|| MkvParser.isMkv(f) || f.isDirectory();
			}

			public String getDescription() {
				return I18N.getHtmlText("AddFileListener.fileChooser.text");
			}
		});
		if (fileChooser.showOpenDialog(frame) == JFileChooser.APPROVE_OPTION) {
			Validator.addFiles(frame,
					Arrays.asList(fileChooser.getSelectedFiles()), leftList,
					rightList, left);
		}
	}
}
