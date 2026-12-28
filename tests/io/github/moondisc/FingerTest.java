// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;

import java.util.*;

/** Touching menus that only know arrow keys: made-up menus with buttons in rows, with words above a line, with ends that join, and with a moving background. */
public class FingerTest {
    static final class Fake implements Finger.Menu {
        final int cols, rows, w, h, dx, dy; final boolean line, round, busy; /** The highlight goes out, and lights up at the new place this many ms later. */ int gap; /** Keys do nothing for this long after a move. */ int deaf; boolean twice; private long since; int at, pressed = -1, keys; final Random rnd = new Random(5);
        Fake(int cols, int rows, int w, int h, boolean line, boolean round, boolean busy) { this.cols = cols; this.rows = rows; this.w = w; this.h = h; dx = w + 40; dy = h + 14; this.line = line; this.round = round; this.busy = busy; }
        public synchronized int[] look() {
            int[] p = new int[1920 * 1080]; if (pressed >= 0) return p;
            for (int i = 0; i < cols * rows; i++) { int x = 100 + i % cols * dx, y = 300 + i / cols * dy; fill(p, x + 10, y + 10, w - 20, h - 24, 0xFFAAAAAA); if (i == at && System.nanoTime() - since > gap * 1000000L) if (line) fill(p, x + w / 3, y + h - 8, w / 3, 6, 0xFFFF0000); else fill(p, x, y, w, h, 0xFFFFCC44); }
            if (busy) for (int i = 0; i < 40; i++) fill(p, rnd.nextInt(1900), rnd.nextInt(1060), 9, 9, 0xFFFFFFFF);
            return p;
        }
        private static void fill(int[] p, int x, int y, int w, int h, int c) { for (int j = y; j < y + h; j++) Arrays.fill(p, j * 1920 + x, j * 1920 + x + w, c); }
        public synchronized void key(int k) {
            keys++; int c = at % cols, r = at / cols; if (System.nanoTime() - since < deaf * 1000000L) return; if (k == Ui.OK) { if (pressed >= 0 && pressed != at) twice = true; pressed = at; return; }
            if (k == Ui.LEFT) c--; if (k == Ui.RIGHT) c++; if (k == Ui.UP) r--; if (k == Ui.DOWN) r++;
            if (round) { c = (c + cols) % cols; r = (r + rows) % rows; } if (c >= 0 && c < cols && r >= 0 && r < rows && r * cols + c != at) { at = r * cols + c; since = System.nanoTime(); }
        }
        public void log(String s) { }
        float x(int i) { return 100 + i % cols * dx + w * .3f; }
        float y(int i) { return 300 + i / cols * dy + h * .4f; }
    }
    /** A row of words that slides under a line in the middle. */
    static final class Wheel implements Finger.Menu {
        final int n; int at, pressed = -1, keys; Wheel(int n) { this.n = n; }
        public synchronized int[] look() { int[] p = new int[1920 * 1080]; if (pressed >= 0) return p; for (int i = 0; i < n; i++) { int x = x(i); if (x < 200 || x > 1720) continue; Random r = new Random(i * 77 + 5); for (int k = 0; k < 9; k++) { int h = 8 + r.nextInt(20); Fake.fill(p, x - 54 + k * 12, 850 + 28 - h, 3 + r.nextInt(7), h, 0xFFDDDDDD); } if (i == at) Fake.fill(p, x - 50, 886, 100, 6, 0xFF00DD22); } return p; }
        int x(int i) { return 960 + (i - at) * 190; }
        public synchronized void key(int k) { keys++; if (k == Ui.OK) pressed = at; else if (k == Ui.LEFT) at = Math.max(0, at - 1); else if (k == Ui.RIGHT) at = Math.min(n - 1, at + 1); }
        public void log(String s) { }
    }
    public static void main(String[] a) {
        int bad = 0;
        Object[][] menus = {{"list", new int[]{1, 6, 400, 60}, false, false, false}, {"list that goes round", new int[]{1, 5, 400, 60}, false, true, false}, {"row of words with a line", new int[]{5, 1, 200, 60}, true, false, false}, {"the same, going round", new int[]{5, 1, 200, 60}, true, true, false}, {"two words, going round", new int[]{2, 1, 250, 60}, true, true, false}, {"two buttons, going round", new int[]{1, 2, 400, 60}, false, true, false}, {"pictures in a grid", new int[]{4, 2, 300, 180}, false, false, false}, {"words, the line fades over", new int[]{5, 1, 200, 60, 300}, true, false, false}, {"the same, deaf while it moves", new int[]{5, 1, 200, 60, 100, 330}, true, false, false}, {"grid over a moving background", new int[]{3, 2, 300, 180}, false, false, true}};
        for (Object[] m : menus) {
            int[] s = (int[]) m[1]; int n = s[0] * s[1], wrong = 0, keys = 0, tries = 0;
            for (int from = 0; from < n; from += 1 + n / 5) for (int to = 0; to < n; to += 1 + n / 5) { Fake f = new Fake(s[0], s[1], s[2], s[3], (Boolean) m[2], (Boolean) m[3], (Boolean) m[4]); f.at = from; if (s.length > 4) f.gap = s[4]; if (s.length > 5) f.deaf = s[5]; boolean ok = new Finger(f).tap(f.x(to), f.y(to)); tries++; keys += f.keys; if (!ok || f.pressed != to) wrong++; }
            if (wrong > 0) bad++; System.out.println((wrong > 0 ? "FAIL " : "ok   ") + m[0] + ": " + tries + " touches, " + wrong + " wrong, " + keys / tries + " keys each");
        }
        int wrong = 0, tries = 0; for (int from : new int[]{0, 3, 7}) for (int to = 0; to < 8; to++) { Wheel w = new Wheel(8); w.at = from; int x = w.x(to); if (x < 250 || x > 1670) continue; boolean ok = new Finger(w).tap(x + 10, 862); tries++; if (!ok || w.pressed != to) { wrong++; System.out.println("     from " + from + " to " + to + ": " + w.pressed + " " + ok); } }
        if (wrong > 0) bad++; System.out.println((wrong > 0 ? "FAIL " : "ok   ") + "words that slide under a fixed line: " + tries + " touches, " + wrong + " wrong");
        Fake f = new Fake(1, 4, 400, 60, false, false, false); boolean hit = new Finger(f).tap(1500, 900); boolean ok = !hit && f.keys == 0; if (!ok) bad++; System.out.println((ok ? "ok   " : "FAIL ") + "an empty place presses nothing");
        System.out.println("failed: " + bad); System.exit(bad > 0 ? 1 : 0);
    }
}
