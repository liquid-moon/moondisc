// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;

import java.util.*;

/**
 * Touch for menus that only know a remote control. Disc programs draw their buttons themselves and tell nobody where they are.
 * So this presses the arrows, watches which part of the picture changes, and thereby knows where the highlight is;
 * it leads the highlight to the finger and presses OK there. OK is only pressed when the highlight has arrived.
 */
final class Finger {
    interface Menu {
        /** The menu's picture, 1920 x 1080, or null. */ int[] look();
        void key(int k);
        void log(String s);
    }
    private static final int W = 1920, H = 1080, T = 12, TW = W / T, TH = H / T;
    private final Menu menu; private volatile int turn;
    /** Where the highlight was left, and the picture that belongs to it. */ private Box last; private int[] lastLook;
    Finger(Menu m) { menu = m; }

    static final class Box {
        int x0 = W, y0 = H, x1, y1;
        void add(Box b) { x0 = Math.min(x0, b.x0); y0 = Math.min(y0, b.y0); x1 = Math.max(x1, b.x1); y1 = Math.max(y1, b.y1); }
        float gapX(float x) { return x < x0 ? x - x0 : x > x1 ? x - x1 : 0; }
        /** Many menus only underline the chosen word: the word above belongs to the line. */
        float gapY(float y) { int top = line() ? y0 - 60 : y0; return y < top ? y - top : y > y1 ? y - y1 : 0; }
        boolean meets(Box b) { return x0 < b.x1 && x1 > b.x0 && y0 < b.y1 && y1 > b.y0; }
        boolean meets(List<Box> l) { for (Box b : l) if (meets(b)) return true; return false; }
        boolean line() { return y1 - y0 <= 3 * T && x1 - x0 > 2 * (y1 - y0); }
        float far(float x, float y) { return Math.abs(gapX(x)) + Math.abs(gapY(y)); }
        int area() { return (x1 - x0) * (y1 - y0); }
        public String toString() { return x0 + "," + y0 + "-" + x1 + "," + y1; }
    }

    /** Stops what is under way, because of another touch or key. */
    void stop() { turn++; }
    /** Whether the menu has drawn anything near this place. */
    static boolean drawn(int[] p, float x, float y) { if (p != null) for (int j = Math.max(0, (int) y - 36); j < Math.min(H, y + 36); j += 4) for (int i = Math.max(0, (int) x - 36); i < Math.min(W, x + 36); i += 4) if (p[j * W + i] >>> 24 > 16) return true; return false; }

    /** Two looks a moment apart: what differs between them moves by itself. */
    private static final class Look { final int[] a, b; Look(int[] a, int[] b) { this.a = a; this.b = b; } }
    private boolean[] busy; private int noise; /** An arrow that moved something last time: lists go up and down, rows sideways. */ private int habit = Ui.RIGHT; private long movedAt;
    /** Tiles that are different now, whichever of the looks are compared. */
    private boolean[] change(Look p, Look q) { boolean[] r = changed(p.a, q.a, busy), t = changed(p.b, q.b, busy), u = changed(p.a, q.b, busy); for (int i = 0; i < r.length; i++) r[i] &= t[i] && u[i]; return r; }

