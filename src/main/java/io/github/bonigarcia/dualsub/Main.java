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
package io.github.bonigarcia.dualsub;

import io.github.bonigarcia.dualsub.cli.DualSubCli;
import io.github.bonigarcia.dualsub.gui.DualSub;

/**
 * Entry point of DualSub: the graphical interface without arguments, and the
 * command line interface with arguments. It does not log anything, so the
 * command line can set the log level before the logger is created.
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
public final class Main {

	private Main() {
	}

	public static void main(String[] args) {
		if (args.length > 0) {
			System.exit(DualSubCli.run(args));
		}
		DualSub.main(args);
	}

}
