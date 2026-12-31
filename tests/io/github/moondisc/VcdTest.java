// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;

import java.io.*;
import java.util.*;

/** A small Video CD made here: its menus, where choices lead, waiting times, and reading its films from any place. No pictures are decoded. */
public class VcdTest {
    static final PrintStream OUT = System.out; static int bad; static void check(String what, boolean ok) { if (!ok) bad++; OUT.println((ok ? "ok   " : "FAIL ") + what); }
    static final int LIST = 40, WIDE = 41, INFO = 38, ENTRY = 39, STILL = 50, FILMS = 210, LONG = 60, END = FILMS + 2 * LONG;

    // ---- the disc
    private static void put(byte[] b, int sector, int o, int... v) { for (int i = 0; i < v.length; i++) b[sector * 2352 + 24 + o + i] = (byte) v[i]; }
    private static void text(byte[] b, int sector, int o, String s) { for (int i = 0; i < s.length(); i++) put(b, sector, o + i, s.charAt(i)); }
    private static int[] msf(int s) { s += 150; int m = s / 4500, x = s / 75 % 60, f = s % 75; return new int[]{m / 10 << 4 | m % 10, x / 10 << 4 | x % 10, f / 10 << 4 | f % 10}; }
    private static int record(byte[] b, int sector, int o, String name, int at, int size, boolean folder) { int n = 33 + name.length(); n += n & 1; put(b, sector, o, n, 0, at, at >> 8, at >> 16, at >> 24, 0, 0, 0, 0, size, size >> 8, size >> 16, size >> 24); put(b, sector, o + 25, folder ? 2 : 0); put(b, sector, o + 32, name.length()); text(b, sector, o + 33, name); return o + n; }
    private static int[] stamp(int kind, long t) { return new int[]{kind << 4 | (int) (t >> 30 & 7) << 1 | 1, (int) (t >> 22), (int) (t >> 15 & 127) << 1 | 1, (int) (t >> 7), (int) (t & 127) << 1 | 1}; }
    /** One pack: a picture or sound that begins in it. */
    private static void pack(byte[] b, int sector, int id, long t, int w, int h) {
        put(b, sector, 0, 0, 0, 1, 0xBA); put(b, sector, 4, stamp(2, t)); put(b, sector, 9, 0x80, 0x1B, 0x91, 0, 0, 1, id, 2306 >> 8, 2306 & 255); int o = 18; if (id != 0xC0) { put(b, sector, o, 0xFF, 0xFF, 0x60, 0x2E); o += 4; } put(b, sector, o, stamp(2, t + 9000)); o += 5;
        if (id == 0xC0) put(b, sector, o, 0xFF, 0xFD, 0xC4, 0); else put(b, sector, o, 0, 0, 1, 0xB3, w >> 4, (w & 15) << 4 | h >> 8, h, 0x34, 0xFF, 0xFF, 0xE0, 0x18, 0, 0, 1, 0xB8); put(b, sector, 2000, sector, sector >> 8);
    }
    /** With lists: list 1 plays film one, then the menu, which has two choices and leads to film two after 5 s; film two leads to the end. */
    static byte[] image(boolean menus) {
        byte[] b = new byte[END * 2352]; for (int s = 0; s < END; s++) { int o = s * 2352; Arrays.fill(b, o + 1, o + 11, (byte) 255); int[] m = msf(s); for (int i = 0; i < 3; i++) b[o + 12 + i] = (byte) m[i]; b[o + 15] = 2; b[o + 18] = b[o + 22] = (byte) (s >= STILL ? 0x62 : 8); }
        put(b, 16, 0, 1); text(b, 16, 1, "CD001"); put(b, 16, 6, 1); text(b, 16, 40, "SMALL VCD"); record(b, 16, 156, "\0", 22, 2048, true); put(b, 17, 0, 255); text(b, 17, 1, "CD001");
        int o = record(b, 22, 0, "\0", 22, 2048, true); o = record(b, 22, o, "\1", 22, 2048, true); o = record(b, 22, o, "EXT", 24, 2048, true); o = record(b, 22, o, "MPEGAV", 25, 2048, true); record(b, 22, o, "VCD", 26, 2048, true);
        if (menus) record(b, 24, 0, "PSD_X.VCD;1", WIDE, 88, false); o = record(b, 25, 0, "AVSEQ01.DAT;1", FILMS, LONG * 2048, false); record(b, 25, o, "AVSEQ02.DAT;1", FILMS + LONG, LONG * 2048, false); o = record(b, 26, 0, "ENTRIES.VCD;1", ENTRY, 2048, false); o = record(b, 26, o, "INFO.VCD;1", INFO, 2048, false); if (menus) record(b, 26, o, "PSD.VCD;1", LIST, 72, false);
        text(b, INFO, 0, "VIDEO_CD"); put(b, INFO, 8, 2); int[] p = msf(STILL); put(b, INFO, 48, p[0], p[1], p[2], 8, 0, 4, 0, 1, 8); text(b, ENTRY, 0, "ENTRYVCD"); put(b, ENTRY, 10, 0, 3); int[] at = {FILMS, FILMS + 30, FILMS + LONG}; for (int i = 0; i < 3; i++) { p = msf(at[i]); put(b, ENTRY, 12 + i * 4, i < 2 ? 2 : 3, p[0], p[1], p[2]); }
        for (int x : new int[]{LIST, WIDE}) { boolean w = x == WIDE; int two = w ? 7 : 5, end = two + 2; put(b, x, 0, 0x10, 1, 0, 1, 255, 255, 0, 2, 255, 255, 0, 0, 0, 255, 0, 2); put(b, x, 16, w ? 0x1A : 0x18, 0, 2, 1, 0, 2, 255, 255, 255, 255, 255, 255, 255, 255, 0, two, 5, 0x81, 3, 0xE8, 0, two, 0, 0); if (w) put(b, x, 56, 64, 64, 192, 96, 64, 128, 192, 160); put(b, x, w ? 64 : 40, 0); }
        for (int x : new int[]{LIST, WIDE}) { int two = x == WIDE ? 8 : 5; put(b, x, 16 + 14, 0, two); put(b, x, 16 + 20, 0, two, 0, 0); put(b, x, two * 8, 0x10, 1, 0, 3, 255, 255, 0, two + 2, 0, 2, 0, 0, 0, 255, 0, 3); put(b, x, (two + 2) * 8, 0x1F); }
        pack(b, STILL, 0xE1, 9000, 352, 240); pack(b, STILL + 1, 0xE2, 9000, 704, 480); for (int f = 0; f < 2; f++) for (int i = 5; i < LONG - 2; i++) pack(b, FILMS + f * LONG + i, i % 5 == 4 ? 0xC0 : 0xE0, 90000 + i * 1200L, 352, 240); return b;
    }

