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

import java.awt.Color;
import net.miginfocom.layout.PlatformDefaults;
import net.miginfocom.swing.MigLayout;
import javax.swing.JPanel;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Toolkit;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.util.Properties;
import java.util.prefs.Preferences;

import javax.swing.DefaultListModel;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JList;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.border.TitledBorder;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;

import io.github.bonigarcia.dualsub.util.Charset;
import io.github.bonigarcia.dualsub.util.Font;
import io.github.bonigarcia.dualsub.util.I18N;

/**
 * DualSub.
 * 
 * @author Boni Garcia (boni.gg@gmail.com)
 * @since 1.0.0
 */
public class DualSub {

	private static final Logger log = LoggerFactory.getLogger(DualSub.class);

	// Preferences and Properties
	private Preferences preferences;
	private Properties properties;

	// UI Elements
	private JFrame frame;
	private JList<File> leftSubtitles;
	private JList<File> rightSubtitles;
	private JTextField outputFolder;
	private Splash splash;
	private Cursor cursor;
	private MergeButtonListener mergeButtonListener;
	private AddFileListener leftFileListener;
	private AddFileListener rightFileListener;
	private AddFolderListener folderListener;
	private Menu menu;
	private JProgressBar progressBar;
	private Color background;

	// Colors of the subtitles (e.g. "#ffff00"), null for no color
	private String leftColor;
	private String rightColor;
	private JButton mergeButton;

	// Panels (options)
	private PanelTiming panelTiming;
	private PanelPlayer panelPlayer;
	private PanelOutput panelOutput;
	private PanelTranslation panelTranslation;

	// Dialogs
	private ExceptionDialog exception;
	private HelpPlayerDialog helpPlayer;
	private HelpTimingDialog helpTiming;
	private HelpOutputDialog helpOutput;
	private HelpTranslationDialog helpTranslation;
	private HelpSubtitlesDialog helpSubtitles;
	private KeyTranslationDialog keyTranslationDialog;

	/**
	 * Create the GUI.
	 * 
	 * @throws IOException
	 */
	public DualSub() throws IOException {
		// Look and feel
		try {
			if (isDarkTheme(Preferences.userNodeForPackage(DualSub.class))) {
				FlatDarkLaf.setup();
			} else {
				FlatLightLaf.setup();
			}
			// HTML labels do not support baseline alignment
			PlatformDefaults.setDefaultRowAlignmentBaseline(false);
			UIManager.put("TitlePane.unifiedBackground", true);
			UIManager.put("Component.arc", 6);
			UIManager.put("Button.arc", 6);
		} catch (Exception e) {
			log.warn(e.getMessage());
		}

		splash = new Splash(ClassLoader.getSystemResource("img/splash.png"));
		cursor = new Cursor(Cursor.HAND_CURSOR);

		loadProperties();

		// Default language
		String locale = preferences.get("locale",
				properties.getProperty("locale"));
		if (!locale.isEmpty()) {
			I18N.setLocale(locale);
		}

		initialize();

		menu = new Menu(this, locale);
		menu.addMenu(leftFileListener, rightFileListener, folderListener,
				mergeButtonListener);
		showFrame();
	}

	public static final String THEME_PREFERENCE = "theme";
	public static final String THEME_LIGHT = "light";
	public static final String THEME_DARK = "dark";

	public static boolean isDarkTheme(Preferences preferences) {
		return THEME_DARK.equals(preferences.get(THEME_PREFERENCE, THEME_LIGHT));
	}

	public void close() {
		frame.dispose();
	}

	private void loadProperties() throws IOException {
		// Load properties
		properties = new Properties();
		InputStream inputStream = Thread.currentThread().getContextClassLoader()
				.getResourceAsStream("dualsub.properties");
		Reader reader = new InputStreamReader(inputStream, Charset.ISO88591);
		properties.load(reader);
		Font.setProperties(properties);

		// Instantiate preferences
		preferences = Preferences.userNodeForPackage(DualSub.class);
	}

