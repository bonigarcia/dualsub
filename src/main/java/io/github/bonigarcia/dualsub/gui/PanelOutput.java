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
import java.util.MissingResourceException;
import java.util.Vector;

import net.miginfocom.swing.MigLayout;

import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.DefaultComboBoxModel;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JRadioButton;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.UIManager;
import javax.swing.border.Border;
import javax.swing.border.TitledBorder;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * PanelOutput.
 * 
 * @author Boni Garcia (boni.gg@gmail.com)
 * @since 1.0.0
 */
public class PanelOutput extends JPanel {

	private static final Logger log = LoggerFactory
			.getLogger(PanelOutput.class);

	private static final long serialVersionUID = 1L;

	private static final int MAX_SEPARATOR = 100;

	// Parent
	private DualSub parent;

	// UI Elements
	private JComboBox<CharsetItem> charsetComboBox;
	private JRadioButton rdbtnSpace;
	private JRadioButton rdbtnHardSpace;
	private JRadioButton rdbtnYes;
	private JRadioButton rdbtnNo;
	private JRadioButton rdbtnVertical;
	private JRadioButton rdbtnHorizontal;
	private JTextField separator;

	public PanelOutput(DualSub parent) {
		this.parent = parent;
		initialize();
	}

	private void initialize() {
		// MigLayout in an inner panel (layout problems with bordered containers)
		this.setLayout(new BorderLayout());
		JPanel content = new JPanel(new MigLayout("hidemode 3", "[][][][grow][]", "[]2[]0[]0[]"));
		content.setOpaque(false);
		this.add(content, BorderLayout.CENTER);
		this.setBorder(new TitledBorder(UIManager
				.getBorder("TitledBorder.border"), I18N
				.getHtmlText("PanelOutput.border.text"), TitledBorder.LEADING,
				TitledBorder.TOP, null, null));
		this.setBackground(parent.getBackground());

		// Charset
		JLabel charsetLabel = new JLabel(
				I18N.getHtmlText("PanelOutput.charset.text"));
		content.add(charsetLabel, "cell 0 0");

		charsetComboBox = new JComboBox<CharsetItem>();
		charsetComboBox.setCursor(parent.getCursor());
		content.add(charsetComboBox, "cell 1 0 4 1, growx, w 120:200");

		String[] charsets = parent.getProperties().getProperty("charsets")
				.split(",");
		Vector<CharsetItem> charsetVector = new Vector<CharsetItem>();
		CharsetItem item;
		String description;
		for (String s : charsets) {
			try {
				description = I18N.getText("PanelOutput." + s + ".text");
			} catch (MissingResourceException e) {
				description = "";
			}
			item = new CharsetItem(s, description);
			charsetVector.add(item);
		}

		Object comp = charsetComboBox.getUI().getAccessibleChild(this, 0);
		JPopupMenu popup = (JPopupMenu) comp;
		JScrollPane scrollPane = (JScrollPane) popup.getComponent(0);
		scrollPane
				.setHorizontalScrollBar(new JScrollBar(JScrollBar.HORIZONTAL));
		scrollPane
				.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);
		charsetComboBox.setModel(new DefaultComboBoxModel<CharsetItem>(
				charsetVector));

		String savedCharset = parent.getPreferences().get("charset",
				parent.getProperties().getProperty("selectedCharsetIndex"));
		if (savedCharset != null) {
			charsetComboBox.setSelectedIndex(Integer.parseInt(savedCharset));
		}

		// Layout
		JLabel layoutLabel = new JLabel(
				I18N.getHtmlText("PanelOutput.layout.text"));
		content.add(layoutLabel, "cell 0 1");

		boolean savedHorizontal = Boolean.parseBoolean(parent.getPreferences()
				.get("horizontal",
						parent.getProperties().getProperty("horizontal")));
		rdbtnVertical = new JRadioButton(
				I18N.getHtmlText("PanelOutput.layout.vertical"));
		rdbtnVertical.setCursor(parent.getCursor());
		rdbtnVertical.setBackground(parent.getBackground());
		rdbtnVertical.setSelected(!savedHorizontal);
		content.add(rdbtnVertical, "cell 1 1");

		rdbtnVertical.addActionListener(new ActionListener() {
			@Override
			public void actionPerformed(ActionEvent arg0) {
				setHorizontal(getRdbtnHorizontal().isSelected());
			}
		});