    /** Leads the highlight to a place and presses OK. False when that did not work. Takes a second or so: not for the main thread. */
    boolean tap(float x, float y) {
        int me = ++turn; synchronized (this) { return me == turn && lead(me, x, y); }
    }
    private boolean lead(int me, float x, float y) {
        long t0 = System.nanoTime(); int[] a = menu.look(); if (!drawn(a, x, y)) return false;
        pause(120); int[] b = menu.look(); if (b == null) return false; busy = changed(a, b, null); noise = count(busy); if (noise > TW * TH / 3) { menu.log("touch: everything moves"); return false; } grow(busy); Look now = new Look(a, b);
        Box at = last != null && lastLook != null && count(changed(lastLook, b, busy)) <= noise ? last : null; last = null; int keys = 0; Set<Integer> dead = new HashSet<Integer>();
        if (at == null) { // find the highlight: some arrow moves it
            for (int k : habit == Ui.DOWN || habit == Ui.UP ? new int[]{Ui.DOWN, Ui.UP, Ui.RIGHT, Ui.LEFT} : new int[]{Ui.RIGHT, Ui.LEFT, Ui.DOWN, Ui.UP}) { Look c = press(k, now, null); keys++; if (me != turn || c == null) return false; int go = slide(me, now, c, k, x, y); if (go != NO) return go == YES; boolean[] first = change(now, c); now = c; Box[] m = moved(first, k, null); if (m == null) continue;
                // One move leaves open which of the two places is the new one, as a menu may go round its end. A second one tells.
                c = press(k, now, null); keys++; if (me != turn || c == null) return false; go = slide(me, now, c, k, x, y); if (go != NO) return go == YES; boolean[] second = change(now, c); now = c; at = m[1]; if (count(second) == 0) { habit = k; break; }
                List<Box> one = places(first), two = places(second); Box mid = null, left = null; for (Box p : one) if (p.meets(two)) mid = p; else left = p;
                if (mid != null && left != null) { Box[] n = moved(second, k, mid); at = n[1]; } else if (one.size() == 2 && mid != null) at = strength(now.b, one.get(0)) > strength(now.b, one.get(1)) ? one.get(0) : one.get(1); /* two places only, taking turns */
                else { at = moved(second, k, null)[1]; if (two.size() == 2 && two.get(0).meets(one) != two.get(1).meets(one)) at = two.get(0).meets(one) ? two.get(1) : two.get(0); }
                habit = k; break; }
            if (at == null) { menu.log("touch: no highlight found"); return false; }
        }
        for (; keys < 16; keys++) {
            float gx = at.gapX(x), gy = at.gapY(y), far = at.far(x, y); if (far <= (at.line() && gy == 0 ? 50 : 6)) break;
            int kx = gx == 0 ? 0 : gx < 0 ? Ui.LEFT : Ui.RIGHT, ky = gy == 0 ? 0 : gy < 0 ? Ui.UP : Ui.DOWN; int k = Math.abs(gx) >= Math.abs(gy) ? kx : ky, other = k == kx ? ky : kx;
            if (k == 0 || dead.contains(k)) k = other; if (k == 0 || dead.contains(k)) break;
            Look c = press(k, now, at); if (me != turn || c == null) return false; int go = slide(me, now, c, k, x, y); if (go != NO) return go == YES; Box[] m = moved(change(now, c), k, at); now = c;
            if (m == null) { dead.add(k); continue; }
            if (m[1].far(x, y) >= far) { // led away: go back, and do not try this way again
                int r = k == Ui.LEFT ? Ui.RIGHT : k == Ui.RIGHT ? Ui.LEFT : k == Ui.UP ? Ui.DOWN : Ui.UP; Box was = m[1]; c = press(r, now, was); keys++; if (me != turn || c == null) return false; m = moved(change(now, c), r, was); now = c; dead.add(k); at = m != null ? m[1] : was; continue;
            }
            at = m[1]; dead.clear();
        }
        boolean there = at.far(x, y) <= (at.line() ? 100 : 40); /* a line can be shorter than its word; nearer stops have been tried by now */ menu.log(String.format(Locale.US, "touch %.0f,%.0f: %d keys, %.1f s, highlight %s%s", x, y, keys, (System.nanoTime() - t0) / 1e9, at, there ? "" : ", not there"));
        if (!there) { last = at; lastLook = now.b; return false; }
        return ok(me, now);
    }
    private boolean ok(int me, Look now) {
        for (int go = 0; go < 2; go++) { // menus ignore keys while something still moves, so make sure that this one counted
            pause(120); if (me != turn) return go > 0; menu.key(Ui.OK); long t = System.nanoTime();
            while (System.nanoTime() - t < 1000000000L) { pause(60); if (me != turn) return true; int[] c = menu.look(); if (c == null || count(change(now, new Look(c, c))) > (noise == 0 ? 0 : 4)) return true; }
        }
        return true;
    }

