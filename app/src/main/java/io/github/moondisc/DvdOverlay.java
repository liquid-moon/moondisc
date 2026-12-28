// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;

import bdjrt.awt.Image;
import java.util.*;

/**
 * What a DVD lays over its picture: subtitles and menu buttons. Both are pictures of four colours;
 * a chosen button is part of such a picture in other colours. Collected while the clip is read, shown when due.
 */
final class DvdOverlay {
    /** The buttons that are valid at a moment. */
    static final class Buttons {
        /** 0 = none, 1 = new ones, 2 = as before, 3 = as before with other commands. */ int state;
        /** Milliseconds in the clip; until may be Long.MAX_VALUE. */ long from, until, choiceEnds;
        int count, first, numbered, forced, activate;
        /** For the chosen and the pressed look of each of three kinds: colours and strengths, four bits each. */ int[][] looks = new int[3][2];
        Button[] all = {};
    }
    static final class Button { int look, x0, y0, x1, y1, up, down, left, right; boolean auto; long command; }

    private static final class Drawing { long ms; byte[] d; }
    private static final class Unit { long ms, end; byte[] pack; }
    private static final class Track { final TreeMap<Long, Drawing> all = new TreeMap<Long, Drawing>(); byte[] open; int have; long ms; }

    private final Subs.Listener out;
    private final TreeMap<Long, Unit> units = new TreeMap<Long, Unit>();
    private final Map<Integer, Track> tracks = new HashMap<Integer, Track>();
    private byte[] pack; private int packed;
    private Unit last;
    private int stream = -1, chosen; private boolean on, pressed, dirty, blank = true;
    private int[] palette = new int[16]; private boolean wide = true, pal;
    private Buttons buttons;
    private Drawing shown; private int step = -1;

    DvdOverlay(Subs.Listener l) { out = l; }

    // ---- from the thread that reads the clip
    /** A new clip begins. The buttons stay until the clip brings its own. */
    synchronized void clip(int[] palette, boolean wide, boolean pal) {
        this.palette = palette; this.wide = wide; this.pal = pal;
        units.clear(); tracks.clear(); pack = null; last = null; shown = null; step = -1; dirty = true;
    }
    /** Reading goes on from another place. */
    synchronized void jump() { pack = null; for (Track t : tracks.values()) t.open = null; }

    synchronized void packet(int pid, byte[] b, int o, int q) {
        if (q >= 188) return;
        boolean begin = (b[o + 1] & 0x40) != 0;
        int n = 188 - q;
        if (pid == DvdClip.NAV) {
            if (begin) { pack = new byte[2048]; packed = 0; }
            if (pack == null) return;
            n = Math.min(n, 2048 - packed);
            System.arraycopy(b, o + q, pack, packed, n);
            packed += n;
            if (packed == 2048) { unit(pack); pack = null; }
            return;
        }
        Track t = tracks.get(pid);
        if (t == null) tracks.put(pid, t = new Track());
        int from = o + q, end = o + 188;
        if (begin) {
            if (n < 16) return;
            t.ms = (((b[from + 9] >> 1 & 7L) << 30 | (b[from + 10] & 255L) << 22 | (b[from + 11] >> 1 & 127L) << 15 | (b[from + 12] & 255L) << 7 | b[from + 13] >> 1 & 127L) - DvdClip.ZERO) / 90;
            from += 14;
            t.open = new byte[Math.max(4, DvdClip.u16(b, from))];
            t.have = 0;
        }
        if (t.open == null) return;
        n = Math.min(end - from, t.open.length - t.have);
        System.arraycopy(b, from, t.open, t.have, n);
        t.have += n;
        if (t.have == t.open.length) {
            Drawing d = new Drawing(); d.ms = t.ms; d.d = t.open; t.open = null;
            t.all.put(d.ms, d);
            while (t.all.size() > 400) t.all.pollFirstEntry();
        }
    }
    /** A navigation packet; the clip has already changed its time stamps. */
    private void unit(byte[] p) {
        Unit u = new Unit();
        u.pack = p;
        u.ms = ms(DvdClip.i32(p, 0x39));
        u.end = ms(DvdClip.i32(p, 0x3D));
        units.put(u.ms, u);
        while (units.size() > 6000) units.pollFirstEntry();
    }
    private static long ms(long stamp) { return (stamp - DvdClip.ZERO) / 90; }

