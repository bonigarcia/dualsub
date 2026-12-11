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

import io.github.bonigarcia.dualsub.util.I18N;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;

import net.miginfocom.swing.MigLayout;

import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.DefaultComboBoxModel;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JRadioButton;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import javax.swing.JTextField;
import javax.swing.UIManager;
import javax.swing.border.Border;
import javax.swing.border.TitledBorder;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * PanelTiming.
 * 
 * @author Boni Garcia (boni.gg@gmail.com)
 * @since 1.0.0
 */
public class PanelTiming extends JPanel {

	private static final Logger log = LoggerFactory
			.getLogger(PanelTiming.class);

	private static final long serialVersionUID = 1L;

	// Parent
	private DualSub parent;

	// UI Elements
	private JTextField extensionSeconds;
	private JCheckBox progressiveCheckBox;
	private JRadioButton rdbtnYes;
	private JRadioButton rdbtnNo;
	private JComboBox<String> desyncComboBox;
	private JSpinner leftDelay;
	private JSpinner rightDelay;

	// Maximum delay (in seconds)
	private static final double MAX_DELAY = 36000;

	public PanelTiming(DualSub parent) {
		this.parent = parent;
		initialize();
	}

	private void initialize() {
		this.setBorder(new TitledBorder(UIManager
				.getBorder("TitledBorder.border"), I18N
				.getHtmlText("PanelTiming.border.text"), TitledBorder.LEADING,
				TitledBorder.TOP, null, null));
		// MigLayout in an inner panel (layout problems with bordered containers)
		this.setLayout(new BorderLayout());
		JPanel content = new JPanel(new MigLayout("hidemode 3", "[][][][grow][]", "[]0[]2[]2[]"));
		content.setOpaque(false);
		this.add(content, BorderLayout.CENTER);
		this.setBackground(parent.getBackground());

		// Persistence
		JLabel lblPersistence = new JLabel(
				I18N.getHtmlText("PanelTiming.persistence.text"));
		content.add(lblPersistence, "cell 0 0");

		// Extension
		extensionSeconds = new JTextField();
		extensionSeconds.setColumns(10);
		String savedSecobds = parent.getPreferences().get("seconds",
				parent.getProperties().getProperty("extensionSeconds"));
		if (savedSecobds != null) {
			extensionSeconds.setText(savedSecobds);
		}
		content.add(extensionSeconds, "cell 2 0, w 35!");

		// Seconds
		JLabel lblSeconds = new JLabel(
				I18N.getHtmlText("PanelTiming.lblSeconds.text"));
		content.add(lblSeconds, "cell 3 0");

		// Progressive
		boolean savedProgressive = Boolean.parseBoolean(parent.getPreferences()
				.get("progressive",
						parent.getProperties().getProperty("progressive")));
		progressiveCheckBox = new JCheckBox(
				I18N.getHtmlText("PanelTiming.progressive.text"));
		progressiveCheckBox.setSelected(savedProgressive);
		progressiveCheckBox.setCursor(parent.getCursor());
		progressiveCheckBox.setBackground(parent.getBackground());
		content.add(progressiveCheckBox, "cell 2 1 3 1");

		// No
		rdbtnNo = new JRadioButton(I18N.getHtmlText("PanelTiming.rdbtnNo.text"));
		rdbtnNo.setCursor(parent.getCursor());
		rdbtnNo.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent arg0) {
				switchRadioButton(false);
			}
		});
		rdbtnNo.setBackground(parent.getBackground());
		content.add(rdbtnNo, "cell 1 1");

		// Yes
		rdbtnYes = new JRadioButton(
				I18N.getHtmlText("PanelTiming.rdbtnYes.text"));
		rdbtnYes.setCursor(parent.getCursor());
		rdbtnYes.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent arg0) {
				switchRadioButton(true);
			}
		});
		rdbtnYes.setBackground(parent.getBackground());
		content.add(rdbtnYes, "cell 1 0");

		ButtonGroup groupExtension = new ButtonGroup();
		groupExtension.add(rdbtnYes);
		groupExtension.add(rdbtnNo);

		boolean savedExtension = Boolean.parseBoolean(parent.getPreferences()
				.get("persistence",
						parent.getProperties().getProperty(
								"selectedPersistence")));
		if (savedExtension) {
			rdbtnYes.setSelected(true);
			switchRadioButton(true);
		} else {
			rdbtnNo.setSelected(true);
			switchRadioButton(false);
		}

		// Synchronization
		JLabel lblDesync = new JLabel(
				I18N.getHtmlText("PanelTiming.desync.text"));
		content.add(lblDesync, "cell 0 2");

		desyncComboBox = new JComboBox<String>();
		desyncComboBox.setCursor(parent.getCursor());
		desyncComboBox.setModel(new DefaultComboBoxModel<String>(new String[] {
				I18N.getHtmlText("PanelTiming.auto.text"),
				I18N.getHtmlText("PanelTiming.left.text"),
				I18N.getHtmlText("PanelTiming.right.text"),
				I18N.getHtmlText("PanelTiming.max.text"),
				I18N.getHtmlText("PanelTiming.min.text") }));
		// "sync" (not "desync", saved by 1.x with other indexes)
		String savedDesync = parent.getPreferences().get("sync",
				parent.getProperties().getProperty("selectedDesyncIndex"));
		if (savedDesync != null) {
			desyncComboBox.setSelectedIndex(Integer.parseInt(savedDesync));
		}
		Object comp = desyncComboBox.getUI().getAccessibleChild(this, 0);
		JPopupMenu popup = (JPopupMenu) comp;
		JScrollPane scrollPane = (JScrollPane) popup.getComponent(0);
		scrollPane
				.setHorizontalScrollBar(new JScrollBar(JScrollBar.HORIZONTAL));
		scrollPane
				.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);
		content.add(desyncComboBox, "cell 1 2 4 1, growx, w 120:200");

		// Delay of each subtitle (in seconds, positive or negative)
		JLabel lblDelay = new JLabel(
				I18N.getHtmlText("PanelTiming.delay.text"));
		lblDelay.setToolTipText(I18N.getText("PanelTiming.delay.tooltip"));
		content.add(lblDelay, "cell 0 3");
		leftDelay = createDelaySpinner("leftDelay");
		rightDelay = createDelaySpinner("rightDelay");
		JPanel delays = new JPanel(new MigLayout("insets 0", "[][]8[][]"));
		delays.setOpaque(false);
		delays.add(leftDelay, "w 70!");
		delays.add(new JLabel(I18N.getHtmlText("PanelTiming.delayLeft.text")));
		delays.add(rightDelay, "w 70!");
		delays.add(
				new JLabel(I18N.getHtmlText("PanelTiming.delayRight.text")));
		content.add(delays, "cell 1 3 4 1");

		// Help
		JButton buttonHelpDelay = new JButton(new ImageIcon(
				ClassLoader.getSystemResource("img/help.png")));
		buttonHelpDelay.setCursor(parent.getCursor());
		buttonHelpDelay.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				HelpTimingDialog helpTimingDialog = parent.getHelpTiming();
				if (helpTimingDialog == null) {
					helpTimingDialog = new HelpTimingDialog(parent, true);
				}
				helpTimingDialog.setVisible();
			}
		});

		content.add(buttonHelpDelay, "cell 4 0, aligny top");

		// Borders (for debug purposes)
		if (log.isTraceEnabled()) {
			Border border = BorderFactory.createLineBorder(Color.black);
			lblPersistence.setBorder(border);
			lblDesync.setBorder(border);
			lblSeconds.setBorder(border);
			rdbtnNo.setBorderPainted(true);
			rdbtnYes.setBorderPainted(true);
			progressiveCheckBox.setBorderPainted(true);
			lblDesync.setBorder(border);
		}

	}

	private JSpinner createDelaySpinner(String preference) {
		double saved = 0;
		try {
			saved = Double.parseDouble(
					parent.getPreferences().get(preference, "0"));
		} catch (NumberFormatException e) {
			log.warn("Wrong value of {} in preferences", preference);
		}
		JSpinner spinner = new JSpinner(
				new SpinnerNumberModel(saved, -MAX_DELAY, MAX_DELAY, 0.1));
		spinner.setEditor(new JSpinner.NumberEditor(spinner, "0.0##"));
		spinner.setToolTipText(I18N.getText("PanelTiming.delay.tooltip"));
		return spinner;
	}

	/**
	 * @return delay of the left subtitle in milliseconds
	 */
	public long getLeftDelayMillis() {
		return toMillis(leftDelay);
	}

	/**
	 * @return delay of the right subtitle in milliseconds
	 */
	public long getRightDelayMillis() {
		return toMillis(rightDelay);
	}

	private static long toMillis(JSpinner spinner) {
		return Math.round(((Number) spinner.getValue()).doubleValue() * 1000);
	}

	public JSpinner getLeftDelay() {
		return leftDelay;
	}

	public JSpinner getRightDelay() {
		return rightDelay;
	}

	private void switchRadioButton(boolean input) {
		extensionSeconds.setEnabled(input);
		progressiveCheckBox.setEnabled(input);
	}

	public JComboBox<String> getDesyncComboBox() {
		return desyncComboBox;
	}

	public JTextField getExtensionSeconds() {
		return extensionSeconds;
	}

	public JCheckBox getProgressiveCheckBox() {
		return progressiveCheckBox;
	}

	public JRadioButton getRdbtnYes() {
		return rdbtnYes;
	}

	public JRadioButton getRdbtnNo() {
		return rdbtnNo;
	}

}
