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
import io.github.bonigarcia.dualsub.mkv.MkvSubtitle;
import io.github.bonigarcia.dualsub.mkv.MkvSubtitleFile;
import io.github.bonigarcia.dualsub.srt.DesyncMode;
import io.github.bonigarcia.dualsub.srt.DualSrt;
import io.github.bonigarcia.dualsub.srt.MergeOptions;
import io.github.bonigarcia.dualsub.srt.Merger;
import io.github.bonigarcia.dualsub.srt.Srt;
import io.github.bonigarcia.dualsub.translate.TranslationCanceled;
import io.github.bonigarcia.dualsub.translate.TranslationService;
import io.github.bonigarcia.dualsub.translate.Translator;
import io.github.bonigarcia.dualsub.util.I18N;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;

import javax.swing.ListModel;
import javax.swing.SwingWorker;

/**
 * Merges (and translates) the subtitles selected in the GUI in background.
 * The values of the GUI are read and validated in the event dispatch thread
 * (when the worker is created), and the result is shown also in the event
 * dispatch thread (when the worker is done).
 * 
 * @author Boni Garcia (boni.gg@gmail.com)
 * @since 1.0.0
 */
public class Worker extends SwingWorker<Void, Void> {

	private final DualSub parent;
	private final List<File> leftFiles = new ArrayList<File>();
	private final List<File> rightFiles = new ArrayList<File>();
	private final boolean translate;
	private final boolean merge;
	private Merger merger;
	private String fromLang;
	private String toLang;
	private TranslationService service;
	private int maxBatch;
	private long leftDelay;
	private long rightDelay;

	private Worker(DualSub parent) {
		this.parent = parent;
		ListModel<File> leftModel = parent.getLeftSubtitles().getModel();
		for (int i = 0; i < leftModel.getSize(); i++) {
			leftFiles.add(leftModel.getElementAt(i));
		}
		ListModel<File> rightModel = parent.getRightSubtitles().getModel();
		for (int i = 0; i < rightModel.getSize(); i++) {
			rightFiles.add(rightModel.getElementAt(i));
		}
		PanelTranslation translation = parent.getPanelTranslation();
		translate = translation.getEnableTranslation().isSelected();
		merge = translation.getRdbtnMerged().isSelected();
	}

	/**
	 * Validates the input of the GUI and, if it is right, starts merging the
	 * subtitles in background. It must be called in the event dispatch
	 * thread.
	 */
	public static void start(DualSub parent) {
		Worker worker = new Worker(parent);
		String error = worker.validate();
		if (error != null) {
			Alert.error(I18N.getHtmlText(error));
			return;
		}
		try {
			worker.configure();
		} catch (RuntimeException e) {
			showException(parent, e);
			return;
		}
		parent.getProgressBar().setVisible(true);
		worker.execute();
	}

	/**
	 * @return key of the error message, or null if the input is right
	 */
	private String validate() {
		if (leftFiles.isEmpty() && rightFiles.isEmpty()) {
			return "MergeButton.selectFile.error";
		}
		if (!translate && leftFiles.size() != rightFiles.size()) {
			return "MergeButton.listSize.error";
		}
		if (translate && !leftFiles.isEmpty() && !rightFiles.isEmpty()) {
			return "MergeButton.translateSize.error";
		}
		File outputFolder = new File(parent.getOutputFolder().getText());
		if (!outputFolder.isDirectory()) {
			return "MergeButton.outputFolder.error";
		}
		return null;
	}