    // ---- from the clock
    /** New buttons that became valid by this time, or null when nothing has changed. */
    synchronized Buttons at(long ms) {
        Map.Entry<Long, Unit> e = units.floorEntry(ms);
        if (e == null || e.getValue() == last) return null;
        last = e.getValue();
        byte[] p = last.pack;
        Buttons b = new Buttons();
        b.state = DvdClip.u16(p, 0x8D) & 3;
        if (b.state == 0) return b;
        b.from = ms(DvdClip.i32(p, 0x8F));
        b.until = end(DvdClip.i32(p, 0x93));
        b.choiceEnds = end(DvdClip.i32(p, 0x97));
        int mode = DvdClip.u16(p, 0x9B), groups = Math.max(1, mode >> 12 & 3), size = 36 / groups, use = 0;
        for (int i = groups - 1; i >= 0; i--) { int kind = mode >> 8 - i * 4 & 7; if ((kind & 6) == 0) use = i; }
        b.count = Math.min(size, p[0x9E] & 63);
        b.numbered = p[0x9F] & 63;
        b.forced = p[0xA1] & 63;
        b.activate = p[0xA2] & 63;
        for (int i = 0; i < 3; i++) for (int k = 0; k < 2; k++) b.looks[i][k] = (int) DvdClip.i32(p, 0xA3 + i * 8 + k * 4);
        b.all = new Button[b.count];
        for (int i = 0; i < b.count; i++) {
            int o = 0xBB + (use * size + i) * 18;
            Button x = b.all[i] = new Button();
            x.look = p[o] >> 6 & 3;
            x.x0 = (p[o] & 63) << 4 | (p[o + 1] & 255) >> 4;
            x.x1 = (p[o + 1] & 3) << 8 | p[o + 2] & 255;
            x.auto = (p[o + 3] >> 6 & 3) == 1;
            x.y0 = (p[o + 3] & 63) << 4 | (p[o + 4] & 255) >> 4;
            x.y1 = (p[o + 4] & 3) << 8 | p[o + 5] & 255;
            x.up = p[o + 6] & 63; x.down = p[o + 7] & 63; x.left = p[o + 8] & 63; x.right = p[o + 9] & 63;
            x.command = DvdClip.i32(p, o + 10) << 32 | DvdClip.i32(p, o + 14);
        }
        return b;
    }
    private static long end(long stamp) { return stamp >= 0xFFFFFFFFL || stamp == 0 ? Long.MAX_VALUE : ms(stamp); }

    /** Which subtitle track to show; on = false shows only what the disc insists on. */
    synchronized void select(int stream, boolean on) { if (stream == this.stream && on == this.on) return; this.stream = stream; this.on = on; shown = null; step = -1; dirty = true; }
    synchronized void highlight(Buttons b, int chosen, boolean pressed) { buttons = b; this.chosen = chosen; this.pressed = pressed; dirty = true; }
    synchronized void clear() { units.clear(); tracks.clear(); buttons = null; shown = null; last = null; stream = -1; hide(); }
    private void hide() { if (!blank) { blank = true; out.changed(new ArrayList<Subs.Pic>(), false); } }

    /** Shows what belongs to a moment. */
    synchronized void time(long ms) {
        Track t = tracks.get(DvdClip.SUB + stream);
        Map.Entry<Long, Drawing> e = t == null ? null : t.all.floorEntry(ms);
        Drawing d = e == null ? null : e.getValue();
        int s = d == null ? -1 : steps(d.d, ms - d.ms);
        if (d == shown && s == step && !dirty) return;
        shown = d; step = s; dirty = false;
        Subs.Pic p = null;
        if (d != null) try { p = draw(d.d, ms - d.ms); } catch (RuntimeException ignored) { }
        if (p == null) { hide(); return; }
        blank = false;
        out.changed(new ArrayList<Subs.Pic>(Collections.singletonList(p)), false);
    }

    /** How many of the drawing's timed command lists have begun. */
    private static int steps(byte[] d, long ms) { int n = 0; for (int o = DvdClip.u16(d, 2), guard = 0; guard < 64 && o + 4 < d.length; guard++) { if (DvdClip.u16(d, o) * 1024L / 90 > ms) break; n++; int next = DvdClip.u16(d, o + 2); if (next <= o) break; o = next; } return n; }