    // ---- a player that only keeps the time
    static class Fake implements DiscCore.Video { volatile String name; volatile long at; volatile boolean end; public void open(String s, long ms, boolean p, int a, long first) { name = s; at = ms; end = false; } public boolean audio(int p) { return true; } public void pause(boolean on) { } public void close() { name = null; } public long position() { return name == null ? -1 : at; } public boolean finished() { return end; } }
    static class Mem implements Disk { final byte[] b; Mem(byte[] b) { this.b = b; } public void read(long at, byte[] to, int o, int n) throws IOException { if (at < 0 || at + n > b.length) throw new EOFException(); System.arraycopy(b, (int) at, to, o, n); } public void peek(long at, byte[] to) throws IOException { read(at, to, 0, to.length); } public void close() { } }
    /** Time stamps of the first and last picture read from a place on, and how many sectors came. */
    static long[] walk(DvdClip c, long ms, int step) throws IOException { long at = c.entry(ms) * 192, all = c.sectors * (long) DvdClip.UNIT, first = -1, last = -1, n = 0; byte[] b = new byte[step], t = new byte[192]; int have = 0; for (int k; (k = c.read(at, b, 0, b.length)) > 0; at += k) for (int i = 0; i < k; i++) { t[have++] = b[i]; if (have < 192) continue; have = 0; n++; if (t[4] != 0x47) throw new IOException("no packet at " + at); int id = (t[5] & 31) << 8 | t[6] & 255, q = (t[7] & 0x20) != 0 ? 9 + (t[8] & 255) : 8; if (id == DvdClip.VIDEO && (t[5] & 0x40) != 0) { long p = (t[q + 9] >> 1 & 7L) << 30 | (t[q + 10] & 255L) << 22 | (t[q + 11] >> 1 & 127L) << 15 | (t[q + 12] & 255L) << 7 | t[q + 13] >> 1 & 127L; if (first < 0) first = p; last = p; } } if (at != all) throw new IOException("ended at " + at + " of " + all); return new long[]{first, last, n}; }

    static VcdCore core; static Fake video; static volatile boolean over; static volatile List<Subs.Pic> marks;
    static void open(byte[] image) throws Exception { over = false; marks = null; video = new Fake(); core = new VcdCore(Iso9660.open(new Mem(image)), video, new Subs.Listener() { public void changed(List<Subs.Pic> p, boolean h) { marks = p; } }) { protected void ended() { over = true; } }; }
    static void pause() throws Exception { Thread.sleep(300); }

