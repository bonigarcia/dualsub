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

import io.github.bonigarcia.dualsub.util.Font;
import io.github.bonigarcia.dualsub.util.I18N;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;

import net.miginfocom.swing.MigLayout;

import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.UIManager;
import javax.swing.border.Border;
import javax.swing.border.TitledBorder;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * PanelPlayer.
 * 
 * @author Boni Garcia (boni.gg@gmail.com)
 * @since 1.0.0
 */
public class PanelPlayer extends JPanel {

	private static final Logger log = LoggerFactory
			.getLogger(PanelPlayer.class);

	private static final long serialVersionUID = 1L;

	// Parent
	private DualSub parent;

	// UI Elements
	private JTextField sizePx;
	private JComboBox<String> fontComboBox;
	private JComboBox<String> sizeComboBox;

	public PanelPlayer(DualSub parent) {
		this.parent = parent;
		initialize();
	}

	private void initialize() {
		// MigLayout in an inner panel (layout problems with bordered containers)
		this.setLayout(new BorderLayout());
		JPanel content = new JPanel(new MigLayout("hidemode 3", "[][][grow][]", "[]2[]2[]"));
		content.setOpaque(false);
		this.add(content, BorderLayout.CENTER);
		this.setBorder(new TitledBorder(UIManager
				.getBorder("TitledBorder.border"), I18N
				.getHtmlText("PanelPlayer.border.text"), TitledBorder.LEADING,
				TitledBorder.TOP, null, null));
		this.setBackground(parent.getBackground());

		// Width
		JLabel lblWitdh = new JLabel(
				I18N.getHtmlText("PanelPlayer.lblWidth.text"));
		content.add(lblWitdh, "cell 0 0");
		sizePx = new JTextField();
		sizePx.setColumns(10);
		String savedWitdth = parent.getPreferences().get("width",
				parent.getProperties().getProperty("width"));
		sizePx.setText(savedWitdth);
		content.add(sizePx, "cell 1 0, w 60!");
		JLabel lblPx = new JLabel(I18N.getHtmlText("PanelPlayer.lblPx.text"));
		content.add(lblPx, "cell 2 0");

		// Font
		JLabel lblFont = new JLabel(
				I18N.getHtmlText("PanelPlayer.lblFont.text"));
		content.add(lblFont, "cell 0 1");
		fontComboBox = new JComboBox<String>();
		fontComboBox.setModel(new DefaultComboBoxModel<String>(Font
				.getFontList()));
		fontComboBox.setCursor(parent.getCursor());

		String savedFont = parent.getPreferences().get("font",
				parent.getProperties().getProperty("selectedFont"));
		if (savedFont != null) {
			fontComboBox.setSelectedItem(savedFont);
		}
		content.add(fontComboBox, "cell 1 1 3 1, growx, w 120:180");

		// Size
		JLabel lblSize = new JLabel(
				I18N.getHtmlText("PanelPlayer.lblSize.text"));
		content.add(lblSize, "cell 0 2");
		sizeComboBox = new JComboBox<String>();

		// VLC: Very small: 17pt - Small: 20pt
		// Normal: 22pt - Big: 29pt - Very big: 58pt
		sizeComboBox.setModel(new DefaultComboBoxModel<String>(Font
				.getWidthList()));
		sizeComboBox.setCursor(parent.getCursor());
		String savedSize = parent.getPreferences().get("size",
				parent.getProperties().getProperty("selectedSizeIndex"));
		if (savedSize != null) {
			sizeComboBox.setSelectedIndex(Integer.parseInt(savedSize));
		}
		content.add(sizeComboBox, "cell 1 2, w 70!");
		JLabel lblPt = new JLabel(I18N.getHtmlText("PanelPlayer.lblPt.text"));
		content.add(lblPt, "cell 2 2");

		// Help
		JButton buttonHelpSub = new JButton(new ImageIcon(
				ClassLoader.getSystemResource("img/help.png")));
		buttonHelpSub.setCursor(parent.getCursor());
		buttonHelpSub.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				HelpPlayerDialog helpPlayerDialog = parent.getHelpPlayer();
				if (helpPlayerDialog == null) {
					helpPlayerDialog = new HelpPlayerDialog(parent, true);
				}
				helpPlayerDialog.setVisible();
			}
		});
		content.add(buttonHelpSub, "cell 3 0, aligny top");

		// Borders (for debug purposes)
		if (log.isTraceEnabled()) {
			Border border = BorderFactory.createLineBorder(Color.black);
			lblWitdh.setBorder(border);
			lblFont.setBorder(border);
			lblSize.setBorder(border);
			lblPx.setBorder(border);
			lblPt.setBorder(border);
		}

	}

	public JTextField getSizePx() {
		return sizePx;
	}

	public JComboBox<String> getFontComboBox() {
		return fontComboBox;
	}

	public JComboBox<String> getSizeComboBox() {
		return sizeComboBox;
	}

}
