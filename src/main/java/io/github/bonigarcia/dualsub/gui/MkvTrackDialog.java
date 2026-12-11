/*
 * (C) Copyright 2026 Boni Garcia (http://bonigarcia.github.io/)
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

import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;

import io.github.bonigarcia.dualsub.mkv.MkvTrack;
import io.github.bonigarcia.dualsub.util.I18N;

/**
 * Modal dialog to choose which subtitle tracks of a MKV file are used as left
 * and right subtitles.
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
public class MkvTrackDialog extends JDialog {

	private static final long serialVersionUID = 1L;

	private JComboBox<Object> leftCombo;
	private JComboBox<Object> rightCombo;
	private JCheckBox applyToAll;
	private boolean accepted = false;

	/**
	 * @param frame
	 *            parent frame
	 * @param mkv
	 *            MKV file
	 * @param tracks
	 *            all the subtitle tracks of the file
	 * @param left
	 *            track preselected as left subtitle (or null)
	 * @param right
	 *            track preselected as right subtitle (or null)
	 * @param moreFiles
	 *            true when there are more MKV files to be added after this
	 * @param leftLabel
	 *            label of the left list (it changes with the disposition)
	 * @param rightLabel
	 *            label of the right list
	 */
	public MkvTrackDialog(JFrame frame, File mkv, List<MkvTrack> tracks,
			MkvTrack left, MkvTrack right, boolean moreFiles,
			String leftLabel, String rightLabel) {
		super(frame, I18N.getText("MkvTrackDialog.title"), true);
		setDefaultCloseOperation(DISPOSE_ON_CLOSE);

		String none = I18N.getText("MkvTrackDialog.none.text");
		List<Object> items = new ArrayList<Object>();
		items.add(none);
		List<String> unsupported = new ArrayList<String>();
		for (MkvTrack track : tracks) {
			if (track.isSupported()) {
				items.add(track);
			} else {
				unsupported.add(track.getLabel());
			}
		}

		JPanel panel = new JPanel(new GridBagLayout());
		panel.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
		GridBagConstraints c = new GridBagConstraints();
		c.insets = new Insets(4, 4, 4, 4);
		c.anchor = GridBagConstraints.WEST;
		c.fill = GridBagConstraints.HORIZONTAL;

		c.gridx = 0;
		c.gridy = 0;
		c.gridwidth = 2;
		panel.add(new JLabel(I18N.HTML_INIT_TAG
				+ I18N.getText("MkvTrackDialog.file.text") + " <b>"
				+ escape(mkv.getName()) + "</b>" + I18N.HTML_END_TAG), c);

		c.gridwidth = 1;
		c.gridy++;
		panel.add(new JLabel(leftLabel), c);
		leftCombo = new JComboBox<Object>(items.toArray());
		leftCombo.setSelectedItem(left != null ? left : none);
		c.gridx = 1;
		c.weightx = 1;
		panel.add(leftCombo, c);

		c.gridx = 0;
		c.weightx = 0;
		c.gridy++;
		panel.add(new JLabel(rightLabel), c);
		rightCombo = new JComboBox<Object>(items.toArray());
		rightCombo.setSelectedItem(right != null ? right : none);
		c.gridx = 1;
		c.weightx = 1;
		panel.add(rightCombo, c);

		c.gridx = 0;
		c.gridwidth = 2;
		if (!unsupported.isEmpty()) {
			StringBuilder sb = new StringBuilder();
			for (String label : unsupported) {
				sb.append("<br>&nbsp;&nbsp;").append(escape(label));
			}
			c.gridy++;
			panel.add(new JLabel(I18N.HTML_INIT_TAG + "<i>"
					+ I18N.getText("MkvTrackDialog.unsupported.text")
					+ sb.toString() + "</i>" + I18N.HTML_END_TAG), c);
		}

		applyToAll = new JCheckBox(
				I18N.getText("MkvTrackDialog.applyAll.text"), true);
		applyToAll.setVisible(moreFiles);
		applyToAll.setOpaque(false);
		c.gridy++;
		panel.add(applyToAll, c);

		JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
		JButton ok = new JButton(I18N.getText("MkvTrackDialog.ok.text"));
		JButton cancel = new JButton(
				I18N.getText("MkvTrackDialog.cancel.text"));
		buttons.add(ok);
		buttons.add(cancel);
		c.gridy++;
		panel.add(buttons, c);

		ok.addActionListener(new ActionListener() {
			@Override
			public void actionPerformed(ActionEvent e) {
				if (getLeftTrack() == null && getRightTrack() == null) {
					Alert.error(I18N
							.getHtmlText("MkvTrackDialog.noneSelected.alert"));
					return;
				}
				accepted = true;
				dispose();
			}
		});
		cancel.addActionListener(new ActionListener() {
			@Override
			public void actionPerformed(ActionEvent e) {
				dispose();
			}
		});
		getRootPane().setDefaultButton(ok);

		setContentPane(panel);
		pack();
		setResizable(false);
		setLocationRelativeTo(frame);
	}

	private static String escape(String text) {
		return text.replace("&", "&amp;").replace("<", "&lt;").replace(">",
				"&gt;");
	}

	/** Shows the dialog and blocks until it is closed. */
	public boolean showDialog() {
		setVisible(true);
		return accepted;
	}

	public MkvTrack getLeftTrack() {
		Object selected = leftCombo.getSelectedItem();
		return selected instanceof MkvTrack ? (MkvTrack) selected : null;
	}

	public MkvTrack getRightTrack() {
		Object selected = rightCombo.getSelectedItem();
		return selected instanceof MkvTrack ? (MkvTrack) selected : null;
	}

	public boolean isApplyToAll() {
		return applyToAll.isVisible() && applyToAll.isSelected();
	}
}
