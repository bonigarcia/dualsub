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
package io.github.bonigarcia.dualsub.srt;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Synchronization of two subtitles (top/left and bottom/right) in a list of
 * segments. Every segment shows at most the entries that are really on screen
 * at that moment in each language, so sentences are never piled up. The
 * algorithm is the same as in DualSub online (online/js/core/merge.js):
 * <ol>
 * <li>Snap: starts (and ends) of both subtitles closer than {@link #SNAP} ms
 * are set to a single value, chosen by the {@link DesyncMode}.</li>
 * <li>Sweep: the timeline is split at every start and end, keeping the
 * entries active in each language.</li>
 * <li>Absorb: a segment shorter than {@link #MIN_DURATION} whose entries are
 * shown in other segments too is removed, and its time goes to a contiguous
 * neighbor sharing an entry (the next one if an entry starts in it, so that
 * no entry is delayed). The content of the neighbor does not change.</li>
 * <li>Fill: when a segment lacks one language, the entry of a contiguous
 * neighbor in that language is kept (or shown earlier) if it overlaps at
 * least a quarter of the entry of the segment in the other language (i.e.,
 * if it is its translation), for up to {@link #MAX_HOLD} ms.</li>
 * <li>Contiguous segments showing the same entries are joined, and short
 * segments are absorbed again.</li>
 * </ol>
 *
 * @author Boni Garcia
 * @since 2.0.0
 */
public final class Synchronizer {

	/** Boundaries of both subtitles closer than this (ms) are snapped. */
	public static final int SNAP = 500;

	/** Shorter segments (ms) are removed when possible. */
	public static final int MIN_DURATION = 700;

	/** Maximum time (ms) to hold (or show early) an entry next to another. */
	public static final int MAX_HOLD = 2000;

	/** Minimum overlap of two entries to be translations of each other. */
	private static final double MIN_OVERLAP = 0.25;

	private Synchronizer() {
	}

	/** Entry of one of the subtitles, with its (snapped) timing. */
	public static final class Cue {
		final int track; // 0 = top, 1 = bottom
		final int index;
		final Entry entry;
		long start;
		long end;

		Cue(int track, int index, long start, long end, Entry entry) {
			this.track = track;
			this.index = index;
			this.start = start;
			this.end = end;
			this.entry = entry;
		}

		public Entry getEntry() {
			return entry;
		}
	}

	/** Piece of the timeline with the entries shown in each language. */
	public static final class Segment {
		long start;
		long end;
		List<Cue> top;
		List<Cue> bottom;

		Segment(long start, long end, List<Cue> top, List<Cue> bottom) {
			this.start = start;
			this.end = end;
			this.top = top;
			this.bottom = bottom;
		}

		Segment copy() {
			return new Segment(start, end, top, bottom);
		}

		List<Cue> get(int track) {
			return track == 0 ? top : bottom;
		}

		void set(int track, List<Cue> cues) {
			if (track == 0) {
				top = cues;
			} else {
				bottom = cues;
			}
		}

		List<Cue> cues() {
			List<Cue> all = new ArrayList<>(top);
			all.addAll(bottom);
			return all;
		}

		public long getStart() {
			return start;
		}

		public long getEnd() {
			return end;
		}

		public List<Cue> getTop() {
			return top;
		}

		public List<Cue> getBottom() {
			return bottom;
		}
	}

	/**
	 * Merges two subtitles with the default parameters.
	 *
	 * @param top
	 *            entries of the top (left) subtitle, by SRT timing
	 * @param bottom
	 *            entries of the bottom (right) subtitle, by SRT timing
	 * @param mode
	 *            boundary chosen when snapping (AUTO is the same as MAX)
	 */
	public static List<Segment> merge(Map<String, Entry> top,
			Map<String, Entry> bottom, DesyncMode mode) {
		return merge(top, bottom, mode, SNAP, MIN_DURATION, MAX_HOLD);
	}

	public static List<Segment> merge(Map<String, Entry> top,
			Map<String, Entry> bottom, DesyncMode mode, int snap,
			int minDuration, int maxHold) {
		List<Cue> t = normalize(top, 0);
		List<Cue> b = normalize(bottom, 1);
		snap(t, b, true, snap, mode);
		snap(t, b, false, snap, mode);
		List<Segment> first = coalesce(
				fill(absorb(sweep(t, b), minDuration), maxHold));
		return coalesce(absorb(first, minDuration));
	}

	private static List<Cue> normalize(Map<String, Entry> entries,
			int track) {
		List<Cue> cues = new ArrayList<>();
		for (Map.Entry<String, Entry> e : entries.entrySet()) {
			long start;
			long end;
			try {
				start = SrtTime.start(e.getKey());
				end = SrtTime.end(e.getKey());
			} catch (IllegalArgumentException ex) {
				continue;
			}
			Entry entry = e.getValue();
			if (entry == null || String.join("", entry.getSubtitleLines())
					.trim().isEmpty() || end <= start || end <= 0) {
				continue;
			}
			cues.add(new Cue(track, 0, Math.max(0, start), end, entry));
		}
		cues.sort(Comparator.comparingLong((Cue c) -> c.start)
				.thenComparingLong(c -> c.end));
		List<Cue> out = new ArrayList<>();
		for (int i = 0; i < cues.size(); i++) {
			Cue c = cues.get(i);
			out.add(new Cue(track, i, c.start, c.end, c.entry));
		}
		return out;
	}

	private static long key(Cue c, boolean start) {
		return start ? c.start : c.end;
	}

	private static final class Pair {
		final Cue t;
		final Cue b;
		final long d;

		Pair(Cue t, Cue b, long d) {
			this.t = t;
			this.b = b;
			this.d = d;
		}
	}

	/**
	 * Snaps the boundaries (starts or ends) of both subtitles closer than
	 * tolerance. Pairs are matched nearest first, and every boundary is
	 * paired at most once.
	 */
	private static void snap(List<Cue> top, List<Cue> bottom, boolean start,
			int tolerance, DesyncMode mode) {
		if (tolerance <= 0 || top.isEmpty() || bottom.isEmpty()) {
			return;
		}
		Comparator<Cue> byKey = Comparator.comparingLong(c -> key(c, start));
		List<Cue> sortedTop = new ArrayList<>(top);
		sortedTop.sort(byKey);
		List<Cue> sortedBottom = new ArrayList<>(bottom);
		sortedBottom.sort(byKey);
		List<Pair> pairs = new ArrayList<>();
		int lo = 0;
		for (Cue t : sortedTop) {
			long tk = key(t, start);
			while (lo < sortedBottom.size()
					&& key(sortedBottom.get(lo), start) < tk - tolerance) {
				lo++;
			}
			for (int k = lo; k < sortedBottom.size(); k++) {
				Cue b = sortedBottom.get(k);
				long bk = key(b, start);
				if (bk > tk + tolerance) {
					break;
				}
				long d = Math.abs(bk - tk);
				if (d > 0) {
					pairs.add(new Pair(t, b, d));
				}
			}
		}
		pairs.sort(Comparator.comparingLong(p -> p.d));
		Set<Cue> used = new HashSet<>();
		for (Pair p : pairs) {
			if (used.contains(p.t) || used.contains(p.b)) {
				continue;
			}
			used.add(p.t);
			used.add(p.b);
			long tk = key(p.t, start);
			long bk = key(p.b, start);
			long value;
			switch (mode == null ? DesyncMode.AUTO : mode) {
			case LEFT:
				value = tk;
				break;
			case RIGHT:
				value = bk;
				break;
			case MIN:
				value = start ? Math.max(tk, bk) : Math.min(tk, bk);
				break;
			default: // AUTO, MAX
				value = start ? Math.min(tk, bk) : Math.max(tk, bk);
			}
			setBoundary(p.t, top, start, value);
			setBoundary(p.b, bottom, start, value);
		}
	}

	/**
	 * A new boundary never makes an entry overlap its neighbors in the same
	 * subtitle (if they did not overlap before) nor become empty.
	 */
	private static void setBoundary(Cue cue, List<Cue> track, boolean start,
			long value) {
		long v = value;
		if (start) {
			Cue prev = cue.index > 0 ? track.get(cue.index - 1) : null;
			if (prev != null && prev.end <= cue.start) {
				v = Math.max(v, prev.end);
			}
			cue.start = Math.min(v, cue.end - 1);
		} else {
			Cue next = cue.index + 1 < track.size()
					? track.get(cue.index + 1)
					: null;
			if (next != null && next.start >= cue.end) {
				v = Math.min(v, next.start);
			}
			cue.end = Math.max(v, cue.start + 1);
		}
	}

	private static final class Event {
		final long time;
		final int type; // 1 = start, -1 = end
		final Cue cue;

		Event(long time, int type, Cue cue) {
			this.time = time;
			this.type = type;
			this.cue = cue;
		}
	}

	/** Splits the timeline at every boundary of both subtitles. */
	static List<Segment> sweep(List<Cue> top, List<Cue> bottom) {
		List<Event> events = new ArrayList<>();
		for (List<Cue> track : List.of(top, bottom)) {
			for (Cue c : track) {
				events.add(new Event(c.start, 1, c));
				events.add(new Event(c.end, -1, c));
			}
		}
		events.sort(Comparator.comparingLong((Event e) -> e.time)
				.thenComparingInt(e -> e.type));
		Map<Cue, Boolean> active = new LinkedHashMap<>();
		List<Segment> segments = new ArrayList<>();
		int i = 0;
		while (i < events.size()) {
			long time = events.get(i).time;
			while (i < events.size() && events.get(i).time == time) {
				Event e = events.get(i);
				if (e.type > 0) {
					active.put(e.cue, Boolean.TRUE);
				} else {
					active.remove(e.cue);
				}
				i++;
			}
			if (i < events.size() && !active.isEmpty()
					&& events.get(i).time > time) {
				segments.add(new Segment(time, events.get(i).time,
						sorted(active.keySet(), 0), sorted(active.keySet(), 1)));
			}
		}
		return segments;
	}

	private static List<Cue> sorted(Iterable<Cue> cues, int track) {
		List<Cue> out = new ArrayList<>();
		for (Cue c : cues) {
			if (c.track == track) {
				out.add(c);
			}
		}
		out.sort(Comparator.comparingInt(c -> c.index));
		return out;
	}

	private static int sharedCount(Segment a, Segment b) {
		Set<Cue> cues = new HashSet<>(a.cues());
		int n = 0;
		for (Cue c : b.cues()) {
			if (cues.contains(c)) {
				n++;
			}
		}
		return n;
	}

	/**
	 * Removes the segments shorter than minDuration whose entries are shown in
	 * other segments too. The time of a removed segment goes to a contiguous
	 * neighbor sharing an entry with it: the next one when an entry starts in
	 * the removed segment (so that it is not delayed), otherwise the previous
	 * one. The content of the neighbor never changes.
	 */
	static List<Segment> absorb(List<Segment> segments, int minDuration) {
		if (minDuration <= 0) {
			return segments;
		}
		List<Segment> segs = new ArrayList<>();
		for (Segment s : segments) {
			segs.add(s.copy());
		}
		Map<Cue, Integer> count = new HashMap<>();
		for (Segment s : segs) {
			for (Cue c : s.cues()) {
				count.merge(c, 1, Integer::sum);
			}
		}
		List<Integer> order = new ArrayList<>();
		for (int i = 0; i < segs.size(); i++) {
			order.add(i);
		}
		order.sort(Comparator
				.comparingLong((Integer i) -> segs.get(i).end
						- segs.get(i).start)
				.thenComparingInt(i -> i));
		Set<Integer> removed = new HashSet<>();
		for (int i : order) {
			Segment s = segs.get(i);
			if (s.end - s.start >= minDuration) {
				break;
			}
			List<Cue> cues = s.cues();
			if (cues.stream().anyMatch(c -> count.get(c) < 2)) {
				continue; // it is the only segment of an entry
			}
			int prev = i - 1;
			while (removed.contains(prev)) {
				prev--;
			}
			int next = i + 1;
			while (removed.contains(next)) {
				next++;
			}
			boolean prevOk = contiguous(segs, prev, s);
			boolean nextOk = contiguous(segs, next, s);
			if (!prevOk && !nextOk) {
				continue;
			}
			Set<Cue> nextCues = nextOk ? new HashSet<>(segs.get(next).cues())
					: Collections.emptySet();
			boolean starts = cues.stream()
					.anyMatch(c -> c.start >= s.start && nextCues.contains(c));
			int j;
			if (!prevOk || starts) {
				j = next;
			} else if (!nextOk) {
				j = prev;
			} else {
				j = sharedCount(segs.get(next), s) > sharedCount(segs.get(prev),
						s) ? next : prev;
			}
			if (j < i) {
				segs.get(j).end = s.end;
			} else {
				segs.get(j).start = s.start;
			}
			for (Cue c : cues) {
				count.merge(c, -1, Integer::sum);
			}
			removed.add(i);
		}
		List<Segment> out = new ArrayList<>();
		for (int i = 0; i < segs.size(); i++) {
			if (!removed.contains(i)) {
				out.add(segs.get(i));
			}
		}
		return out;
	}

	private static boolean contiguous(List<Segment> segs, int j, Segment s) {
		if (j < 0 || j >= segs.size()) {
			return false;
		}
		Segment n = segs.get(j);
		return (n.end == s.start || n.start == s.end) && sharedCount(n, s) > 0;
	}

	private static double overlapRatio(Cue a, Cue b) {
		long overlap = Math.min(a.end, b.end) - Math.max(a.start, b.start);
		return (double) overlap
				/ Math.min(a.end - a.start, b.end - b.start);
	}

	/**
	 * When a segment lacks one language, keeps the entry of a contiguous
	 * neighbor in that language if it overlaps the entry of the segment in
	 * the other language for at least a quarter of the shorter one. An entry
	 * is held after its end, or shown before its start, for up to maxHold ms.
	 */
	static List<Segment> fill(List<Segment> segments, int maxHold) {
		if (maxHold <= 0) {
			return segments;
		}
		List<Segment> segs = new ArrayList<>();
		for (Segment s : segments) {
			segs.add(s.copy());
		}
		for (int lang = 0; lang < 2; lang++) {
			int other = 1 - lang;
			for (boolean forward : new boolean[] { true, false }) {
				for (int k = 0; k < segs.size(); k++) {
					int i = forward ? k : segs.size() - 1 - k;
					int j = forward ? i - 1 : i + 1;
					if (j < 0 || j >= segs.size()) {
						continue;
					}
					Segment s = segs.get(i);
					Segment n = segs.get(j);
					if (!s.get(lang).isEmpty() || n.get(lang).isEmpty()
							|| !(n.end == s.start || n.start == s.end)
							|| !translates(n.get(lang), s.get(other))) {
						continue;
					}
					long held;
					if (forward) {
						long end = n.get(lang).stream()
								.mapToLong(c -> c.end).max().getAsLong();
						held = s.end - end;
					} else {
						long start = n.get(lang).stream()
								.mapToLong(c -> c.start).min().getAsLong();
						held = start - s.start;
					}
					if (held <= maxHold) {
						s.set(lang, n.get(lang));
					}
				}
			}
		}
		return segs;
	}

	private static boolean translates(List<Cue> cues, List<Cue> others) {
		for (Cue c : cues) {
			for (Cue d : others) {
				if (overlapRatio(c, d) >= MIN_OVERLAP) {
					return true;
				}
			}
		}
		return false;
	}

	/** Joins contiguous segments that show exactly the same text. */
	static List<Segment> coalesce(List<Segment> segments) {
		List<Segment> out = new ArrayList<>();
		for (Segment s : segments) {
			Segment last = out.isEmpty() ? null : out.get(out.size() - 1);
			if (last != null && last.end == s.start
					&& text(last.top).equals(text(s.top))
					&& text(last.bottom).equals(text(s.bottom))) {
				last.end = s.end;
			} else {
				out.add(s.copy());
			}
		}
		return out;
	}

	private static String text(List<Cue> cues) {
		List<String> lines = new ArrayList<>();
		for (Cue c : cues) {
			lines.add(String.join("\n", c.entry.getSubtitleLines()));
		}
		return String.join("\n", lines);
	}

	/**
	 * Estimates the delay (ms) to add to the bottom subtitle so that it
	 * matches the top one: the most voted difference between the starts of
	 * both subtitles (within one minute), as in DualSub online.
	 *
	 * @param top
	 *            entries of the top subtitle, by SRT timing
	 * @param bottom
	 *            entries of the bottom subtitle, by SRT timing
	 * @return delay in ms, rounded to tens (0 if it cannot be estimated)
	 */
	public static long estimateOffset(Map<String, Entry> top,
			Map<String, Entry> bottom) {
		long[] t = starts(top);
		long[] b = starts(bottom);
		if (t.length == 0 || b.length == 0) {
			return 0;
		}
		final long window = 60000;
		final long bin = 100;
		Map<Long, Integer> votes = new HashMap<>();
		List<Long> diffs = new ArrayList<>();
		int lo = 0;
		for (long ts : t) {
			while (lo < b.length && b[lo] < ts - window) {
				lo++;
			}
			for (int k = lo; k < b.length && b[k] <= ts + window; k++) {
				long d = ts - b[k];
				diffs.add(d);
				long key = Math.round(d / (double) bin);
				for (long n = key - 1; n <= key + 1; n++) {
					votes.merge(n, n == key ? 2 : 1, Integer::sum);
				}
			}
		}
		long best = 0;
		int bestVotes = -1;
		for (Map.Entry<Long, Integer> e : votes.entrySet()) {
			long key = e.getKey();
			int n = e.getValue();
			if (n > bestVotes || (n == bestVotes
					&& (Math.abs(key) < Math.abs(best) || (Math.abs(key) == Math
							.abs(best) && key < best)))) {
				best = key;
				bestVotes = n;
			}
		}
		List<Long> near = new ArrayList<>();
		for (long d : diffs) {
			if (Math.abs(d - best * bin) <= 1.5 * bin) {
				near.add(d);
			}
		}
		Collections.sort(near);
		long offset = near.isEmpty() ? best * bin : near.get(near.size() / 2);
		return Math.round(offset / 10.0) * 10;
	}

	private static long[] starts(Map<String, Entry> entries) {
		List<Long> starts = new ArrayList<>();
		for (String timing : entries.keySet()) {
			try {
				starts.add(SrtTime.start(timing));
			} catch (IllegalArgumentException e) {
				// Wrong timing: ignored
			}
		}
		Collections.sort(starts);
		long[] out = new long[starts.size()];
		for (int i = 0; i < out.length; i++) {
			out[i] = starts.get(i);
		}
		return out;
	}

}