    public static void main(String[] a) throws Exception {
        bdjrt.awt.Toolkit.host = null; open(image(true)); check("found", VcdCore.is(Iso9660.open(new Mem(image(true)))) && core.rate() == 29970); core.start(); pause();
        check("the first list plays film one: " + core.about(), core.state().title == 1 && core.menu() == Boolean.FALSE && core.state().chapters.length == 2 && core.state().chapters[0] == 0); DvdClip c = core.disc().clip(video.name); check("size " + c.size() + ", " + c.ms + " ms", c.size().equals("352×240") && c.ms > 600 && c.ms < 800);
        long[] w = walk(c, 0, 50000), x = walk(c, 0, 777), y = walk(c, 400, 50000); check("read in any pieces: " + Arrays.toString(w), Arrays.equals(w, x) && w[0] == DvdClip.ZERO && w[2] == (LONG - 5) * DvdClip.PACKETS); check("read from a time: " + y[0], y[0] > w[0] && y[0] <= DvdClip.ZERO + 400 * 90 && y[0] > DvdClip.ZERO + 300 * 90 && y[1] == w[1]);
        video.end = true; pause(); check("then the menu, with its choice marked: " + core.about(), core.menu() && marks != null && marks.size() == 1 && marks.get(0).x == 600 && marks.get(0).y == 270 && core.disc().clip(video.name).size().equals("704×480")); video.end = true; core.key(Ui.DOWN); pause(); check("down moves the mark", marks.get(0).y == 540); core.key(Ui.DOWN); core.key(Ui.LEFT); pause(); check("nothing below it", marks.get(0).y == 540);
        core.key(Ui.OK); pause(); check("the second choice goes back to film one: " + core.about(), core.state().title == 1); core.key(Ui.MENU); pause(); check("the menu key calls the menu", core.menu()); core.key(1); pause(); check("a number chooses: " + core.about(), core.state().title == 2 && marks.isEmpty()); String place = core.saved(); check("place " + place, place != null && place.startsWith("vcd,"));
        core.key(Ui.MENU); video.end = true; pause(); check("touch beside the choices", !core.point(300, 1000) && core.menu()); check("touch on one", core.point(960, 330)); pause(); check("leads to film two", core.state().title == 2); core.key(Ui.TOP); video.end = true; Thread.sleep(5600); check("no choice for 5 s leads to film two: " + core.about(), core.state().title == 2); video.end = true; pause(); check("and then the disc ends", over); core.stop();
        short[] pcm = {1, 2, 3, 4, 5, 6}, r = pcm.clone(), l = pcm.clone(); DvdClip.one(l, 6, 1); DvdClip.one(r, 4, 2); check("one side on both speakers", Arrays.equals(l, new short[]{1, 1, 3, 3, 5, 5}) && Arrays.equals(r, new short[]{2, 2, 4, 4, 5, 6}));
        open(image(true)); core.start(place); pause(); check("goes on where it was", core.state().title == 2);
        core.chooseAudio(3); pause(); check("three kinds of sound, the right side chosen", core.state().audio.length == 3 && core.state().audioNow == 3 && core.disc().clip(video.name).side == 2); String right = core.saved(); core.key(Ui.MENU); pause(); core.key(1); pause(); check("kept for the next film", core.state().title > 0 && core.state().audioNow == 3); open(image(true)); core.start(right); pause(); check("and with the place: " + right, core.state().audioNow == 3 && core.disc().clip(video.name).side == 2); core.stop(); open(image(true)); core.start(place); pause();
        check("without menus, the films as one", core.playMain()); pause(); long all = core.state().dur; check("length " + all + ", chapters " + core.state().chapters.length, all > 1300 && core.state().chapters.length == 3); core.userSeek(all - 200); pause(); check("a seek reaches film two: " + core.about(), core.about().contains("track 3")); core.stop();
        open(image(false)); core.start(); pause(); check("a disc without menus plays: " + core.about(), core.menu() == Boolean.FALSE && core.state().dur == all); video.end = true; pause(); check("film two follows", core.about().contains("track 3") && !over); video.end = true; pause(); check("then it ends", over); core.stop();
        byte[] data = new byte[END * 2048], cd = image(true); for (int s = 0; s < END; s++) System.arraycopy(cd, s * 2352 + 24, data, s * 2048, 2048); String no = null; try { open(data); } catch (IOException e) { no = e.getMessage(); } check("an ISO of it is refused: " + no, no != null);
        check("names", Raw.image("a.ISO", 5) && Raw.image("a.bin", 2352 * 2000L) && !Raw.image("a.bin", 5000000) && !Raw.image("a.bin", 2352) && Raw.image("a.BIN", -1) && !Raw.image("a.cue", -1)); OUT.println("failed: " + bad); System.exit(bad == 0 ? 0 : 1);
    }
}
