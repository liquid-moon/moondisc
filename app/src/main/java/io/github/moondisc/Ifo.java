// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;

import java.io.*;
import java.util.*;

/** The tables of a DVD-Video disc: one of these for the disc's own menus (VIDEO_TS.IFO) and one for each title set. */
final class Ifo {
    static final class Cell {
        /** 0 = normal, 1 = first, 2 = middle, 3 = last of a block of angles. */ int block;
        boolean interleaved, discontinuous;
        int still, command, first, last, lastUnit, vob, id;
        /** Milliseconds as written in the table; the streams say it more exactly. */ long ms;
    }

    /** A program chain: cells in a row, with commands before, between and after them. */
    static final class Pgc {
        int next, previous, up, still;
        long ms;
        final int[] audio = new int[8], sub = new int[32], palette = new int[16];
        long[] before = {}, after = {}, inside = {};
        /** First cell of each program, from 1. */ int[] programs = {};
        Cell[] cells = {};
    }

    static final class Entry { int id; Pgc pgc; }
    static final class Title { int angles, chapters, set, number; }
    static final class Sound { int kind, channels, extra; String language; }

    /** Attributes of the pictures and tracks of a menu or of the titles. */
    static final class Looks {
        boolean pal, wide, mpeg1;
        Sound[] audio = {};
        String[] subs = {};
        int[] subKinds = {};
        /** Where each cell of each recording lies: recording, cell, first sector, last sector. */ int[][] places = {};
        /** First sectors of all half-second units. */ int[] units = {};
    }

    private final byte[] f;
    final boolean disc;
    final Looks menu = new Looks(), film = new Looks();
    Pgc first;
    Title[] titles = {};
    /** Chapters of each title: pairs of chain and program number. */ int[][][] chapters = {};
    Entry[] chains = {};
    /** Menus by language code. */ final Map<Integer, Entry[]> menus = new LinkedHashMap<Integer, Entry[]>();
    /** Regions the disc is meant for, one bit each; a set bit is a region left out. */ int regions;
    int sets;

    Ifo(byte[] data) throws IOException {
        f = data;
        String kind = f.length < 0x300 ? "" : new String(f, 0, 12, "US-ASCII");
        disc = kind.equals("DVDVIDEO-VMG");
        if (!disc && !kind.equals("DVDVIDEO-VTS")) throw new IOException(L.t("e_udf", "IFO"));
        try {
            looks(menu, 0x100);
            if (disc) {
                regions = u8(0x23);
                sets = u16(0x3E);
                int o = i32(0x84);
                if (o != 0) first = pgc(o);
                titles();
                units(menu, 0xDC);
                places(menu, 0xD8);
            } else {
                looks(film, 0x200);
                chapters();
                chains = chains(sector(0xCC));
                units(menu, 0xDC);
                places(menu, 0xD8);
                units(film, 0xE4);
                places(film, 0xE0);
            }
            menus(sector(disc ? 0xC8 : 0xD0));
        } catch (RuntimeException e) {
            throw new IOException(L.t("e_udf", "IFO " + e.getMessage()));
        }
    }

    private int u8(int o) { return f[o] & 255; }
    private int u16(int o) { return u8(o) << 8 | u8(o + 1); }
    private int i32(int o) { return u16(o) << 16 | u16(o + 2); }
    /** Start of a table, or 0. */ private int sector(int o) { long at = (i32(o) & 0xFFFFFFFFL) * 2048; return at >= f.length ? 0 : (int) at; }

    private void looks(Looks l, int o) {
        int v = u16(o);
        l.mpeg1 = v >> 14 == 0;
        l.pal = (v >> 12 & 3) == 1;
        l.wide = (v >> 10 & 3) == 3;
        l.audio = new Sound[Math.min(8, u16(o + 2))];
        for (int i = 0; i < l.audio.length; i++) {
            int a = o + 4 + i * 8;
            Sound s = l.audio[i] = new Sound();
            s.kind = u8(a) >> 5;
            s.channels = (u8(a + 1) & 7) + 1;
            s.language = (u8(a) >> 2 & 3) == 1 ? code(a + 2) : "";
            s.extra = u8(a + 5);
        }
        l.subs = new String[Math.min(32, u16(o + 0x54))];
        l.subKinds = new int[l.subs.length];
        for (int i = 0; i < l.subs.length; i++) { int a = o + 0x56 + i * 6; l.subs[i] = (u8(a) & 3) == 1 ? code(a + 2) : ""; l.subKinds[i] = u8(a + 5); }
    }
    private String code(int o) { int a = u8(o), b = u8(o + 1); return a < 'A' || b < 'A' || a > 'z' || b > 'z' ? "" : ("" + (char) a + (char) b).toLowerCase(Locale.ROOT); }

