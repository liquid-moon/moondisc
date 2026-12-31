// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;

import java.io.IOException;
import java.util.*;

/**
 * Some cells of a DVD in a row, handed to the player as if they were one Blu-ray clip.
 * Every sector of the DVD (2048 bytes) becomes 13 transport packets, so any place can be found by counting.
 * Time stamps, which start again with every recording on the disc, are changed to run on from cell to cell.
 */
class DvdClip {
    static final int PACKETS = 13, UNIT = PACKETS * 192, VIDEO = 0x1011, NAV = 0x00F0, SUB = 0x1200, SOUND = 0x1100;
    /** 90 kHz time stamp that stands for the start. Not 0, as sound may begin a little before the picture. */ static final long ZERO = 90000;

    /** Sectors in a row that belong to one cell. shift: what to add to its time stamps. */
    static final class Piece { int cell, first, count, at; long shift; }

    final Vob vob;
    final boolean wide, pal;
    /** Sound tracks: packet id and kind, see AudioDecoder. */ final Map<Integer, Integer> sounds;
    final Piece[] pieces;
    /** Which side of a stereo track is heard, from both speakers: 0 = as it is, 1 = left, 2 = right. Many Video CDs have one language on each side. */ volatile int side;
    static void one(short[] s, int n, int side) { if (side != 0) for (int i = 0; i + 1 < n; i += 2) s[i] = s[i + 1] = s[i + side - 1]; }
    /** For the information on the screen. */ String form() { return "MPEG-2"; } String size() { return pal ? "720×576" : "720×480"; }
    final int sectors;
    /** Length in milliseconds. */ final long ms;
    /** A still picture follows: sound that is longer than the clip is played to its end first. */ boolean waits;
    /** Where the sound read so far ends, in milliseconds. */ private volatile long heard;
    /** A packet of the chosen sound track has gone by. */
    void sound(byte[] b, int o, int q) { if (waits && (b[o + 1] & 0x40) != 0 && q < 174 && (b[o + q + 7] & 0x80) != 0) { int p = o + q; long t = (b[p + 9] >> 1 & 7L) << 30 | (b[p + 10] & 255L) << 22 | (b[p + 11] >> 1 & 127L) << 15 | (b[p + 12] & 255L) << 7 | b[p + 13] >> 1 & 127L; heard = Math.max(heard, (t - ZERO) / 90 + 40); } }
    /** When the clip is over. */ long end() { return Math.max(ms, heard); }
    /** Takes the buttons and subtitles as the clip is read. */ final DvdOverlay overlay;
    private final int[] units;

    DvdClip(Vob vob, List<Piece> pieces, long ms, Ifo.Looks looks, Map<Integer, Integer> sounds, DvdOverlay overlay) {
        this.vob = vob; this.ms = ms; this.sounds = sounds; this.overlay = overlay; wide = looks.wide; pal = looks.pal; units = looks.units;
        this.pieces = pieces.toArray(new Piece[0]);
        int n = 0;
        for (Piece p : this.pieces) { p.at = n; n += p.count; }
        sectors = n;
    }

    /** For clips of another kind, which read themselves. */
    protected DvdClip(long ms, boolean wide, boolean pal, Map<Integer, Integer> sounds, DvdOverlay overlay, int sectors) { vob = null; pieces = new Piece[0]; units = new int[0]; this.ms = ms; this.wide = wide; this.pal = pal; this.sounds = sounds; this.overlay = overlay; this.sectors = sectors; }

    private Piece piece(int sector) { Piece r = null; for (Piece p : pieces) { if (p.at > sector) break; r = p; } return r; }

    /** Time stamp of the unit that starts at a sector, changed to this clip's clock; -1 when there is none. */
    private long stamp(Piece p, int sector) throws IOException {
        byte[] b = new byte[128];
        vob.peek(sector, b);
        return nav(b) ? i32(b, 0x39) + p.shift : -1;
    }

    /** The transport packet to read from for a moment of the clip. */
    long entry(long ms) throws IOException {
        long want = ZERO + ms * 90;
        Piece at = pieces[0];
        for (Piece p : pieces) { long t = stamp(p, p.first); if (t >= 0 && t <= want) at = p; else if (t > want) break; }
        int lo = Arrays.binarySearch(units, at.first), hi = Arrays.binarySearch(units, at.first + at.count);
        if (lo < 0) return at.at * (long) PACKETS;
        if (hi < 0) hi = -hi - 1;
        while (hi - lo > 1) { int m = lo + hi >>> 1; long t = stamp(at, units[m]); if (t >= 0 && t <= want) lo = m; else hi = m; }
        return (at.at + units[lo] - at.first) * (long) PACKETS;
    }