		rdbtnHorizontal = new JRadioButton(
				I18N.getHtmlText("PanelOutput.layout.horizontal"));
		rdbtnHorizontal.setCursor(parent.getCursor());
		rdbtnHorizontal.setBackground(parent.getBackground());
		rdbtnHorizontal.setSelected(savedHorizontal);
		content.add(rdbtnHorizontal, "cell 2 1 3 1");

		ButtonGroup groupLayout = new ButtonGroup();
		groupLayout.add(rdbtnVertical);
		groupLayout.add(rdbtnHorizontal);

		rdbtnHorizontal.addActionListener(new ActionListener() {
			@Override
			public void actionPerformed(ActionEvent arg0) {
				setHorizontal(getRdbtnHorizontal().isSelected());
			}
		});

		// Padding
		JLabel paddingLabel = new JLabel(
				I18N.getHtmlText("PanelOutput.padding.text"));
		content.add(paddingLabel, "cell 0 2");

		boolean savedPaddingSpace = Boolean.parseBoolean(parent
				.getPreferences().get("padding",
						parent.getProperties().getProperty("paddingSpace")));
		rdbtnSpace = new JRadioButton(
				I18N.getHtmlText("PanelOutput.space.text"));
		rdbtnSpace.setCursor(parent.getCursor());
		rdbtnSpace.setBackground(parent.getBackground());
		rdbtnSpace.setSelected(savedPaddingSpace);
		content.add(rdbtnSpace, "cell 1 2");

		rdbtnHardSpace = new JRadioButton(
				I18N.getHtmlText("PanelOutput.hardspace.text"));
		rdbtnHardSpace.setCursor(parent.getCursor());
		rdbtnHardSpace.setBackground(parent.getBackground());
		rdbtnHardSpace.setSelected(!savedPaddingSpace);
		content.add(rdbtnHardSpace, "cell 2 2 3 1");

		ButtonGroup groupPadding = new ButtonGroup();
		groupPadding.add(rdbtnSpace);
		groupPadding.add(rdbtnHardSpace);

		// Separator
		JLabel separatorLabel = new JLabel(
				I18N.getHtmlText("PanelOutput.separator.text"));
		content.add(separatorLabel, "cell 0 3");

		boolean savedSeparator = Boolean.parseBoolean(parent.getPreferences()
				.get("separator",
						parent.getProperties().getProperty("separator")));
		rdbtnYes = new JRadioButton(
				I18N.getHtmlText("PanelTiming.rdbtnYes.text"));
		rdbtnYes.setCursor(parent.getCursor());
		rdbtnYes.setBackground(parent.getBackground());
		rdbtnYes.setSelected(savedSeparator);
		content.add(rdbtnYes, "cell 1 3");

		separator = new JTextField();
		String savedSeparatorCharacter = parent.getPreferences().get(
				"separatorCharacter",
				parent.getProperties().getProperty("separatorCharacter"));
		separator.setDocument(new JTextFieldLimit(1));
		separator.setText(savedSeparatorCharacter);
		content.add(separator, "cell 2 3, w 40!");

		rdbtnNo = new JRadioButton(I18N.getHtmlText("PanelTiming.rdbtnNo.text"));
		rdbtnNo.setCursor(parent.getCursor());
		rdbtnNo.setBackground(parent.getBackground());
		rdbtnNo.setSelected(!savedSeparator);
		content.add(rdbtnNo, "cell 3 3");

		ButtonGroup groupExtension = new ButtonGroup();
		groupExtension.add(rdbtnYes);
		groupExtension.add(rdbtnNo);

