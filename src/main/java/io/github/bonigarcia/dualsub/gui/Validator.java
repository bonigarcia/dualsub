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
import io.github.bonigarcia.dualsub.mkv.MkvSubtitleFile;
import io.github.bonigarcia.dualsub.mkv.MkvTrack;
import io.github.bonigarcia.dualsub.mkv.MkvTrackSelector;
import io.github.bonigarcia.dualsub.srt.SrtUtils;
import io.github.bonigarcia.dualsub.srt.Vtt;
import io.github.bonigarcia.dualsub.util.I18N;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.prefs.Preferences;

import javax.swing.DefaultListModel;
import javax.swing.JFrame;
import javax.swing.JList;
import javax.swing.border.TitledBorder;

/**
 * Validator.
 * 
 * @author Boni Garcia (boni.gg@gmail.com)
 * @since 1.0.0
 */
public class Validator {

	/**
	 * Adds files to the subtitle lists. SRT files are added to the target
	 * list. For MKV files, the user chooses the subtitle tracks for the left
	 * and right lists.
	 *
	 * @param frame
	 *            parent frame (for dialogs)
	 * @param files
	 *            files to be added
	 * @param leftList
	 *            left subtitle list
	 * @param rightList
	 *            right subtitle list
	 * @param addedToLeft
	 *            true if the files were added to the left list
	 */
	public static void addFiles(JFrame frame, List<File> files,
			JList<File> leftList, JList<File> rightList, boolean addedToLeft) {
		JList<File> target = addedToLeft ? leftList : rightList;
		List<File> mkvs = new ArrayList<File>();
		for (File file : files) {
			if (file == null) {
				continue;
			}
			if (file.getName().toLowerCase().endsWith(SrtUtils.SRT_EXT)
					|| Vtt.isVtt(file.getName())) {
				((DefaultListModel<File>) target.getModel()).addElement(file);
			} else if (MkvParser.isMkv(file)) {
				mkvs.add(file);
			} else {
				Alert.error(file.getName()
						+ I18N.getHtmlText("Validator.notSupported.alert"));
			}
		}
		Collections.sort(mkvs);

		Preferences preferences = Preferences
				.userNodeForPackage(DualSub.class);
		MkvTrack templateLeft = null;
		MkvTrack templateRight = null;
		boolean applyToAll = false;

		for (int i = 0; i < mkvs.size(); i++) {
			File mkv = mkvs.get(i);
			List<MkvTrack> tracks;
			try {
				tracks = MkvParser.listSubtitleTracks(mkv);
			} catch (IOException e) {
				Alert.error(mkv.getName()
						+ I18N.getHtmlText("Validator.mkvError.alert") + " "
						+ e.getMessage());
				continue;
			}
			if (MkvTrackSelector.supported(tracks).isEmpty()) {
				Alert.error(mkv.getName()
						+ I18N.getHtmlText("Validator.mkvNoText.alert"));
				continue;
			}

			MkvTrack left = null;
			MkvTrack right = null;
			boolean resolved = false;
			if (applyToAll) {
				left = MkvTrackSelector.match(tracks, templateLeft);
				right = MkvTrackSelector.match(tracks, templateRight);
				resolved = (templateLeft == null || left != null)
						&& (templateRight == null || right != null);
			}
			if (!resolved) {
				MkvTrack[] proposal = MkvTrackSelector.preselect(tracks,
						preferences.get("mkvLeftLanguage", ""),
						preferences.get("mkvRightLanguage", ""), addedToLeft);
				MkvTrackDialog dialog = new MkvTrackDialog(frame, mkv, tracks,
						proposal[0], proposal[1], i < mkvs.size() - 1,
						listTitle(leftList, "MkvTrackDialog.left.text"),
						listTitle(rightList, "MkvTrackDialog.right.text"));
				if (!dialog.showDialog()) {
					continue;
				}
				left = dialog.getLeftTrack();
				right = dialog.getRightTrack();
				applyToAll = dialog.isApplyToAll();
				templateLeft = left;
				templateRight = right;
				if (left != null) {
					preferences.put("mkvLeftLanguage", left.getLanguage());
				}
				if (right != null) {
					preferences.put("mkvRightLanguage", right.getLanguage());
				}
			}
			if (left != null) {
				((DefaultListModel<File>) leftList.getModel())
						.addElement(new MkvSubtitleFile(mkv, left));
			}
			if (right != null) {
				((DefaultListModel<File>) rightList.getModel())
						.addElement(new MkvSubtitleFile(mkv, right));
			}
		}
	}

	private static String listTitle(JList<File> list, String defaultKey) {
		if (list.getBorder() instanceof TitledBorder) {
			return ((TitledBorder) list.getBorder()).getTitle();
		}
		return I18N.getText(defaultKey);
	}

	public static void deleteSelected(JList<File> list) {
		int[] selected = isSelected(list);
		if (selected.length > 0) {
			for (int i = selected.length - 1; i > -1; i--) {
				((DefaultListModel<File>) list.getModel()).remove(selected[i]);
			}
		}
	}

	public static int[] isSelected(JList<File> list) {
		int[] selected = list.getSelectedIndices();
		if (selected.length < 1) {
			Alert.error(I18N.getHtmlText("Validator.selectOne.alert"));
		}
		return selected;
	}

	public static void goUp(JList<File> list) {
		int[] selected = isSelected(list);
		if (selected.length > 1) {
			Alert.error(I18N.getHtmlText("Validator.onlyOne.alert"));
			return;
		} else if (selected.length == 1 && selected[0] > 0) {
			File removed = ((DefaultListModel<File>) list.getModel())
					.remove(selected[0]);
			File before = ((DefaultListModel<File>) list.getModel())
					.remove(selected[0] - 1);
			((DefaultListModel<File>) list.getModel()).add(selected[0] - 1,
					removed);
			((DefaultListModel<File>) list.getModel()).add(selected[0], before);
			list.setSelectedIndex(selected[0] - 1);
		}
	}

	public static void goDown(JList<File> list) {
		int[] selected = isSelected(list);
		if (selected.length > 1) {
			Alert.error(I18N.getHtmlText("Validator.onlyOne.alert"));
			return;
		} else if (selected.length == 1
				&& selected[0] < list.getModel().getSize() - 1) {
			File after = ((DefaultListModel<File>) list.getModel())
					.remove(selected[0] + 1);
			File removed = ((DefaultListModel<File>) list.getModel())
					.remove(selected[0]);
			((DefaultListModel<File>) list.getModel()).add(selected[0], after);
			((DefaultListModel<File>) list.getModel()).add(selected[0] + 1,
					removed);
			list.setSelectedIndex(selected[0] + 1);
		}
	}
}