    // ---- rows and lists that slide while the highlight stays where it is
    private static final int NO = 0, YES = 1, FAILED = 2, PW = 60, PH = 20;
    private static int light(int[] p, int x, int y) { if (x < 0 || y < 0 || x >= W || y >= H) return 0; int c = p[y * W + x]; return (c >> 16 & 255) + (c >> 8 & 255) + (c & 255); }
    private static long unlike(int[] a, int ax, int ay, int[] b, int bx, int by, long stop) { long s = 0; for (int j = -PH; j <= PH && s < stop; j += 2) for (int i = -PW; i <= PW; i += 2) s += Math.abs(light(a, ax + i, ay + j) - light(b, bx + i, by + j)); return s; }
    /** How far the picture around a place has moved along an axis; 0 = it has not, or cannot be found. */
    static int shift(int[] a, int[] b, int x, int y, boolean across) {
        long rich = 0; for (int j = -PH; j <= PH; j += 2) for (int i = -PW; i <= PW; i += 2) rich += Math.abs(light(a, x + i, y + j) - light(a, x + i + 6, y + j)); long points = (PW + 1L) * (PH + 1), here = unlike(a, x, y, b, x, y, Long.MAX_VALUE); if (rich < points * 12 || here < points * 12) return 0;
        long best = here; int at = 0; for (int d = 4; d <= 760; d += 2) for (int g = -1; g <= 1; g += 2) { long u = unlike(a, x, y, b, across ? x + g * d : x, across ? y : y + g * d, best); if (u < best) { best = u; at = g * d; } } return best * 4 < here ? at : 0;
    }
    /** Difference in the close surroundings of a thing that has moved, and whether it stands out more now: above 0 = it is lit now, below = it was before. */
    private static int lit(int[] a, int ax, int ay, int[] b, int bx, int by) { int n = 0; long more = 0; for (int j = -26; j <= 44; j++) for (int i = -46; i <= 46; i++) { int p = light(a, ax + i, ay + j), q = light(b, bx + i, by + j), ca = colour(a, ax + i, ay + j), cb = colour(b, bx + i, by + j); if (Math.abs(p - q) > 120 || Math.abs(ca - cb) > 70) { n++; more += q - p + 3 * (cb - ca); } } return n < 60 ? 0 : more > 0 ? 1 : -1; }
    private static int colour(int[] p, int x, int y) { if (x < 0 || y < 0 || x >= W || y >= H) return 0; int c = p[y * W + x], r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255; return Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)); }
    /** When an arrow made the things on the screen slide: follows the one under the finger until it is lit, and presses OK. */
    private int slide(int me, Look before, Look now, int k, float fx, float fy) {
        boolean across = k == Ui.LEFT || k == Ui.RIGHT; int x = (int) fx, y = (int) fy, d = shift(before.b, now.b, x, y, across); if (d == 0) return NO;
        int back = k == Ui.LEFT ? Ui.RIGHT : k == Ui.RIGHT ? Ui.LEFT : k == Ui.UP ? Ui.DOWN : Ui.UP, px = across ? x + d : x, py = across ? y : y + d, turned = 0; int[] first = before.b; int go = k;
        for (int keys = 0; keys < 24; keys++) {
            int l = lit(first, x, y, now.b, px, py); if (l > 0) { menu.log("touch " + x + "," + y + ": slid to " + px + "," + py + ", " + (keys + 1) + " keys"); return ok(me, now) ? YES : FAILED; }
            if (l < 0 && keys == 0) { Look c = press(back, now, null); if (me != turn || c == null) return FAILED; menu.log("touch " + x + "," + y + ": was lit already"); return ok(me, c) ? YES : FAILED; }
            int off = across ? px : py, size = across ? W : H; if (off < 40 || off > size - 40) { if (turned++ > 0) break; go = go == k ? back : k; }
            else if (keys == 0 && Math.abs(off - size / 2) > Math.abs((across ? x : y) - size / 2)) { go = back; turned++; } // the lit place is mostly in the middle
            Look c = press(go, now, null); if (me != turn || c == null) return FAILED; int m = shift(now.b, c.b, px, py, across); if (m == 0) { if (count(change(now, c)) == 0 || turned++ > 0) { if (turned > 1) break; turned++; go = go == k ? back : k; } } if (across) px += m; else py += m; now = c;
        }
        menu.log("touch " + x + "," + y + ": slides, but was never lit"); return FAILED;
    }

    /** Whether the highlight has come to rest somewhere else. Some menus put it out first and light it at the new place a moment later. */
    private static boolean arrived(boolean[] m, Box at) { List<Box> l = places(m); if (at == null) return l.size() > 1; int all = 0; for (Box b : l) { if (!b.meets(at)) return true; all += b.area(); } return all * 2 > at.area() * 3; }
    /** One key, then waits until the picture has changed and rests again. at: where the highlight was, if known. */
    private Look press(int k, Look before, Box at) {
        int me = turn; menu.key(k); long t = System.nanoTime(); int[] now = null; boolean any = false;
        boolean soon = t - movedAt < 600000000L; // right after a move many menus ignore keys: then nothing happening does not mean that there is nowhere to go
        for (int go = 0; go < (soon ? 2 : 1) && !any; go++) { if (go > 0) { menu.key(k); t = System.nanoTime(); }
            while (System.nanoTime() - t < 500000000L) { pause(30); if (me != turn) return null; now = menu.look(); if (now == null) return null; if (count(change(before, new Look(now, now))) > (noise == 0 ? 0 : 4)) { any = true; break; } } }
        int[] old = now; t = System.nanoTime(); while (System.nanoTime() - t < 1200000000L) { pause(50); if (me != turn) return null; int[] c = menu.look(); if (c == null) return null; boolean still = count(changed(now, c, busy)) <= noise * 3 / 2; old = now; now = c; if (still && (!any || System.nanoTime() - t > 700000000L || arrived(change(before, new Look(old, now)), at))) break; }
        if (any) movedAt = System.nanoTime();
        return new Look(old, now);
    }
    private static void pause(int ms) { try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } }

    // ---- pictures, in tiles of 12 x 12
    static boolean[] changed(int[] a, int[] b, boolean[] but) {
        boolean[] r = new boolean[TW * TH]; if (a == null || b == null) return r;
        for (int ty = 0; ty < TH; ty++) for (int tx = 0; tx < TW; tx++) { int i = ty * TW + tx; if (but != null && but[i]) continue; int n = 0; for (int y = 1; y < T && n < 2; y += 2) for (int x = 1; x < T; x += 2) { int o = (ty * T + y) * W + tx * T + x, p = a[o], q = b[o]; if (p != q && (Math.abs((p >>> 24) - (q >>> 24)) > 24 || Math.abs((p >> 16 & 255) - (q >> 16 & 255)) > 24 || Math.abs((p >> 8 & 255) - (q >> 8 & 255)) > 24 || Math.abs((p & 255) - (q & 255)) > 24)) n++; } r[i] = n >= 2; }
        return r;
    }
    static int count(boolean[] m) { int n = 0; for (boolean b : m) if (b) n++; return n; }
    private static void grow(boolean[] m) { boolean[] o = m.clone(); for (int y = 0; y < TH; y++) for (int x = 0; x < TW; x++) if (o[y * TW + x]) for (int j = Math.max(0, y - 1); j <= Math.min(TH - 1, y + 1); j++) for (int i = Math.max(0, x - 1); i <= Math.min(TW - 1, x + 1); i++) m[j * TW + i] = true; }

    /** The changed places, without specks. */
    private static List<Box> places(boolean[] m) { List<Box> l = boxes(m); int big = 0; for (Box b : l) big = Math.max(big, b.area()); for (Iterator<Box> i = l.iterator(); i.hasNext(); ) if (i.next().area() * 12 < big) i.remove(); return l; }
    /** How much a place stands out: brightness, colour and cover. */
    private static long strength(int[] p, Box b) { long s = 0; int n = 0; for (int y = b.y0; y < b.y1; y += 2) for (int x = b.x0; x < b.x1; x += 2, n++) { int c = p[y * W + x], r = c >> 16 & 255, g = c >> 8 & 255, l = c & 255; s += (c >>> 24) + r + g + l + 2 * (Math.max(r, Math.max(g, l)) - Math.min(r, Math.min(g, l))); } return n == 0 ? 0 : s / n; }

    /** What an arrow did to the picture: the place that the highlight left, and the one it went to. null = nothing happened. */
    static Box[] moved(boolean[] m, int key, Box at) {
        List<Box> l = places(m); if (l.isEmpty()) return null; boolean across = key == Ui.LEFT || key == Ui.RIGHT; int sign = key == Ui.RIGHT || key == Ui.DOWN ? 1 : -1;
        if (at != null && l.size() > 1) { // it is known where it was: the other place is the new one, also when the menu goes round its end
            Box was = null, to = null; for (Box b : l) if (b.meets(at)) { if (was == null) was = b; else was.add(b); } else if (to == null || b.area() > to.area()) to = b; if (was != null && to != null) return new Box[]{was, to};
        }
        if (l.size() == 1) { // both places touch each other: the half in the direction of the arrow
            Box u = l.get(0), a = new Box(), b = new Box(); a.add(u); b.add(u); int mid = across ? (u.x0 + u.x1) / 2 : (u.y0 + u.y1) / 2; if (across) { if (sign > 0) { a.x1 = mid; b.x0 = mid; } else { a.x0 = mid; b.x1 = mid; } } else if (sign > 0) { a.y1 = mid; b.y0 = mid; } else { a.y0 = mid; b.y1 = mid; } return new Box[]{a, b};
        }
        Box from = null, to = null; for (Box b : l) { int c = sign * (across ? b.x0 + b.x1 : b.y0 + b.y1); if (to == null || c > sign * (across ? to.x0 + to.x1 : to.y0 + to.y1)) to = b; if (from == null || c < sign * (across ? from.x0 + from.x1 : from.y0 + from.y1)) from = b; } return new Box[]{from, to};
    }
    /** Changed tiles that lie together; small gaps, as between letters, do not count. */
    static List<Box> boxes(boolean[] m) {
        List<Box> l = new ArrayList<Box>(); boolean[] done = new boolean[m.length]; int[] stack = new int[m.length];
        for (int s = 0; s < m.length; s++) { if (!m[s] || done[s]) continue; Box b = new Box(); int n = 0; stack[n++] = s; done[s] = true; while (n > 0) { int i = stack[--n], x = i % TW, y = i / TW; b.x0 = Math.min(b.x0, x * T); b.y0 = Math.min(b.y0, y * T); b.x1 = Math.max(b.x1, (x + 1) * T); b.y1 = Math.max(b.y1, (y + 1) * T); for (int j = Math.max(0, y - 1); j <= Math.min(TH - 1, y + 1); j++) for (int k = Math.max(0, x - 2); k <= Math.min(TW - 1, x + 2); k++) { int o = j * TW + k; if (m[o] && !done[o]) { done[o] = true; stack[n++] = o; } } } l.add(b); }
        return l;
    }
}