    private Subs.Pic draw(byte[] d, long ms) {
        boolean show = false, force = false;
        int colours = 0x3210, strength = 0xFFF0, x0 = 0, x1 = -1, y0 = 0, y1 = -1, top = 4, bottom = 4;
        for (int o = DvdClip.u16(d, 2), guard = 0; guard < 64; guard++) {
            if (DvdClip.u16(d, o) * 1024L / 90 > ms) break;
            for (int q = o + 4; q < d.length; ) {
                int c = d[q++] & 255;
                if (c == 0) { force = show = true; } else if (c == 1) show = true; else if (c == 2) show = false;
                else if (c == 3) { colours = DvdClip.u16(d, q); q += 2; } else if (c == 4) { strength = DvdClip.u16(d, q); q += 2; }
                else if (c == 5) { x0 = (d[q] & 255) << 4 | (d[q + 1] & 255) >> 4; x1 = (d[q + 1] & 15) << 8 | d[q + 2] & 255; y0 = (d[q + 3] & 255) << 4 | (d[q + 4] & 255) >> 4; y1 = (d[q + 4] & 15) << 8 | d[q + 5] & 255; q += 6; }
                else if (c == 6) { top = DvdClip.u16(d, q); bottom = DvdClip.u16(d, q + 2); q += 4; }
                else if (c == 7) q += Math.max(2, DvdClip.u16(d, q));
                else break;
            }
            int next = DvdClip.u16(d, o + 2);
            if (next <= o) break;
            o = next;
        }
        Button b = buttons != null && chosen >= 1 && chosen <= buttons.count ? buttons.all[chosen - 1] : null;
        if (!show || !on && !force && buttons == null) return null;
        int w = x1 - x0 + 1, h = y1 - y0 + 1;
        if (w <= 0 || h <= 0 || w > 1024 || h > 1024) return null;
        int[] plain = look(colours, strength), high = plain;
        if (b != null) { int v = b.look == 0 ? colours << 16 | strength : buttons.looks[b.look - 1][pressed ? 1 : 0]; high = look(v >>> 16, v & 0xffff); }
        int[] p = new int[w * h];
        for (int field = 0; field < 2; field++) {
            int n = (field == 0 ? top : bottom) * 2;
            for (int y = field; y < h; y += 2) {
                boolean row = b != null && y0 + y >= b.y0 && y0 + y <= b.y1;
                for (int x = 0; x < w; ) {
                    int v = nibble(d, n++);
                    if (v < 4) { v = v << 4 | nibble(d, n++); if (v < 16) { v = v << 4 | nibble(d, n++); if (v < 64) v = v << 4 | nibble(d, n++); } }
                    int run = v >> 2; if (run == 0) run = w - x;
                    run = Math.min(run, w - x);
                    int c = v & 3;
                    for (int k = 0; k < run; k++, x++) p[y * w + x] = row && x0 + x >= b.x0 && x0 + x <= b.x1 ? high[c] : plain[c];
                }
                n = n + 1 & ~1;
            }
        }
        float sx = wide ? 1920 / 720f : 2, sy = 1080f / (pal ? 576 : 480), left = wide ? 0 : 240;
        return new Subs.Pic(new Image(w, h, p), Math.round(left + x0 * sx), Math.round(y0 * sy), Math.round(w * sx), Math.round(h * sy));
    }
    private static int nibble(byte[] d, int n) { int o = n >> 1; return o >= d.length ? 0 : (n & 1) == 0 ? d[o] >> 4 & 15 : d[o] & 15; }
    /** Four colours, the background in the lowest bits. */
    private int[] look(int colours, int strength) { int[] c = new int[4]; for (int i = 0; i < 4; i++) c[i] = (strength >> i * 4 & 15) * 17 << 24 | palette[colours >> i * 4 & 15]; return c; }

    /** The button at a place of the 1920 x 1080 plane, or 0. */
    synchronized int button(float x, float y) {
        if (buttons == null) return 0;
        float px = wide ? x * 720 / 1920 : (x - 240) / 2, py = y * (pal ? 576 : 480) / 1080;
        for (int i = 0; i < buttons.count; i++) { Button b = buttons.all[i]; if (px >= b.x0 && px <= b.x1 && py >= b.y0 && py <= b.y1) return i + 1; }
        return 0;
    }
}
