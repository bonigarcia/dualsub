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
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import javax.swing.ListModel;
import javax.swing.SwingWorker;

/**
 * Worker.
 * 
 * @author Boni Garcia (boni.gg@gmail.com)
 * @since 1.0.0
 */
public class Worker extends SwingWorker<Integer, String> {

	// Parent
	private DualSub parent;

	public Worker(DualSub parent) {
		this.parent = parent;
	}

	@Override
	protected Integer doInBackground() {
		ListModel<File> leftSrtModel = parent.getLeftSubtitles().getModel();
		ListModel<File> rightSrtModel = parent.getRightSubtitles().getModel();

		boolean translate = parent.getPanelTranslation().getEnableTranslation()
				.isSelected();
		boolean merge = parent.getPanelTranslation().getRdbtnMerged()
				.isSelected();

		// Input validations (left and right list, output folder)
		if (leftSrtModel.getSize() == 0 && rightSrtModel.getSize() == 0) {
			Alert.error(I18N.getHtmlText("MergeButton.selectFile.error"));
			return 0;
		}
		if (!translate && leftSrtModel.getSize() != rightSrtModel.getSize()) {
			Alert.error(I18N.getHtmlText("MergeButton.listSize.error"));
			return 0;
		}
		if (translate
				&& (leftSrtModel.getSize() != 0 && rightSrtModel.getSize() != 0)) {
			Alert.error(I18N.getHtmlText("MergeButton.translateSize.error"));
			return 0;
		}
		File outputFolderFile = new File(parent.getOutputFolder().getText());
		if (!outputFolderFile.exists() || !outputFolderFile.isDirectory()) {
			Alert.error(I18N.getHtmlText("MergeButton.outputFolder.error"));
			return 0;
		}

		parent.getProgressBar().setVisible(true);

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
		if (timing.getRdbtnYes().isSelected()) {
			// The GUI asks for the extension in seconds
			options.extension(1000 * Integer.parseInt(
					timing.getExtensionSeconds().getText()),
					timing.getProgressiveCheckBox().isSelected());
		}
		Merger merger = new Merger(outputFolderFile.getAbsolutePath(),
				options);

		Srt leftSrt = null, rightSrt = null;
		String mergedFileName = null;
		DualSrt dualSrt;
		boolean error = false;

		for (int i = 0; i < Math.max(leftSrtModel.getSize(),
				rightSrtModel.getSize()); i++) {
			try {
				File leftFile = i < leftSrtModel.getSize()
						? leftSrtModel.getElementAt(i) : null;
				File rightFile = i < rightSrtModel.getSize()
						? rightSrtModel.getElementAt(i) : null;
				Srt[] srts = readSubtitles(leftFile, rightFile);
				if (srts[0] != null) {
					leftSrt = srts[0];
				}
				if (srts[1] != null) {
					rightSrt = srts[1];
				}

				if (translate) {
					String fromLang = ((LangItem) parent.getPanelTranslation()
							.getFromComboBox().getSelectedItem()).getId();
					String toLang = ((LangItem) parent.getPanelTranslation()
							.getToComboBox().getSelectedItem()).getId();
					Translator translator = Translator.getInstance();
					translator.setPreferences(parent.getPreferences());
					TranslationService service = translator.getService();
					int maxBatch = Integer.parseInt(parent.getProperties()
							.getProperty("maxTranslationBatch"));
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

				mergedFileName = merger.getMergedFileName(leftSrt, rightSrt);
				dualSrt = merger.mergeSubs(leftSrt, rightSrt);

				dualSrt.writeSrt(mergedFileName);

				leftSrt = null;
				rightSrt = null;

			} catch (TranslationCanceled tc) {
				error = true;
				break;
			} catch (Throwable exc) {
				ExceptionDialog exceptionDialog = parent.getException();
				if (exceptionDialog == null) {
					exceptionDialog = new ExceptionDialog(parent, true, exc);
					parent.setException(exceptionDialog);
				}
				exceptionDialog.setVisible();
				error = true;
				break;
			}
		}

		parent.getProgressBar().setVisible(false);

		if (!error) {
			Alert.info(I18N.getHtmlText("MergeButton.merged.ok"));
		}

		return 0;
	}

	/**
	 * Reads the left and right subtitles, which can be SRT files or tracks of
	 * MKV files. When both are tracks of the same MKV, it is read only once.
	 */
	static Srt[] readSubtitles(File left, File right) throws IOException {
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
