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

import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Rectangle;
import java.awt.Graphics;
import java.awt.GraphicsEnvironment;
import java.util.Properties;
import java.util.prefs.Preferences;

import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListCellRenderer;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JColorChooser;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.Scrollable;
import javax.swing.SpinnerNumberModel;
import javax.swing.UIManager;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.AbstractDocument;
import javax.swing.text.AttributeSet;
import javax.swing.text.BadLocationException;
import javax.swing.text.DocumentFilter;

import io.github.bonigarcia.dualsub.gui.ScreenView.Mode;
import io.github.bonigarcia.dualsub.srt.DesyncMode;
import io.github.bonigarcia.dualsub.srt.DualSrt;
import io.github.bonigarcia.dualsub.srt.MergeOptions;
import io.github.bonigarcia.dualsub.srt.OutputFormat;
import io.github.bonigarcia.dualsub.srt.Synchronizer;
import io.github.bonigarcia.dualsub.util.I18N;
import net.miginfocom.swing.MigLayout;

/**
 * Options of the merge, in three cards (layout, timing, and output), with
 * the same options and names as DualSub online. The values are kept in the
 * user preferences, except the delays.
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
class OptionsPanel extends JPanel implements Scrollable {

	private static final long serialVersionUID = 1L;

	private static final String PREFIX = "ui.";

	private static final Color DEFAULT_TOP_COLOR = Color.WHITE;
	private static final Color DEFAULT_BOTTOM_COLOR = new Color(0xffd966);

	/** Encodings of the output (only for SRT). */
	static final String[] OUTPUT_ENCODINGS = { DualSrt.UTF8_BOM, "UTF-8",
			"UTF-16LE", "windows-1252", "ISO-8859-1", "ISO-8859-15",
			"windows-1250", "ISO-8859-2", "windows-1251", "KOI8-R",
			"windows-1253", "windows-1254", "windows-1255", "windows-1256",
			"windows-1257", "windows-1258", "windows-874" };

	private static final DesyncMode[] STRATEGIES = { DesyncMode.AUTO,
			DesyncMode.MAX, DesyncMode.MIN, DesyncMode.LEFT,
			DesyncMode.RIGHT };

	private final Preferences preferences;
	private final Runnable onChange;
	private boolean loading;

	// Layout
	private final JComboBox<Mode> layout = new JComboBox<Mode>(Mode.values());
	private final JCheckBox useTopColor = new JCheckBox();
	private final ColorButton topColor = new ColorButton(DEFAULT_TOP_COLOR);
	private final JCheckBox useBottomColor = new JCheckBox();
	private final ColorButton bottomColor = new ColorButton(
			DEFAULT_BOTTOM_COLOR);
	private final JCheckBox joinLines = new JCheckBox();
	private final JCheckBox keepPosition = new JCheckBox();
	private final JCheckBox separator = new JCheckBox();
	private final JTextField separatorChar = new JTextField(3);
	private final JSpinner width = spinner(720, 200, 4000, 10);
	private final JComboBox<String> fontFamily = new JComboBox<String>();
	private final JSpinner fontSize = spinner(25, 8, 60, 1);
	private final JCheckBox hardSpace = new JCheckBox();
	private final JLabel widthLabel = new JLabel();
	private final JLabel fontLabel = new JLabel();
	private final JLabel fontSizeLabel = new JLabel();

	// Timing
	private final JSpinner persistence = new JSpinner(
			new SpinnerNumberModel(1.0, 0.0, 10.0, 0.5));
	private final JCheckBox progressive = new JCheckBox();
	private final JSpinner delayTop = spinner(0, -3600000, 3600000, 100);
	private final JSpinner delayBottom = spinner(0, -3600000, 3600000, 100);
	private final JButton estimate = new JButton();
	private final JLabel estimateNote = Ui.hint("");
	private final JButton advancedToggle = Ui.link("");
	private final JPanel advanced = new JPanel(
			new MigLayout("insets 0, wrap 2, hidemode 3", "[grow,fill][90!]",
					"[]4[]"));
	private final JComboBox<DesyncMode> strategy = new JComboBox<DesyncMode>(
			STRATEGIES);
	private final JSpinner snap = spinner(Synchronizer.SNAP, 0, 3000, 50);
	private final JSpinner minDuration = spinner(Synchronizer.MIN_DURATION, 0,
			3000, 50);
	private final JSpinner gap = spinner(20, 0, 1000, 10);

	// Output
	private final JComboBox<OutputFormat> format = new JComboBox<OutputFormat>(
			OutputFormat.values());
	private final JComboBox<String> outEncoding = new JComboBox<String>(
			OUTPUT_ENCODINGS);
	private final JCheckBox signature = new JCheckBox();
	private final JButton reset = Ui.link("");

	OptionsPanel(Preferences preferences, Runnable onChange) {
		super(new MigLayout("insets 0, wrap 1, fillx, gap 0 10",
				"[grow,fill]", "[][][]"));
		this.preferences = preferences;
		this.onChange = onChange;
		setOpaque(false);
		add(layoutCard());
		add(timingCard());
		add(outputCard());
		load();
		listen();
		updateVisibility();
	}

	// ------------------------------------------------------------- cards

	private JPanel layoutCard() {
		JPanel card = Ui.card("wrap 2, hidemode 3, insets 11 13 11 13, gapy 6",
				"[grow,fill,40:pref]8[]", "");
		card.add(Ui.title(I18N.getText("ui.layoutTitle")), "span 2");
		card.add(new JLabel(I18N.getText("ui.layout")));
		layout.setRenderer(new DefaultListCellRenderer() {
			private static final long serialVersionUID = 1L;

			@Override
			public Component getListCellRendererComponent(JList<?> list,
					Object value, int index, boolean isSelected,
					boolean cellHasFocus) {
				String key = value == Mode.SIDE ? "ui.layoutSide"
						: value == Mode.SCREEN ? "ui.layoutScreen"
								: "ui.layoutStacked";
				return super.getListCellRendererComponent(list,
						I18N.getText(key), index, isSelected, cellHasFocus);
			}
		});
		card.add(layout, "w 245!, right");

		card.add(new JLabel(I18N.getText("ui.colors")));
		JPanel colors = new JPanel(new MigLayout("insets 0, gap 2",
				"[][][]10[][][]", ""));
		colors.setOpaque(false);
		useTopColor.setToolTipText(I18N.getText("ui.useColor"));
		useBottomColor.setToolTipText(I18N.getText("ui.useColor"));
		topColor.setToolTipText(I18N.getText("ui.sub1"));
		bottomColor.setToolTipText(I18N.getText("ui.sub2"));
		colors.add(useTopColor);
		colors.add(topColor);
		colors.add(new JLabel(new Ui.Badge(1, 18)));
		colors.add(useBottomColor);
		colors.add(bottomColor);
		colors.add(new JLabel(new Ui.Badge(2, 18)));
		card.add(colors, "right");

		joinLines.setText(I18N.getText("ui.joinLines"));
		card.add(joinLines, "span 2");
		keepPosition.setText(wrap(I18N.getText("ui.keepPosition"), 280));
		card.add(keepPosition, "span 2, wmin 0");
		separator.setText(I18N.getText("ui.separator"));
		((AbstractDocument) separatorChar.getDocument())
				.setDocumentFilter(new MaxLength(3));
		separatorChar.setHorizontalAlignment(JTextField.CENTER);
		card.add(separator);
		card.add(separatorChar, "w 50!, right");

		widthLabel.setText(I18N.getText("ui.width"));
		card.add(widthLabel);
		card.add(width, "w 90!, right");
		fontLabel.setText(I18N.getText("ui.font"));
		fontFamily.setEditable(true);
		fontFamily.setModel(new DefaultComboBoxModel<String>(
				GraphicsEnvironment.getLocalGraphicsEnvironment()
						.getAvailableFontFamilyNames()));
		card.add(fontLabel);
		card.add(fontFamily, "w 140!, right");
		fontSizeLabel.setText(I18N.getText("ui.fontSize"));
		card.add(fontSizeLabel);
		card.add(fontSize, "w 90!, right");
		hardSpace.setText(I18N.getText("ui.hardSpace"));
		card.add(hardSpace, "span 2");
		return card;
	}

	private JPanel timingCard() {
		JPanel card = Ui.card("wrap 2, hidemode 3, insets 11 13 11 13, gapy 6",
				"[grow,fill,40:pref]8[]", "");
		card.add(Ui.title(I18N.getText("ui.timingTitle")), "span 2");
		card.add(new JLabel(I18N.getText("ui.persistence")));
		card.add(persistence, "w 90!, right");
		progressive.setText(I18N.getText("ui.progressive"));
		card.add(progressive, "span 2");
		card.add(new JLabel(I18N.getText("ui.offset1")));
		card.add(delayTop, "w 90!, right");
		card.add(new JLabel(I18N.getText("ui.offset2")));
		card.add(delayBottom, "w 90!, right");
		estimate.setText(I18N.getText("ui.estimate"));
		estimate.setCursor(Ui.HAND);
		card.add(estimate, "span 2, growx");
		estimateNote.setVisible(false);
		card.add(estimateNote, "span 2, wmin 0");

		card.add(advancedToggle, "span 2, left");
		strategy.setRenderer(new DefaultListCellRenderer() {
			private static final long serialVersionUID = 1L;

			@Override
			public Component getListCellRendererComponent(JList<?> list,
					Object value, int index, boolean isSelected,
					boolean cellHasFocus) {
				return super.getListCellRendererComponent(list,
						I18N.getText(strategyKey((DesyncMode) value)), index,
						isSelected, cellHasFocus);
			}
		});
		advanced.setOpaque(false);
		advanced.add(new JLabel(wrap(I18N.getText("ui.strategy"), 310)),
				"span 2, wmin 0");
		advanced.add(strategy, "span 2, growx");
		advanced.add(new JLabel(I18N.getText("ui.snap")));
		advanced.add(snap);
		advanced.add(new JLabel(I18N.getText("ui.minDuration")));
		advanced.add(minDuration);
		advanced.add(new JLabel(I18N.getText("ui.gap")));
		advanced.add(gap);
		advanced.setVisible(false);
		card.add(advanced, "span 2, growx");
		advancedToggle.addActionListener(e -> {
			advanced.setVisible(!advanced.isVisible());
			updateAdvancedToggle();
			revalidate();
		});
		updateAdvancedToggle();
		return card;
	}

	private JPanel outputCard() {
		JPanel card = Ui.card("wrap 2, hidemode 3, insets 11 13 11 13, gapy 6",
				"[grow,fill,40:pref]8[]", "");
		card.add(Ui.title(I18N.getText("ui.outputTitle")), "span 2");
		card.add(new JLabel(I18N.getText("ui.format")));
		format.setRenderer(new DefaultListCellRenderer() {
			private static final long serialVersionUID = 1L;

			@Override
			public Component getListCellRendererComponent(JList<?> list,
					Object value, int index, boolean isSelected,
					boolean cellHasFocus) {
				String text = value == OutputFormat.VTT ? "WebVTT"
						: String.valueOf(value);
				return super.getListCellRendererComponent(list, text, index,
						isSelected, cellHasFocus);
			}
		});
		card.add(format, "w 140!, right");
		card.add(new JLabel(I18N.getText("ui.outEncoding")));
		outEncoding.setRenderer(new DefaultListCellRenderer() {
			private static final long serialVersionUID = 1L;

			@Override
			public Component getListCellRendererComponent(JList<?> list,
					Object value, int index, boolean isSelected,
					boolean cellHasFocus) {
				String text = DualSrt.UTF8_BOM.equals(value) ? "UTF-8 (BOM)"
						: String.valueOf(value);
				return super.getListCellRendererComponent(list, text, index,
						isSelected, cellHasFocus);
			}
		});
		card.add(outEncoding, "w 140!, right");
		signature.setText(I18N.getText("ui.signature"));
		card.add(signature, "span 2");
		reset.setText(I18N.getText("ui.reset"));
		reset.addActionListener(e -> {
			defaults();
			estimateNote.setVisible(false);
			changed();
		});
		card.add(reset, "span 2, left");
		return card;
	}

	private void updateAdvancedToggle() {
		advancedToggle.setText((advanced.isVisible() ? "\u25BE " : "\u25B8 ")
				+ I18N.getText("ui.advanced"));
	}

	static String strategyKey(DesyncMode mode) {
		switch (mode) {
		case MAX:
			return "ui.strategyMax";
		case MIN:
			return "ui.strategyMin";
		case LEFT:
			return "ui.strategyTop";
		case RIGHT:
			return "ui.strategyBottom";
		default:
			return "ui.strategyAuto";
		}
	}

	// ------------------------------------------------------------- values

	private void defaults() {
		loading = true;
		layout.setSelectedItem(Mode.STACKED);
		useTopColor.setSelected(false);
		topColor.setColor(DEFAULT_TOP_COLOR);
		useBottomColor.setSelected(true);
		bottomColor.setColor(DEFAULT_BOTTOM_COLOR);
		joinLines.setSelected(true);
		keepPosition.setSelected(false);
		separator.setSelected(false);
		separatorChar.setText(".");
		width.setValue(720);
		fontFamily.setSelectedItem("Arial");
		fontSize.setValue(25);
		hardSpace.setSelected(false);
		persistence.setValue(1.0);
		progressive.setSelected(true);
		delayTop.setValue(0);
		delayBottom.setValue(0);
		strategy.setSelectedItem(DesyncMode.AUTO);
		snap.setValue(Synchronizer.SNAP);
		minDuration.setValue(Synchronizer.MIN_DURATION);
		gap.setValue(20);
		format.setSelectedItem(OutputFormat.SRT);
		outEncoding.setSelectedItem(DualSrt.UTF8_BOM);
		signature.setSelected(true);
		loading = false;
		updateVisibility();
	}

	private void load() {
		defaults();
		loading = true;
		Preferences p = preferences;
		layout.setSelectedItem(enumValue(Mode.class, p.get(PREFIX + "layout",
				null), Mode.STACKED));
		useTopColor.setSelected(p.getBoolean(PREFIX + "useTopColor", false));
		topColor.setColor(Ui.fromHex(p.get(PREFIX + "topColor", ""),
				DEFAULT_TOP_COLOR));
		useBottomColor
				.setSelected(p.getBoolean(PREFIX + "useBottomColor", true));
		bottomColor.setColor(Ui.fromHex(p.get(PREFIX + "bottomColor", ""),
				DEFAULT_BOTTOM_COLOR));
		joinLines.setSelected(p.getBoolean(PREFIX + "joinLines", true));
		keepPosition.setSelected(p.getBoolean(PREFIX + "keepPosition", false));
		separator.setSelected(p.getBoolean(PREFIX + "separator", false));
		separatorChar.setText(p.get(PREFIX + "separatorChar", "."));
		width.setValue(p.getInt(PREFIX + "width", 720));
		fontFamily.setSelectedItem(p.get(PREFIX + "fontFamily", "Arial"));
		fontSize.setValue(p.getInt(PREFIX + "fontSize", 25));
		hardSpace.setSelected(p.getBoolean(PREFIX + "hardSpace", false));
		persistence.setValue(p.getDouble(PREFIX + "persistence", 1.0));
		progressive.setSelected(p.getBoolean(PREFIX + "progressive", true));
		strategy.setSelectedItem(enumValue(DesyncMode.class,
				p.get(PREFIX + "strategy", null), DesyncMode.AUTO));
		snap.setValue(p.getInt(PREFIX + "snap", Synchronizer.SNAP));
		minDuration.setValue(
				p.getInt(PREFIX + "minDuration", Synchronizer.MIN_DURATION));
		gap.setValue(p.getInt(PREFIX + "gap", 20));
		format.setSelectedItem(enumValue(OutputFormat.class,
				p.get(PREFIX + "format", null), OutputFormat.SRT));
		String encoding = p.get(PREFIX + "outEncoding", DualSrt.UTF8_BOM);
		if (!p.getBoolean(PREFIX + "bomDefault", false)
				&& "UTF-8".equals(encoding)) {
			// UTF-8 was the default before UTF-8 with BOM (TVs need the BOM
			// to recognize UTF-8)
			encoding = DualSrt.UTF8_BOM;
		}
		outEncoding.setSelectedItem(encoding);
		signature.setSelected(p.getBoolean(PREFIX + "signature", true));
		loading = false;
	}

	private void save() {
		Preferences p = preferences;
		p.put(PREFIX + "layout", getMode().name());
		p.putBoolean(PREFIX + "useTopColor", useTopColor.isSelected());
		p.put(PREFIX + "topColor", Ui.toHex(topColor.getColor()));
		p.putBoolean(PREFIX + "useBottomColor", useBottomColor.isSelected());
		p.put(PREFIX + "bottomColor", Ui.toHex(bottomColor.getColor()));
		p.putBoolean(PREFIX + "joinLines", joinLines.isSelected());
		p.putBoolean(PREFIX + "keepPosition", keepPosition.isSelected());
		p.putBoolean(PREFIX + "separator", separator.isSelected());
		p.put(PREFIX + "separatorChar", separatorChar.getText());
		p.putInt(PREFIX + "width", getPlayerWidth());
		p.put(PREFIX + "fontFamily", getFontFamily());
		p.putInt(PREFIX + "fontSize", getFontSize());
		p.putBoolean(PREFIX + "hardSpace", hardSpace.isSelected());
		p.putDouble(PREFIX + "persistence",
				((Number) persistence.getValue()).doubleValue());
		p.putBoolean(PREFIX + "progressive", progressive.isSelected());
		p.put(PREFIX + "strategy", getStrategy().name());
		p.putInt(PREFIX + "snap", intValue(snap));
		p.putInt(PREFIX + "minDuration", intValue(minDuration));
		p.putInt(PREFIX + "gap", intValue(gap));
		p.put(PREFIX + "format", ((OutputFormat) format.getSelectedItem())
				.name());
		p.put(PREFIX + "outEncoding", getCharset());
		p.putBoolean(PREFIX + "bomDefault", true);
		p.putBoolean(PREFIX + "signature", signature.isSelected());
	}

	private static <E extends Enum<E>> E enumValue(Class<E> type, String name,
			E fallback) {
		try {
			return name == null ? fallback : Enum.valueOf(type, name);
		} catch (IllegalArgumentException e) {
			return fallback;
		}
	}

	private void listen() {
		for (JComponent c : new JComponent[] { layout, useTopColor,
				useBottomColor, joinLines, keepPosition, separator, fontFamily,
				hardSpace, progressive, strategy, format, outEncoding,
				signature }) {
			if (c instanceof JComboBox) {
				((JComboBox<?>) c).addActionListener(e -> changed());
			} else if (c instanceof JCheckBox) {
				((JCheckBox) c).addActionListener(e -> changed());
			}
		}
		for (JSpinner s : new JSpinner[] { width, fontSize, persistence,
				delayTop, delayBottom, snap, minDuration, gap }) {
			s.addChangeListener(e -> changed());
		}
		separatorChar.getDocument().addDocumentListener(new DocumentListener() {
			@Override
			public void insertUpdate(DocumentEvent e) {
				changed();
			}

			@Override
			public void removeUpdate(DocumentEvent e) {
				changed();
			}

			@Override
			public void changedUpdate(DocumentEvent e) {
				changed();
			}
		});
		topColor.addActionListener(e -> {
			if (topColor.choose(this, I18N.getText("ui.sub1"))) {
				useTopColor.setSelected(true);
				changed();
			}
		});
		bottomColor.addActionListener(e -> {
			if (bottomColor.choose(this, I18N.getText("ui.sub2"))) {
				useBottomColor.setSelected(true);
				changed();
			}
		});
	}

	private void changed() {
		if (loading) {
			return;
		}
		updateVisibility();
		save();
		onChange.run();
	}

	private void updateVisibility() {
		Mode mode = getMode();
		boolean stacked = mode == Mode.STACKED;
		boolean side = mode == Mode.SIDE;
		boolean screen = mode == Mode.SCREEN;
		joinLines.setVisible(stacked);
		keepPosition.setVisible(stacked);
		separator.setVisible(!screen);
		separatorChar.setVisible(!screen);
		separatorChar.setEnabled(separator.isSelected());
		widthLabel.setVisible(side);
		width.setVisible(side);
		hardSpace.setVisible(side);
		if (screen && format.getSelectedItem() != OutputFormat.ASS) {
			boolean wasLoading = loading;
			loading = true;
			format.setSelectedItem(OutputFormat.ASS);
			loading = wasLoading;
		}
		format.setEnabled(!screen);
		boolean font = side || screen
				|| format.getSelectedItem() == OutputFormat.ASS;
		fontLabel.setVisible(font);
		fontFamily.setVisible(font);
		fontSizeLabel.setVisible(font);
		fontSize.setVisible(font);
		topColor.setEnabled(useTopColor.isSelected());
		bottomColor.setEnabled(useBottomColor.isSelected());
		outEncoding.setEnabled(format.getSelectedItem() == OutputFormat.SRT);
		revalidate();
		repaint();
	}

	// ------------------------------------------------------------- getters

	Mode getMode() {
		return (Mode) layout.getSelectedItem();
	}

	Color getTopColor() {
		return useTopColor.isSelected() ? topColor.getColor() : null;
	}

	Color getBottomColor() {
		return useBottomColor.isSelected() ? bottomColor.getColor() : null;
	}

	boolean isKeepPosition() {
		return getMode() == Mode.STACKED && keepPosition.isSelected();
	}

	/** @return separator, or null if none */
	String getSeparator() {
		if (!separator.isSelected() || getMode() == Mode.SCREEN) {
			return null;
		}
		String text = separatorChar.getText();
		return text.isEmpty() ? " " : text;
	}

	int getPlayerWidth() {
		return intValue(width);
	}

	String getFontFamily() {
		Object font = fontFamily.getEditor().getItem();
		String name = font == null ? "" : font.toString().trim();
		return name.isEmpty() ? "Arial" : name;
	}

	int getFontSize() {
		return intValue(fontSize);
	}

	long getDelayTop() {
		return intValue(delayTop);
	}

	long getDelayBottom() {
		return intValue(delayBottom);
	}

	DesyncMode getStrategy() {
		return (DesyncMode) strategy.getSelectedItem();
	}

	OutputFormat getFormat() {
		return getMode() == Mode.SCREEN ? OutputFormat.ASS
				: (OutputFormat) format.getSelectedItem();
	}

	String getCharset() {
		return (String) outEncoding.getSelectedItem();
	}

	JButton getEstimateButton() {
		return estimate;
	}

	void setEstimateEnabled(boolean enabled) {
		estimate.setEnabled(enabled);
	}

	/** Sets the delay of subtitle 2 (e.g. after estimating it). */
	void setDelayBottom(long millis, String note) {
		delayBottom.setValue((int) millis);
		estimateNote.setText(wrap(note, 310));
		estimateNote.setVisible(true);
	}

	/**
	 * Swaps the delays and colors of both subtitles (they follow their
	 * subtitle).
	 */
	void swap() {
		loading = true;
		Object d = delayTop.getValue();
		delayTop.setValue(delayBottom.getValue());
		delayBottom.setValue(d);
		Color c = topColor.getColor();
		topColor.setColor(bottomColor.getColor());
		bottomColor.setColor(c);
		boolean u = useTopColor.isSelected();
		useTopColor.setSelected(useBottomColor.isSelected());
		useBottomColor.setSelected(u);
		loading = false;
		updateVisibility();
		save();
	}

	/**
	 * Options of the merge for the current values.
	 *
	 * @param properties
	 *            default properties of DualSub
	 * @param translate
	 *            true if one of the subtitles is a translation
	 * @param merge
	 *            false if there is only one subtitle
	 */
	MergeOptions toMergeOptions(Properties properties, boolean translate,
			boolean merge) {
		Mode mode = getMode();
		MergeOptions options = new MergeOptions(
				new FontMeasurer(getFontFamily(), getFontSize()))
				.properties(properties).width(getPlayerWidth())
				.paddingSpace(!hardSpace.isSelected())
				.separator(getSeparator()).horizontal(mode != Mode.SIDE)
				.colors(hex(getTopColor()), hex(getBottomColor()))
				.joinLines(joinLines.isSelected())
				.keepPosition(isKeepPosition()).desync(getStrategy())
				.snap(intValue(snap)).minDuration(intValue(minDuration))
				.gap(intValue(gap)).charset(getCharset())
				.format(getFormat()).signature(signature.isSelected())
				.playerFont(getFontFamily(), getFontSize())
				.translation(translate, merge).screen(mode == Mode.SCREEN);
		double seconds = ((Number) persistence.getValue()).doubleValue();
		if (seconds > 0) {
			options.extension((int) Math.round(seconds * 1000),
					progressive.isSelected());
		}
		return options;
	}

	/** HTML text wrapped at the given width (so its height is right). */
	static String wrap(String text, int width) {
		return "<html><p style='width:" + width + "'>" + text
				+ "</p></html>";
	}

	private static String hex(Color color) {
		return color == null ? null : Ui.toHex(color);
	}

	private static JSpinner spinner(int value, int min, int max, int step) {
		return new JSpinner(new SpinnerNumberModel(value, min, max, step));
	}

	private static int intValue(JSpinner spinner) {
		return ((Number) spinner.getValue()).intValue();
	}

	// ------------------------------------------------------------- scroll

	@Override
	public Dimension getPreferredScrollableViewportSize() {
		return getPreferredSize();
	}

	@Override
	public int getScrollableUnitIncrement(Rectangle visibleRect,
			int orientation, int direction) {
		return 16;
	}

	@Override
	public int getScrollableBlockIncrement(Rectangle visibleRect,
			int orientation, int direction) {
		return visibleRect.height;
	}

	@Override
	public boolean getScrollableTracksViewportWidth() {
		return true;
	}

	@Override
	public boolean getScrollableTracksViewportHeight() {
		return false;
	}

	// ------------------------------------------------------------- helpers

	/** Button that shows a color and lets the user choose another one. */
	private static final class ColorButton extends JButton {
		private static final long serialVersionUID = 1L;
		private Color color;

		ColorButton(Color color) {
			this.color = color;
			setCursor(Ui.HAND);
			setFocusable(false);
			setIcon(new Icon() {
				@Override
				public void paintIcon(Component c, Graphics g, int x, int y) {
					Color fill = ColorButton.this.color;
					if (!c.isEnabled()) {
						fill = new Color(fill.getRed(), fill.getGreen(),
								fill.getBlue(), 90);
					}
					g.setColor(fill);
					g.fillRect(x, y, getIconWidth(), getIconHeight());
					g.setColor(UIManager.getColor("Component.borderColor"));
					g.drawRect(x, y, getIconWidth() - 1, getIconHeight() - 1);
				}

				@Override
				public int getIconWidth() {
					return 22;
				}

				@Override
				public int getIconHeight() {
					return 14;
				}
			});
		}

		Color getColor() {
			return color;
		}

		void setColor(Color color) {
			this.color = color;
			repaint();
		}

		boolean choose(Component parent, String title) {
			Color chosen = JColorChooser.showDialog(parent, title, color);
			if (chosen != null) {
				setColor(chosen);
				return true;
			}
			return false;
		}
	}

	/** Limits the length of a text field. */
	private static final class MaxLength extends DocumentFilter {
		private final int max;

		MaxLength(int max) {
			this.max = max;
		}

		@Override
		public void insertString(FilterBypass fb, int offset, String text,
				AttributeSet attr) throws BadLocationException {
			replace(fb, offset, 0, text, attr);
		}

		@Override
		public void replace(FilterBypass fb, int offset, int length,
				String text, AttributeSet attrs) throws BadLocationException {
			int current = fb.getDocument().getLength();
			String insert = text == null ? "" : text;
			int room = max - (current - length);
			if (insert.length() > room) {
				insert = insert.substring(0, Math.max(0, room));
			}
			super.replace(fb, offset, length, insert, attrs);
		}
	}

}