    /** Reads part of the clip as transport packets with a 4 byte header, as on a Blu-ray disc. */
    int read(long from, byte[] out, int o, int n) throws IOException {
        long end = sectors * (long) UNIT;
        if (from >= end) return -1;
        n = (int) Math.min(n, end - from);
        int s = (int) (from / UNIT), last = (int) ((from + n - 1) / UNIT);
        byte[] raw = new byte[(last - s + 1) * 2048], unit = new byte[UNIT];
        for (int i = s; i <= last; ) {
            Piece p = piece(i);
            int k = Math.min(last + 1, p.at + p.count) - i;
            vob.read(p.first + i - p.at, raw, (i - s) * 2048, k);
            i += k;
        }
        for (int i = s; i <= last; i++) {
            convert(raw, (i - s) * 2048, piece(i).shift, unit);
            long at = i * (long) UNIT;
            int a = (int) Math.max(0, from - at), b = (int) Math.min(UNIT, from + n - at);
            System.arraycopy(unit, a, out, o + (int) (at + a - from), b - a);
        }
        return n;
    }

    static boolean nav(byte[] b) { return start(b, 0, 0xBA) && start(b, 0x26, 0xBF) && b[0x2C] == 0; }
    static boolean start(byte[] b, int o, int code) { return b[o] == 0 && b[o + 1] == 0 && b[o + 2] == 1 && (b[o + 3] & 255) == code; }
    static int u16(byte[] b, int o) { return (b[o] & 255) << 8 | b[o + 1] & 255; }
    static long i32(byte[] b, int o) { return (long) u16(b, o) << 16 | u16(b, o + 2); }

    /** Whether a sector is scrambled. */
    static boolean scrambled(byte[] b, int o) {
        if (!start(b, o, 0xBA)) return false;
        int q = o + 14 + (b[o + 13] & 7), id = b[q + 3] & 255;
        return b[q] == 0 && b[q + 1] == 0 && b[q + 2] == 1 && (id == 0xBD || id >= 0xC0 && id < 0xF0) && (b[q + 6] & 0xC0) == 0x80 && (b[q + 6] & 0x30) != 0;
    }

    private static void convert(byte[] b, int o, long shift, byte[] out) throws IOException {
        Arrays.fill(out, (byte) 0);
        Writer w = new Writer(out);
        if (start(b, o, 0xBA)) {
            if (start(b, o + 0x26, 0xBF) && b[o + 0x2C] == 0) { for (int at : TIMES) move(b, o + at, shift); w.put(NAV, null, b, o, 2048, true); }
            else for (int q = o + 14 + (b[o + 13] & 7), end = o + 2048; q + 9 < end && b[q] == 0 && b[q + 1] == 0 && b[q + 2] == 1; ) {
                int id = b[q + 3] & 255, next = Math.min(end, q + 6 + u16(b, q + 4));
                if (id == 0xE0 || id == 0xBD || id >= 0xC0 && id < 0xC8) {
                    if ((b[q + 6] & 0xC0) == 0x80 && (b[q + 6] & 0x30) != 0) throw new IOException(L.t("e_css"));
                    if ((b[q + 6] & 0xC0) == 0x80) packet(w, id, b, q, next, shift);
                }
                q = next;
            }
        }
        w.fill();
    }
    /** Places of time stamps in a navigation sector: the unit, and its buttons. */ private static final int[] TIMES = {0x39, 0x3D, 0x8F, 0x93, 0x97};
    private static void move(byte[] b, int o, long shift) { long t = i32(b, o); if (t == 0 && o % 2048 != 0x39 || t == 0xFFFFFFFFL) return; t += shift; for (int i = 0; i < 4; i++) b[o + i] = (byte) (t >> 24 - i * 8); }
    private static void packet(Writer w, int id, byte[] b, int q, int end, long shift) {
        int from = q + 9 + (b[q + 8] & 255);
        long t = (b[q + 7] & 0x80) == 0 ? -1 : (b[q + 9] >> 1 & 7L) << 30 | (b[q + 10] & 255L) << 22 | (b[q + 11] >> 1 & 127L) << 15 | (b[q + 12] & 255L) << 7 | b[q + 13] >> 1 & 127L;
        if (t >= 0) t = Math.max(0, t + shift);
        if (from >= end) return;
        if (id == 0xE0) { w.put(VIDEO, t < 0 ? null : head(t), b, from, end - from, t >= 0); return; }
        if (id >= 0xC0) { w.put(SOUND + id, head(t), b, from, end - from, true); return; }
        int sub = b[from] & 255;
        if (sub >= 0x20 && sub < 0x40) w.put(SUB + (sub & 31), t < 0 ? null : head(t), b, from + 1, end - from - 1, t >= 0);
        else if (sub >= 0x80 && sub < 0xA8 && end - from > 4) w.put(SOUND + sub, head(t), b, from + 4, end - from - 4, true);
    }
    /** The start of a packet with its time stamp. */
    static byte[] head(long t) {
        if (t < 0) return new byte[]{0, 0, 1, (byte) 0xBD, 0, 0, (byte) 0x80, 0, 0};
        return new byte[]{0, 0, 1, (byte) 0xBD, 0, 0, (byte) 0x80, (byte) 0x80, 5, (byte) (0x21 | t >> 29 & 14), (byte) (t >> 22), (byte) (1 | t >> 14 & 254), (byte) (t >> 7), (byte) (1 | t << 1 & 254)};
    }