		// Help
		JButton buttonHelpSub = new JButton(new ImageIcon(
				ClassLoader.getSystemResource("img/help.png")));
		buttonHelpSub.setCursor(parent.getCursor());
		buttonHelpSub.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				HelpOutputDialog helpOutputDialog = parent.getHelpOutput();
				if (helpOutputDialog == null) {
					helpOutputDialog = new HelpOutputDialog(parent, true);
				}
				helpOutputDialog.setVisible();
			}
		});
		content.add(buttonHelpSub, "cell 4 3");

		setHorizontal(getRdbtnHorizontal().isSelected());

		// Borders (for debug purposes)
		if (log.isTraceEnabled()) {
			Border border = BorderFactory.createLineBorder(Color.black);
			charsetLabel.setBorder(border);
			paddingLabel.setBorder(border);
			separatorLabel.setBorder(border);
			layoutLabel.setBorder(border);
			rdbtnNo.setBorderPainted(true);
			rdbtnYes.setBorderPainted(true);
			rdbtnVertical.setBorderPainted(true);
			rdbtnHorizontal.setBorderPainted(true);
			rdbtnSpace.setBorderPainted(true);
			rdbtnHardSpace.setBorderPainted(true);
		}
	}

	public JComboBox<CharsetItem> getCharsetComboBox() {
		return charsetComboBox;
	}

	public JRadioButton getRdbtnSpace() {
		return rdbtnSpace;
	}

	public JRadioButton getRdbtnHardSpace() {
		return rdbtnHardSpace;
	}

	public JRadioButton getRdbtnYes() {
		return rdbtnYes;
	}

	public JRadioButton getRdbtnNo() {
		return rdbtnNo;
	}

	public JTextField getSeparator() {
		return separator;
	}

	public JRadioButton getRdbtnVertical() {
		return rdbtnVertical;
	}

	public JRadioButton getRdbtnHorizontal() {
		return rdbtnHorizontal;
	}

	private void setHorizontal(boolean enable) {
		getRdbtnSpace().setEnabled(!enable);
		getRdbtnHardSpace().setEnabled(!enable);
		getRdbtnNo().setSelected(enable);
		getRdbtnYes().setSelected(!enable);

		parent.getPanelPlayer().getSizePx().setEnabled(!enable);
		parent.getPanelPlayer().getFontComboBox().setEnabled(!enable);
		parent.getPanelPlayer().getSizeComboBox().setEnabled(!enable);

		int separatorMaxSize = enable ? MAX_SEPARATOR : 1;
		String text = separator.getText();
		separator.setDocument(new JTextFieldLimit(separatorMaxSize));
		text = enable ? text : text.length() > 0 ? text.substring(0, 1) : text;
		separator.setText(text);

		// Texts
		if (enable) {
			parent.getLeftSubtitles()
					.setBorder(
							new TitledBorder(
									UIManager.getBorder("TitledBorder.border"),
									I18N.getHtmlText("Window.topSubtitles.borderTitle")));
			parent.getRightSubtitles()
					.setBorder(
							new TitledBorder(
									UIManager.getBorder("TitledBorder.border"),
									I18N.getHtmlText("Window.downSubtitles.borderTitle")));
			parent.getPanelTiming()
					.getDesyncComboBox()
					.setModel(
							new DefaultComboBoxModel<String>(new String[] {
									I18N.getHtmlText("PanelTiming.top.text"),
									I18N.getHtmlText("PanelTiming.down.text"),
									I18N.getHtmlText("PanelTiming.max.text"),
									I18N.getHtmlText("PanelTiming.min.text") }));

			if (parent.getMenu() != null) {
				parent.getMenu().getAddLeftSubItem()
						.setText(I18N.getHtmlText("Menu.topSub.text"));
				parent.getMenu().getAddRightSubItem()
						.setText(I18N.getHtmlText("Menu.downSub.text"));
			}

		} else {
			parent.getLeftSubtitles()
					.setBorder(
							new TitledBorder(
									UIManager.getBorder("TitledBorder.border"),
									I18N.getHtmlText("Window.leftSubtitles.borderTitle")));
			parent.getRightSubtitles()
					.setBorder(
							new TitledBorder(
									UIManager.getBorder("TitledBorder.border"),
									I18N.getHtmlText("Window.rightSubtitles.borderTitle")));

			parent.getPanelTiming()
					.getDesyncComboBox()
					.setModel(
							new DefaultComboBoxModel<String>(new String[] {
									I18N.getHtmlText("PanelTiming.left.text"),
									I18N.getHtmlText("PanelTiming.right.text"),
									I18N.getHtmlText("PanelTiming.max.text"),
									I18N.getHtmlText("PanelTiming.min.text") }));

			if (parent.getMenu() != null) {
				parent.getMenu().getAddLeftSubItem()
						.setText(I18N.getHtmlText("Menu.leftSub.text"));
				parent.getMenu().getAddRightSubItem()
						.setText(I18N.getHtmlText("Menu.rightSub.text"));
			}

		}
	}
}