	/**
	 * Reads the merge options (and the translation service) from the GUI.
	 */
	private void configure() {
		PanelPlayer player = parent.getPanelPlayer();
		PanelOutput output = parent.getPanelOutput();
		PanelTiming timing = parent.getPanelTiming();
		FontMeasurer measurer = new FontMeasurer(
				player.getFontComboBox().getSelectedItem().toString(),
				Integer.parseInt(
						(String) player.getSizeComboBox().getSelectedItem()));
		MergeOptions options = new MergeOptions(measurer)
				.properties(parent.getProperties())
				.width(Integer.parseInt(player.getSizePx().getText()))
				.paddingSpace(output.getRdbtnSpace().isSelected())
				.separator(output.getRdbtnYes().isSelected()
						? output.getSeparator().getText()
						: null)
				.horizontal(output.getRdbtnHorizontal().isSelected())
				.colors(parent.getLeftColor(), parent.getRightColor())
				.desync(DesyncMode.fromIndex(
						timing.getDesyncComboBox().getSelectedIndex()))
				.charset(((CharsetItem) output.getCharsetComboBox()
						.getSelectedItem()).getId())
				.translation(translate, merge);
		if (player.getEmbedFontCheckBox().isSelected()) {
			options.font(player.getFontComboBox().getSelectedItem().toString(),
					Integer.valueOf((String) player.getSizeComboBox()
							.getSelectedItem()),
					Integer.valueOf((String) player.getRightSizeComboBox()
							.getSelectedItem()));
		}
		leftDelay = timing.getLeftDelayMillis();
		rightDelay = timing.getRightDelayMillis();
		if (timing.getRdbtnYes().isSelected()) {
			// The GUI asks for the extension in seconds
			options.extension(1000 * Integer.parseInt(
					timing.getExtensionSeconds().getText()),
					timing.getProgressiveCheckBox().isSelected());
		}
		merger = new Merger(
				new File(parent.getOutputFolder().getText()).getAbsolutePath(),
				options);

		if (translate) {
			PanelTranslation translation = parent.getPanelTranslation();
			fromLang = ((LangItem) translation.getFromComboBox()
					.getSelectedItem()).getId();
			toLang = ((LangItem) translation.getToComboBox().getSelectedItem())
					.getId();
			Translator translator = Translator.getInstance();
			translator.setPreferences(parent.getPreferences());
			service = translator.getService();
			maxBatch = Integer.parseInt(
					parent.getProperties().getProperty("maxTranslationBatch"));
		}
	}

	@Override
	protected Void doInBackground() throws IOException {
		for (int i = 0; i < Math.max(leftFiles.size(),
				rightFiles.size()); i++) {
			File leftFile = i < leftFiles.size() ? leftFiles.get(i) : null;
			File rightFile = i < rightFiles.size() ? rightFiles.get(i) : null;
			Srt[] srts = readSubtitles(leftFile, rightFile);
			Srt leftSrt = srts[0];
			Srt rightSrt = srts[1];
			if (leftSrt != null && leftDelay != 0) {
				leftSrt = leftSrt.shift(leftDelay);
			}
			if (rightSrt != null && rightDelay != 0) {
				rightSrt = rightSrt.shift(rightDelay);
			}

			if (translate) {
				if (rightSrt != null && leftSrt == null) {
					leftSrt = Srt.translate(rightSrt, fromLang, toLang,
							service, maxBatch);
					if (!merge) {
						rightSrt.resetSubtitles();
					}
				} else if (leftSrt != null && rightSrt == null) {
					rightSrt = Srt.translate(leftSrt, fromLang, toLang,
							service, maxBatch);
					if (!merge) {
						leftSrt.resetSubtitles();
					}
				}
			}

			String mergedFileName = merger.getMergedFileName(leftSrt,
					rightSrt);
			DualSrt dualSrt = merger.mergeSubs(leftSrt, rightSrt);
			dualSrt.writeSrt(mergedFileName);
		}
		return null;
	}

	@Override
	protected void done() {
		parent.getProgressBar().setVisible(false);
		try {
			get();
			Alert.info(I18N.getHtmlText("MergeButton.merged.ok"));
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		} catch (ExecutionException e) {
			if (!(e.getCause() instanceof TranslationCanceled)) {
				showException(parent, e.getCause());
			}
		}
	}

	private static void showException(DualSub parent, Throwable exception) {
		ExceptionDialog exceptionDialog = new ExceptionDialog(parent, true,
				exception);
		parent.setException(exceptionDialog);
		exceptionDialog.setVisible();
	}

	/**
	 * Reads the left and right subtitles, which can be SRT files or tracks of
	 * MKV files. When both are tracks of the same MKV, it is read only once.
	 */
	public static Srt[] readSubtitles(File left, File right) throws IOException {
		if (left instanceof MkvSubtitleFile && right instanceof MkvSubtitleFile
				&& left.getAbsoluteFile().equals(right.getAbsoluteFile())) {
			MkvSubtitleFile leftMkv = (MkvSubtitleFile) left;
			MkvSubtitleFile rightMkv = (MkvSubtitleFile) right;
			long leftTrack = leftMkv.getTrack().getNumber();
			long rightTrack = rightMkv.getTrack().getNumber();
			Map<Long, List<MkvSubtitle>> subtitles = MkvParser.extract(left,
					Arrays.asList(leftTrack, rightTrack));
			return new Srt[] { leftMkv.toSrt(subtitles.get(leftTrack)),
					rightMkv.toSrt(subtitles.get(rightTrack)) };
		}
		return new Srt[] { readSubtitle(left), readSubtitle(right) };
	}

	private static Srt readSubtitle(File file) throws IOException {
		if (file == null) {
			return null;
		}
		if (file instanceof MkvSubtitleFile) {
			return ((MkvSubtitleFile) file).toSrt();
		}
		return new Srt(file.getAbsolutePath());
	}
}