	/**
	 * Initialize the contents of the frame.
	 */
	private void initialize() {
		frame = new JFrame();
		background = UIManager.getColor("Panel.background");
		Container content = frame.getContentPane();
		content.setBackground(background);
		content.setLayout(new MigLayout("insets 10 10 12 10, fill, hidemode 0",
				"[][grow,fill,sg list][][grow,fill,sg list][]",
				"[grow,fill][][][]"));

		// Alert initialization
		Alert.setFrame(frame);

		// Progress bar
		progressBar = new JProgressBar();
		progressBar.setIndeterminate(true);
		progressBar.setBackground(background);
		progressBar.setVisible(false);

		// Left subtitles
		JScrollPane leftSubtitlesScroll = new JScrollPane();
		leftSubtitles = new JList<File>(new DefaultListModel<File>());
		leftSubtitles.addKeyListener(new KeyAdapter() {
			public void keyPressed(KeyEvent key) {
				if (key.getKeyCode() == KeyEvent.VK_DELETE) {
					Validator.deleteSelected(leftSubtitles);
				}
			}
		});
		leftSubtitles.setCellRenderer(new FileCellRenderer());
		leftSubtitles.setDragEnabled(true);
		leftSubtitles.setDropMode(javax.swing.DropMode.INSERT);
		leftSubtitles.setBorder(
				new TitledBorder(UIManager.getBorder("TitledBorder.border"),
						I18N.getHtmlText("Window.leftSubtitles.borderTitle")));
		String leftColor = preferences.get("leftColor", "");
		if (leftColor != null && !leftColor.isEmpty()) {
			leftSubtitles.setBackground(Color.decode(leftColor));
			this.leftColor = leftColor;
		}
		leftSubtitlesScroll.setViewportView(leftSubtitles);

		// Right subtitles
		JScrollPane rightSubtitlesScroll = new JScrollPane();
		rightSubtitles = new JList<File>(new DefaultListModel<File>());
		rightSubtitles.addKeyListener(new KeyAdapter() {
			public void keyPressed(KeyEvent key) {
				if (key.getKeyCode() == KeyEvent.VK_DELETE) {
					Validator.deleteSelected(rightSubtitles);
				}
			}
		});
		rightSubtitles.setCellRenderer(new FileCellRenderer());
		rightSubtitles.setDragEnabled(true);
		rightSubtitles.setDropMode(javax.swing.DropMode.INSERT);
		rightSubtitles.setBorder(
				new TitledBorder(UIManager.getBorder("TitledBorder.border"),
						I18N.getHtmlText("Window.rightSubtitles.borderTitle")));
		String rightColor = preferences.get("rightColor", "");
		if (rightColor != null && !rightColor.isEmpty()) {
			rightSubtitles.setBackground(Color.decode(rightColor));
			this.rightColor = rightColor;
		}
		rightSubtitlesScroll.setViewportView(rightSubtitles);

		// Drag and drop (SRT and MKV files)
		leftSubtitles.setTransferHandler(new ListTransferHandler(frame,
				leftSubtitles, rightSubtitles, true));
		rightSubtitles.setTransferHandler(new ListTransferHandler(frame,
				leftSubtitles, rightSubtitles, false));

		// Output folder
		JButton outputFolderButton = new JButton(
				I18N.getHtmlText("Window.outputFolderButton.text"));
		outputFolderButton.setCursor(cursor);
		outputFolder = new JTextField();
		outputFolder.setColumns(10);
		outputFolder.setText(
				preferences.get("output", properties.getProperty("output")));
		folderListener = new AddFolderListener(frame, outputFolder);
		outputFolderButton.addActionListener(folderListener);

		// Left buttons
		leftFileListener = new AddFileListener(frame, leftSubtitles,
				rightSubtitles, true);
		LateralButtons leftButtons = new LateralButtons(cursor, frame,
				leftSubtitles, leftFileListener);

		// Right buttons
		rightFileListener = new AddFileListener(frame, leftSubtitles,
				rightSubtitles, false);
		LateralButtons rightButtons = new LateralButtons(cursor, frame,
				rightSubtitles, rightFileListener);

		// Color Buttons
		ColorButtons colorButtons = new ColorButtons(this, cursor,
				leftSubtitles, rightSubtitles);

		// Merge Button
		mergeButton = new JButton(I18N.getHtmlText("Window.mergeButton.text"));
		mergeButtonListener = new MergeButtonListener(this);
		mergeButton.addActionListener(mergeButtonListener);
		mergeButton.setCursor(cursor);

		// Timing panel
		panelTiming = new PanelTiming(this);

		// Player panel
		panelPlayer = new PanelPlayer(this);

		// Output panel
		panelOutput = new PanelOutput(this);

		// Translation panel
		panelTranslation = new PanelTranslation(this);

		// Help
		JButton buttonHelpSub = new JButton(
				new ImageIcon(ClassLoader.getSystemResource("img/help.png")));
		buttonHelpSub.setCursor(cursor);
		final DualSub top = this;
		buttonHelpSub.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				HelpSubtitlesDialog helpSubtitlesDialog = getHelpSubtitles();
				if (helpSubtitlesDialog == null) {
					helpSubtitlesDialog = new HelpSubtitlesDialog(top, true);
				}
				helpSubtitlesDialog.setVisible();
			}
		});

		// Center column: help, merge button, progress bar, and colors
		JPanel center = new JPanel(new MigLayout(
				"insets 0, wrap 2, hidemode 0", "[center][center]",
				"push[]4[]2[]8[]push"));
		center.setOpaque(false);
		center.add(buttonHelpSub, "span 2");
		center.add(mergeButton, "span 2, growx");
		center.add(progressBar, "span 2, growx, h 8!");
		center.add(colorButtons.getColorButtonLeft());
		center.add(colorButtons.getColorButtonRight());

		// Settings panels
		JPanel settings = new JPanel(new MigLayout("insets 0, fill",
				"[grow,fill,sg half]8[grow,fill,sg half]", "[fill]6[fill]"));
		settings.setOpaque(false);
		settings.add(panelPlayer);
		settings.add(panelTiming, "wrap");
		settings.add(panelOutput);
		settings.add(panelTranslation);

		content.add(leftButtons.getPanel(), "cell 0 0, aligny center");
		content.add(leftSubtitlesScroll, "cell 1 0, h 130:160, wmin 200");
		content.add(center, "cell 2 0, growy");
		content.add(rightSubtitlesScroll, "cell 3 0, h 130:160, wmin 200");
		content.add(rightButtons.getPanel(), "cell 4 0, aligny center");
		content.add(outputFolderButton, "cell 1 1 3 1, split 2, gaptop 8");
		content.add(outputFolder, "growx, gaptop 8");
		content.add(settings, "cell 1 2 3 1, gaptop 8");

		// Frame
		frame.setResizable(true);
		frame.setIconImage(
				new ImageIcon(ClassLoader.getSystemResource("img/dualsub.png"))
						.getImage());
		frame.setTitle(I18N.getText("Window.name.text"));
		frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
		frame.addWindowListener(new ExitListener(this));

	}

	private void showFrame() {
		if (!frame.isVisible()) {
			frame.pack();
			// Second pack: HTML labels compute their height from their width
			frame.pack();
			frame.setMinimumSize(frame.getSize());
			Dimension dim = Toolkit.getDefaultToolkit().getScreenSize();
			frame.setLocation((dim.width - frame.getWidth()) / 2,
					(dim.height - frame.getHeight()) / 2);
			splash.setVisible(false);
			frame.setVisible(true);
			frame.requestFocus();
		}
	}

	public JFrame getFrame() {
		return frame;
	}

	public PanelTiming getPanelTiming() {
		return panelTiming;
	}

	public PanelPlayer getPanelPlayer() {
		return panelPlayer;
	}

	public PanelOutput getPanelOutput() {
		return panelOutput;
	}

	public PanelTranslation getPanelTranslation() {
		return panelTranslation;
	}

	public Preferences getPreferences() {
		return preferences;
	}

	public Properties getProperties() {
		return properties;
	}

	public Cursor getCursor() {
		return cursor;
	}

	public Color getBackground() {
		return background;
	}

	public JProgressBar getProgressBar() {
		return progressBar;
	}

	public JList<File> getLeftSubtitles() {
		return leftSubtitles;
	}

	public JList<File> getRightSubtitles() {
		return rightSubtitles;
	}

	public JTextField getOutputFolder() {
		return outputFolder;
	}

	public ExceptionDialog getException() {
		return exception;
	}

	public void setException(ExceptionDialog exception) {
		this.exception = exception;
	}

	public HelpPlayerDialog getHelpPlayer() {
		return helpPlayer;
	}

	public HelpTimingDialog getHelpTiming() {
		return helpTiming;
	}

	public HelpOutputDialog getHelpOutput() {
		return helpOutput;
	}

	public HelpTranslationDialog getHelpTranslation() {
		return helpTranslation;
	}

	public HelpSubtitlesDialog getHelpSubtitles() {
		return helpSubtitles;
	}

	public void setHelpPlayer(HelpPlayerDialog helpPlayer) {
		this.helpPlayer = helpPlayer;
	}

	public void setHelpTiming(HelpTimingDialog helpTiming) {
		this.helpTiming = helpTiming;
	}

	public void setHelpOutput(HelpOutputDialog helpOutput) {
		this.helpOutput = helpOutput;
	}

	public void setHelpTranslation(HelpTranslationDialog helpTranslation) {
		this.helpTranslation = helpTranslation;
	}

	public void setHelpSubtitles(HelpSubtitlesDialog helpSubtitles) {
		this.helpSubtitles = helpSubtitles;
	}

	public KeyTranslationDialog getKeyTranslationDialog() {
		return keyTranslationDialog;
	}

	public void setKeyTranslationDialog(
			KeyTranslationDialog keyTranslationDialog) {
		this.keyTranslationDialog = keyTranslationDialog;
	}

	public Menu getMenu() {
		return menu;
	}

	public JButton getMergeButton() {
		return mergeButton;
	}

	public String getLeftColor() {
		return leftColor;
	}

	public void setLeftColor(String leftColor) {
		this.leftColor = leftColor;
	}

	public String getRightColor() {
		return rightColor;
	}

	public void setRightColor(String rightColor) {
		this.rightColor = rightColor;
	}

	/**
	 * Launch the application.
	 */
	public static void main(String[] args) {
		SwingUtilities.invokeLater(() -> {
			try {
				new DualSub();
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		});
	}
}