    private void titles() {
        int t = sector(0xC4);
        if (t == 0) return;
        titles = new Title[fits(t, 12, u16(t))];
        for (int i = 0; i < titles.length; i++) { int o = t + 8 + i * 12; Title x = titles[i] = new Title(); x.angles = u8(o + 1); x.chapters = u16(o + 2); x.set = u8(o + 6); x.number = u8(o + 7); }
    }
    private int links, parts;
    /** Commands and cells of all chains so far. Damaged tables can point to the same large chain thousands of times. */ private int held;
    private void hold(int n) { if ((held += n) > 300000) throw new IllegalArgumentException("program chains"); }
    /** A damaged file can name any number of entries: no more than there is room for in it. */
    private int fits(int at, int size, int n) { return at < 0 ? 0 : Math.max(0, Math.min(n, (f.length - at) / size)); }
    private void chapters() {
        int t = sector(0xC8);
        if (t == 0) return;
        int n = fits(t, 4, u16(t)), end = i32(t + 4) + 1;
        chapters = new int[n][][];
        for (int i = 0; i < n; i++) {
            int from = i32(t + 8 + i * 4), to = i + 1 < n ? i32(t + 12 + i * 4) : end;
            int[][] c = chapters[i] = new int[fits(t + from, 4, (to - from) / 4)][]; if ((parts += c.length) > 200000) throw new IllegalArgumentException("chapter table");
            for (int k = 0; k < c.length; k++) c[k] = new int[]{u16(t + from + k * 4), u16(t + from + k * 4 + 2)};
        }
    }
    private Entry[] chains(int t) {
        if (t == 0) return new Entry[0];
        Entry[] e = new Entry[fits(t, 8, u16(t))]; if ((links += e.length) > 20000) throw new IllegalArgumentException("menu table");
        for (int i = 0; i < e.length; i++) { int o = t + 8 + i * 8; e[i] = new Entry(); e[i].id = u8(o); e[i].pgc = pgc(t + i32(o + 4)); }
        return e;
    }
    private void menus(int t) {
        if (t == 0) return;
        for (int i = 0, n = u16(t); i < n; i++) menus.put(u16(t + 8 + i * 8), chains(t + i32(t + 12 + i * 8)));
    }
    private void places(Looks l, int o) {
        int t = sector(o);
        if (t == 0) return;
        l.places = new int[fits(t, 12, (i32(t + 4) + 1 - 8) / 12)][];
        for (int i = 0; i < l.places.length; i++) { int a = t + 8 + i * 12; l.places[i] = new int[]{u16(a), u8(a + 2), i32(a + 4), i32(a + 8)}; }
    }
    private void units(Looks l, int o) {
        int t = sector(o);
        if (t == 0) return;
        l.units = new int[fits(t, 4, (i32(t) + 1 - 4) / 4)];
        for (int i = 0; i < l.units.length; i++) l.units[i] = i32(t + 4 + i * 4);
    }

    /** Time as hours, minutes, seconds and pictures, two digits each. */
    private long time(int o) {
        int p = u8(o + 3), rate = p >> 6;
        double s = bcd(u8(o)) * 3600 + bcd(u8(o + 1)) * 60 + bcd(u8(o + 2)) + bcd(p & 63) / (rate == 1 ? 25. : 30.);
        return Math.round(s * 1000);
    }
    private static int bcd(int v) { return (v >> 4) * 10 + (v & 15); }

    private Pgc pgc(int o) {
        Pgc p = new Pgc();
        int programs = u8(o + 2), cells = u8(o + 3); hold(programs + cells);
        p.ms = time(o + 4);
        for (int i = 0; i < 8; i++) p.audio[i] = u16(o + 0x0C + i * 2);
        for (int i = 0; i < 32; i++) p.sub[i] = i32(o + 0x1C + i * 4);
        p.next = u16(o + 0x9C);
        p.previous = u16(o + 0x9E);
        p.up = u16(o + 0xA0);
        p.still = u8(o + 0xA2);
        for (int i = 0; i < 16; i++) p.palette[i] = rgb(u8(o + 0xA5 + i * 4), u8(o + 0xA6 + i * 4), u8(o + 0xA7 + i * 4));
        int c = u16(o + 0xE4), map = u16(o + 0xE6), play = u16(o + 0xE8), where = u16(o + 0xEA);
        if (c != 0) {
            c += o;
            int a = u16(c), b = u16(c + 2), k = u16(c + 4), q = c + 8;
            p.before = commands(q, a);
            p.after = commands(q + a * 8, b);
            p.inside = commands(q + (a + b) * 8, k);
        }
        if (map != 0) { p.programs = new int[programs]; for (int i = 0; i < programs; i++) p.programs[i] = u8(o + map + i); }
        if (play != 0) {
            p.cells = new Cell[cells];
            for (int i = 0; i < cells; i++) {
                int a = o + play + i * 24;
                Cell x = p.cells[i] = new Cell();
                x.block = (u8(a) >> 4 & 3) == 1 ? u8(a) >> 6 : 0;
                x.interleaved = (u8(a) & 4) != 0;
                x.discontinuous = (u8(a) & 2) != 0;
                x.still = u8(a + 2);
                x.command = u8(a + 3);
                x.ms = time(a + 4);
                x.first = i32(a + 8);
                x.lastUnit = i32(a + 16);
                x.last = i32(a + 20);
                if (where != 0) { x.vob = u16(o + where + i * 4); x.id = u8(o + where + i * 4 + 3); }
            }
        }
        return p;
    }
    private long[] commands(int o, int n) { hold(n); long[] c = new long[n]; for (int i = 0; i < n; i++) c[i] = (long) i32(o + i * 8) << 32 | i32(o + i * 8 + 4) & 0xFFFFFFFFL; return c; }

    /** Colours are stored as in the video, brightness first. */
    private static int rgb(int y, int cr, int cb) {
        double l = 1.164 * (y - 16), r = l + 1.596 * (cr - 128), g = l - .813 * (cr - 128) - .391 * (cb - 128), b = l + 2.018 * (cb - 128);
        return clip(r) << 16 | clip(g) << 8 | clip(b);
    }
    private static int clip(double v) { return v < 0 ? 0 : v > 255 ? 255 : (int) Math.round(v); }
}