    /** Fills one unit with transport packets. */
    static final class Writer {
        private final byte[] out; private int n;
        Writer(byte[] out) { this.out = out; }
        void put(int pid, byte[] head, byte[] b, int o, int len, boolean begin) {
            int h = head == null ? 0 : head.length, all = h + len;
            for (int done = 0; done < all && n < PACKETS; n++) {
                int p = n * 192 + 4, room = 184, k = Math.min(room, all - done), pad = room - k;
                out[p] = 0x47;
                out[p + 1] = (byte) ((done == 0 && begin ? 0x40 : 0) | pid >> 8);
                out[p + 2] = (byte) pid;
                out[p + 3] = (byte) (pad > 0 ? 0x30 : 0x10);
                int q = p + 4;
                if (pad > 0) { out[q] = (byte) (pad - 1); if (pad > 1) { out[q + 1] = 0; Arrays.fill(out, q + 2, q + pad, (byte) 255); } q += pad; }
                for (int i = 0; i < k; i++, done++) out[q + i] = done < h ? head[done] : b[o + done - h];
            }
        }
        void fill() { for (; n < PACKETS; n++) { int p = n * 192 + 4; out[p] = 0x47; out[p + 1] = 0x1F; out[p + 2] = (byte) 255; out[p + 3] = 0x10; } }
    }

    /** The recordings of a menu or of a title set: one or several files that count as one. */
    static final class Vob {
        private final Udf disc; private final Udf.Node[] files;
        Vob(Udf disc, List<Udf.Node> files) { this.disc = disc; this.files = files.toArray(new Udf.Node[0]); }
        int sectors() { long n = 0; for (Udf.Node f : files) n += f.size / 2048; return (int) n; }
        void read(int sector, byte[] b, int o, int count) throws IOException {
            long at = sector * 2048L; int n = count * 2048; if (at < 0) throw new IOException(L.t("e_cut"));
            for (Udf.Node f : files) {
                if (at >= f.size) { at -= f.size; continue; }
                int k = (int) Math.min(n, f.size - at);
                if (disc.read(f, at, b, o, k) != k) throw new IOException(L.t("e_cut"));
                o += k; n -= k; at = 0;
                if (n == 0) return;
            }
            throw new IOException(L.t("e_cut"));
        }
        /** The beginning of a sector, without reading ahead. */
        void peek(int sector, byte[] b) throws IOException {
            long at = sector * 2048L; if (at < 0) throw new IOException(L.t("e_cut"));
            for (Udf.Node f : files) { if (at >= f.size) { at -= f.size; continue; } disc.peek(f, at, b); return; }
        }
    }

    /** A disc whose "DVD/number" files are clips made up by the player. */
    static final class Disc extends Udf {
        private final Udf real; private final Map<String, Node> clips = new HashMap<String, Node>(); private int count;
        private static final class Made extends Node { final DvdClip clip; Made(DvdClip c) { super("clip", false); clip = c; size = c.sectors * (long) UNIT; } }
        Disc(Udf real) { super(real.label); this.real = real; }
        /** Gives a clip a name to open it by. */
        synchronized String add(DvdClip c) { String s = "DVD/" + ++count; clips.put(s, new Made(c)); clips.remove("DVD/" + (count - 8)); return s; }
        @Override DvdClip clip(String path) { Node n; synchronized (this) { n = clips.get(path); } return n instanceof Made ? ((Made) n).clip : null; }
        @Override Node find(String path) throws IOException { Node n; synchronized (this) { n = clips.get(path); } return n != null ? n : real.find(path); }
        @Override int read(Node f, long at, byte[] b, int o, int n) throws IOException { return f instanceof Made ? ((Made) f).clip.read(at, b, o, n) : real.read(f, at, b, o, n); }
        @Override void peek(Node f, long at, byte[] b) throws IOException { real.peek(f, at, b); }
        @Override Map<String, Node> list(Node d) throws IOException { return real.list(d); }
        @Override public void close() throws IOException { real.close(); }
    }
}
