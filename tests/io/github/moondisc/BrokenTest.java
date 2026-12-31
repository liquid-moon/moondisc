package io.github.moondisc;

import bdjrt.awt.Image;
import java.io.*;
import java.util.*;

/**
 * Damaged discs. Small but complete files of every kind are made here, damaged in thousands of ways, and read.
 * A reader may refuse them with an IOException. It must not end in any other error, run out of memory, or go on for ever.
 *
 * Every case has a number that stands for all the damage in it, so one can be repeated:
 *   java io.github.moondisc.BrokenTest                    the usual round
 *   java io.github.moondisc.BrokenTest 50000              more cases of each kind
 *   java io.github.moondisc.BrokenTest playlist x50000   more cases of one kind
 *   java io.github.moondisc.BrokenTest playlist 1234      one case, with where it failed; "playlist 1234 file" also writes the damaged file
 */
public class BrokenTest {
    /** Kept, as the menus' own logger takes over the other one. */ static final PrintStream OUT = System.out;

    // ---- writing
    static class Out extends ByteArrayOutputStream {
        Out u8(int... v) { for (int x : v) write(x); return this; }
        Out u16(int v) { return u8(v >> 8, v); }
        Out i32(long v) { return u16((int) (v >> 16)).u16((int) v); }
        Out s(String s) { for (char c : s.toCharArray()) write(c); return this; }
        Out b(byte[] b) { write(b, 0, b.length); return this; }
        Out to(int n) { while (count < n) write(0); return this; }
    }
    static void p16(byte[] b, int o, int v) { b[o] = (byte) (v >> 8); b[o + 1] = (byte) v; }
    static void p32(byte[] b, int o, long v) { p16(b, o, (int) (v >> 16)); p16(b, o + 2, (int) v); }
    static void l16(byte[] b, int o, int v) { b[o] = (byte) v; b[o + 1] = (byte) (v >> 8); }
    static void l32(byte[] b, int o, long v) { l16(b, o, (int) v); l16(b, o + 2, (int) (v >> 16)); }

    // ---- Blu-ray tables
    static byte[] index() { Out o = new Out().s("INDX0200").i32(78).i32(0); o.to(78); o.i32(200); for (int i = 0; i < 2; i++) o.u8(0x40, 0, 0, 0, 0x40, 0).u16(i).i32(0); o.u16(3); for (int i = 0; i < 2; i++) o.u8(0x40, 0, 0, 0, 0, 0).u16(i).i32(0); return o.u8(0x80, 0, 0, 0, 0x40, 0).s("00001").u8(0).to(300).toByteArray(); }
    static final int PLAY = 1 << 29 | 2 << 24 | 1 << 23, JUMP = 1 << 29 | 1 << 24 | 1 << 23, ADD = 2 << 29 | 2 << 27 | 1 << 22 | 3, LESS = 2 << 29 | 1 << 27 | 1 << 22 | 7 << 8, BACK = 1 << 29 | 1 << 23 | 1 << 16;
    static byte[] objects() { Out o = new Out().s("MOBJ0200").to(40).i32(500).i32(0).u16(3); int[][] c = {{ADD, 5, 1, LESS, 5, 9, BACK, 0, 0, PLAY, 1, 0}, {PLAY, 1, 0, 1 << 24 | 4 << 16, 0, 0}, {JUMP, 1, 0}}; for (int[] x : c) { o.u16(0x8000).u16(x.length / 3); for (int v : x) o.i32(v); } return o.to(260).toByteArray(); }
    static Out stream(int pid, int code) { Out o = new Out().u8(9, 1).u16(pid).to(10); return code == 0x1b ? o.u8(5, code, 0x61, 0, 0, 0) : code >= 0x90 ? o.u8(5, code).s("eng").u8(0) : o.u8(5, code, 0x31).s("eng"); }
    static byte[] playlist() {
        Out items = new Out().u16(0).u16(3).u16(1); for (int i = 0; i < 3; i++) { Out x = new Out().s("0000" + (i + 1)).s("M2TS").u16(1).u8(0).i32(90000).i32(90000 + 450000 * (i + 1)).to(32); Out n = new Out().u16(0).u16(0).u8(1, 2, 1, 1, 0, 0, 0, 0).u8(0, 0, 0, 0).b(stream(0x1011, 0x1b).toByteArray()).b(stream(0x1100, 0x81).toByteArray()).b(stream(0x1101, 0x83).toByteArray()).b(stream(0x1200, 0x90).toByteArray()).b(stream(0x1400, 0x91).toByteArray()); x.u16(n.size() - 2).b(Arrays.copyOfRange(n.toByteArray(), 2, n.size())); items.u16(x.size()).b(x.toByteArray()); }
        Out sub = new Out().u8(0, 5, 0, 0, 0, 1).u16(26).s("00009").s("M2TS").u8(1, 0, 0, 0, 0).i32(90000).i32(400000).to(34); items.i32(sub.size()).b(sub.toByteArray()); Out marks = new Out().u16(3); for (int i = 0; i < 3; i++) marks.u8(0, 1).u16(i).i32(90000 + i * 1000).u16(0xffff).i32(0);
        Out ext = new Out().i32(60).i32(24).u8(0, 0, 0, 1).i32(0x20002).i32(24).i32(40).i32(0).u16(1).i32(20).u8(0, 8, 0, 0, 0, 1).u16(12).s("00005").s("M2TS").to(80);
        int a = 58, b = a + 4 + items.size(), c = b + 4 + marks.size(); return new Out().s("MPLS0200").i32(a).i32(b).i32(c).to(a).i32(items.size()).b(items.toByteArray()).i32(marks.size()).b(marks.toByteArray()).b(ext.toByteArray()).to(700).toByteArray();
    }
    static byte[] clip() {
        Out o = new Out().s("HDMV0200").i32(60).i32(120).i32(200).to(60).i32(30).u8(0, 1).i32(0).u8(1, 0).i32(0).u16(0).i32(90000).to(120);
        o.i32(60).u8(0, 1).i32(0).u16(0x100).u8(2, 0).u16(0x1011).u8(5, 0x1b, 0x61, 0x30, 0, 0).u16(0x1100).u8(5, 0x81, 0x31).s("eng").to(200); int n = 20; o.i32(400).u16(1).u8(0, 1).u16(0x1011); long k = 1L << 34 | (long) 2 << 18 | n; o.u8((int) (k >> 40), (int) (k >> 32)).i32(k).i32(14); o.to(220); o.i32(4 + 16);
        for (int c = 0; c < 2; c++) { o.i32((long) (c * 10) << 14 | c); o.i32(c * 1000); } for (int i = 0; i < n; i++) o.i32((long) i << 17 | i * 500); return o.to(420).toByteArray();
    }
    static byte[] programs() { Out o = new Out().s("BDJO0200").to(48).i32(10).s("00000").u8(0x48).i32(0).i32(16).u8(1, 0, 1).s("00000").s("eng").u8(0, 0, 0).i32(16).i32(2 << 21 | 1 << 20).s("00001").u8(0).s("00002").u8(0).i32(90).u8(1, 0).u8(1, 0x10).i32(0x7fff0001).u16(0x4000).i32(0).i32(0).u16(0).u16(0x1000).u16(1).u8(1, 0, 0, 0).u8(3, 0x40).u16(9).s("eng").u8(5).s("Title").u8(0).u8(1).s("x").u16(0).u8(5).s("00000").u8(0, 0).u8(5).s("Main1"); return o.u8(3, 2).s("ab").i32(0x7ff).u16(10).s("0123456789").to(260).toByteArray(); }
    static byte[] sounds() { Out o = new Out().s("BCLK0200").i32(100).to(44).u8(0, 3); for (int i = 0; i < 3; i++) o.u8(i == 0 ? 0x30 : 0x10, 0).i32(i * 100).i32(50); return o.to(500).toByteArray(); }
    static byte[] wave() { Out o = new Out().s("RIFF").i32(0).s("WAVEfmt ").u8(16, 0, 0, 0, 1, 0, 2, 0).to(34).u8(16, 0).s("data").u8(200, 0, 0, 0).to(244); return o.toByteArray(); }

    // ---- a transport stream
    static class Ts extends Out {
        Ts put(int pid, byte[] data) { for (int at = 0; at < data.length; ) { int n = Math.min(184, data.length - at), pad = 184 - n; u8(0, 0, 0, 0, 0x47, (at == 0 ? 0x40 : 0) | pid >> 8, pid, pad > 0 ? 0x30 : 0x10); if (pad > 0) { u8(pad - 1); if (pad > 1) u8(0); for (int i = 2; i < pad; i++) u8(255); } write(data, at, n); at += n; } return this; }
        Ts pes(int pid, int id, long t, byte[] data) { Out o = new Out().u8(0, 0, 1, id).u16(id == 0xE0 ? 0 : data.length + 8).u8(0x80, 0x80, 5, (int) (0x21 | t >> 29 & 14), (int) (t >> 22), (int) (1 | t >> 14 & 254), (int) (t >> 7), (int) (1 | t << 1 & 254)); return put(pid, o.b(data).toByteArray()); }
    }
    static byte[] tables(int part) { return part == 0 ? new Out().u8(0, 0, 0xB0, 13, 0, 1, 0xC1, 0, 0, 0, 1, 0xE1, 0, 0, 0, 0, 0).toByteArray() : new Out().u8(0, 2, 0xB0, 43, 0, 1, 0xC1, 0, 0, 0xF0, 0, 0xF0, 0, 0x1b, 0xF0, 0x11, 0xF0, 0, 0x81, 0xF1, 0, 0xF0, 0, 0x83, 0xF1, 1, 0xF0, 0, 0x90, 0xF2, 0, 0xF0, 0, 0x91, 0xF4, 0, 0xF0, 0).to(47).toByteArray(); }
    static byte[] segment(int type, byte[] d) { return new Out().u8(type).u16(d.length).b(d).toByteArray(); }
    static byte[] palette() { Out o = new Out().u8(0, 0); for (int i = 0; i < 8; i++) o.u8(i, 100 + i * 10, 128, 128, 255); return segment(0x14, o.toByteArray()); }
    static byte[] picture(int id, int w, int h) { Out r = new Out(); for (int y = 0; y < h; y++) r.u8(0, 0x80 | w, 1 + y % 7, 0, 0); return segment(0x15, new Out().u16(id).u8(0, 0xC0, 0).u16(r.size() + 4).u16(w).u16(h).b(r.toByteArray()).toByteArray()); }
    static byte[] page() { // two pages of menu buttons
        Out o = new Out().u8(0, 0, 0, 0).to(14).u8(0, 0, 0).u8(2);
        for (int g = 0; g < 2; g++) { o.u8(g, 0).to(o.size() + 8); o.u8(1, 0).u16(0).u16(0).u16(1920).u16(1080); o = new Out().b(o.toByteArray()); o.u8(1).u8(0, 0, 90, 0).u8(1).u16(1).u8(0, 0).u16(10).u16(10).u8(0, 0); o.u8(1).u16(1).u16(0).u8(0, 2); for (int k = 0; k < 2; k++) { o.u16(k + 1).u8(1).u16(k + 1).u16(k + 1).u8(k == 0 ? 0 : 128).u16(100).u16(100 + 50 * k).u16(1).u16(2).u16(k + 1).u16(k + 1).u16(1).u16(2).u8(128, 0).u16(1).u16(2).u8(0, 1).u16(2).u16(2).u16(2).i32(ADD).i32(5).i32(1).i32(PLAY).i32(1).i32(0); } }
        return segment(0x18, new Out().u16(1920).u16(1080).u8(0x10).u16(0).u8(0x80, 0xC0).b(o.toByteArray()).toByteArray());
    }
    static byte[] film() {
        Ts t = new Ts(); t.put(0, tables(0)); t.put(0x100, tables(1)); byte[] v = new byte[900], ac3 = new byte[768], hd = new byte[640]; for (int i = 0; i < v.length; i++) v[i] = (byte) (i * 7 + 1); ac3[0] = 0x0B; ac3[1] = 0x77; ac3[4] = 0x1C; ac3[5] = 0x40; for (int i = 0; i < 16; i++) { int o = i * 40; hd[o + 1] = 20; if (i == 0) p32(hd, o + 4, 0xF8726FBAL); }
        byte[] sub = new Out().b(segment(0x16, new Out().u16(1920).u16(1080).u8(0x10).u16(0).u8(0x80, 0, 0, 1).u16(1).u8(0, 0xC0).u16(100).u16(900).u16(1).u16(1).u16(20).u16(10).toByteArray())).b(palette()).b(picture(1, 40, 20)).b(segment(0x80, new byte[0])).toByteArray(), menu = new Out().b(page()).b(palette()).b(picture(1, 40, 20)).b(picture(2, 50, 30)).b(segment(0x80, new byte[0])).toByteArray();
        for (int i = 0; i < 6; i++) { long at = 180000 + i * 7500; t.pes(0x1011, 0xE0, at, v); t.pes(0x1100, 0xBD, at, ac3); t.pes(0x1101, 0xBD, at, hd); t.pes(0x1200, 0xBD, at, sub); t.pes(0x1400, 0xBD, at, menu); t.pes(0x1012, 0xE0, at, v); } return t.toByteArray();
    }

    // ---- images: UDF as on Blu-ray discs, and ISO 9660
    static final int S = 2048;
    static byte[] entry(int tag, int type, int size, byte[] where) { byte[] b = new byte[S]; int head = tag == 261 ? 176 : 216; l16(b, 0, tag); l16(b, 34, type); l32(b, 56, size); l32(b, head - 4, where.length); System.arraycopy(where, 0, b, head, where.length); return b; }
    static byte[] at(int type, int len, int block, int part) { byte[] b = new byte[type == 1 ? 16 : 8]; l32(b, 0, len); l32(b, 4, block); if (type == 1) l16(b, 8, part); return b; }
    static byte[] named(String n, int dir, int block) { byte[] b = new byte[38 + n.length() + 1 + 3 & ~3]; l16(b, 0, 257); b[18] = (byte) (dir << 1); b[19] = (byte) (n.length() + 1); l32(b, 20, S); l32(b, 24, block); l16(b, 28, 1); b[38] = 8; for (int i = 0; i < n.length(); i++) b[39 + i] = (byte) n.charAt(i); return b; }
    static byte[] udf() {
        byte[][] disk = new byte[420][]; int start = 300, meta = start + 1; byte[] b = new byte[S]; l16(b, 0, 2); l32(b, 16, 4 * S); l32(b, 20, 32); disk[256] = b; b = new byte[S]; l16(b, 0, 5); l32(b, 188, start); disk[32] = b;
        b = new byte[S]; l16(b, 0, 6); b[84] = 8; b[85] = 'T'; b[211] = 2; l32(b, 248, S); l32(b, 252, 0); l16(b, 256, 1); l32(b, 268, 2); b[440] = 1; b[441] = 6; b[446] = 2; b[447] = 64; byte[] m = "*UDF Metadata Partition".getBytes(); System.arraycopy(m, 0, b, 451, m.length); disk[33] = b; b = new byte[S]; l16(b, 0, 8); disk[34] = b;
        disk[start] = entry(266, 0, 64 * S, at(0, 64 * S, 1, 0)); b = new byte[S]; l16(b, 0, 256); l32(b, 404, 1); l16(b, 408, 1); disk[meta] = b;
        Object[][] files = {{"index.bdmv", index()}, {"MovieObject.bdmv", objects()}, {"PLAYLIST", null}, {"00001.mpls", playlist()}}; int data = 70, k = 10; Out top = new Out().b(named("", 1, 1)).b(named("BDMV", 1, 3)), in = new Out(), list = new Out(); byte[] t = top.toByteArray(); t[18] = 10; disk[meta + 1] = entry(266, 3, t.length, t); // the folder's own list lies in its entry
        for (Object[] f : files) { if (f[1] == null) { in.b(named("PLAYLIST", 1, 5)); continue; } byte[] c = (byte[]) f[1]; (((String) f[0]).endsWith("mpls") ? list : in).b(named((String) f[0], 0, k)); disk[meta + k++] = entry(261, 1, c.length, new Out().b(at(1, c.length, data, 0)).toByteArray()); disk[start + data++] = Arrays.copyOf(c, S); }
        disk[meta + 3] = entry(266, 0, in.size(), at(0, in.size(), 4, 0)); disk[meta + 4] = Arrays.copyOf(in.toByteArray(), S); disk[meta + 5] = entry(266, 1, list.size(), at(1, list.size(), 6, 1)); disk[meta + 6] = Arrays.copyOf(list.toByteArray(), S); Out o = new Out(); for (byte[] x : disk) o.b(x == null ? new byte[S] : x); return o.toByteArray();
    }
    static byte[] record(String n, int dir, int at, int size) { byte[] b = new byte[33 + n.length() + 1 & ~1]; b[0] = (byte) b.length; l32(b, 2, at); l32(b, 10, size); b[25] = (byte) (dir * 2); b[32] = (byte) n.length(); for (int i = 0; i < n.length(); i++) b[33 + i] = (byte) n.charAt(i); return b; }
    static byte[] iso() {
        byte[] d = new byte[S * 40]; for (int i = 16; i < 18; i++) { d[i * S] = (byte) (i == 16 ? 1 : 255); System.arraycopy("CD001".getBytes(), 0, d, i * S + 1, 5); } System.arraycopy(record("\0", 1, 20, S), 0, d, 16 * S + 156, 34);
        byte[] r = new Out().b(record("\0", 1, 20, S)).b(record("\1", 1, 20, S)).b(record("BDMV", 1, 21, S)).toByteArray(), k = new Out().b(record("\0", 1, 21, S)).b(record("INDEX.BDM;1", 0, 22, 300)).b(record("MOVIEOBJ.BDM;1", 0, 23, 260)).toByteArray(); System.arraycopy(r, 0, d, 20 * S, r.length); System.arraycopy(k, 0, d, 21 * S, k.length); System.arraycopy(index(), 0, d, 22 * S, 300); System.arraycopy(objects(), 0, d, 23 * S, 260); return d;
    }

    // ---- DVD tables
    static byte[] chain(int programs, int next) { // a program chain: commands, a map of programs, cells, and where they lie
        byte[] b = new byte[512]; b[2] = (byte) programs; b[3] = (byte) programs; b[6] = 0x10; b[7] = 0x40; for (int i = 0; i < 8; i++) p16(b, 0xC + i * 2, 0x8000); for (int i = 0; i < 32; i++) p32(b, 0x1C + i * 4, 0x80000000L); p16(b, 0x9C, next); p16(b, 0x9E, 1); p16(b, 0xA0, 1); int c = 0xEC, m = c + 8 + 5 * 8, p = m + 4, w = p + programs * 24; p16(b, 0xE4, c); p16(b, 0xE6, m); p16(b, 0xE8, p); p16(b, 0xEA, w);
        p16(b, c, 2); p16(b, c + 2, 2); p16(b, c + 4, 1); long[] v = {0x7100000000050000L, 0x6300000100010000L, 0x2004000000000001L, 0x3002000000010000L, 0x2001000000000001L}; for (int i = 0; i < 5; i++) { p32(b, c + 8 + i * 8, v[i] >>> 32); p32(b, c + 12 + i * 8, v[i]); }
        for (int i = 0; i < programs; i++) { b[m + i] = (byte) (i + 1); int o = p + i * 24; b[o + 3] = 1; b[o + 6] = 5; b[o + 7] = 0x40; p32(b, o + 8, i * 4); p32(b, o + 16, i * 4 + 2); p32(b, o + 20, i * 4 + 3); p16(b, w + i * 4, 1); b[w + i * 4 + 3] = (byte) (i + 1); } return b;
    }
    static byte[] ifo(boolean disc) {
        byte[] f = new byte[S * 9]; System.arraycopy((disc ? "DVDVIDEO-VMG" : "DVDVIDEO-VTS").getBytes(), 0, f, 0, 12); p16(f, 0x3E, 1); for (int o = 0x100; o <= 0x200; o += 0x100) { p16(f, o, 0x4C00); p16(f, o + 2, 2); p16(f, o + 0x54, 2); f[o + 4] = 4; f[o + 6] = 'e'; f[o + 7] = 'n'; }
        int c = 5 * S, m = 2 * S; if (disc) { p32(f, 0x84, 0x400); System.arraycopy(chain(1, 0), 0, f, 0x400, 512); p32(f, 0xC4, 1); p16(f, S, 1); f[S + 9] = 1; p16(f, S + 10, 2); f[S + 14] = 1; f[S + 15] = 1; p32(f, 0xC8, 2); }
        else { p32(f, 0xC8, 1); p16(f, S, 1); p32(f, S + 4, 19); p32(f, S + 8, 12); p16(f, S + 12, 1); p16(f, S + 14, 1); p16(f, S + 16, 1); p16(f, S + 18, 2); p32(f, 0xCC, 5); p32(f, 0xD0, 2); p16(f, c, 2); for (int i = 0; i < 2; i++) { f[c + 8 + i * 8] = (byte) (0x81 + i); p32(f, c + 12 + i * 8, 24 + i * 512); System.arraycopy(chain(2, i == 0 ? 2 : 0), 0, f, c + 24 + i * 512, 512); } }
        p16(f, m, 1); p16(f, m + 8, 0x656E); p32(f, m + 12, 16); p16(f, m + 16, 1); f[m + 24] = (byte) (disc ? 0x82 : 0x83); p32(f, m + 28, 24); System.arraycopy(chain(1, 0), 0, f, m + 40, 512);
        for (int o = 0xD8; o <= 0xE0; o += 8) { if (disc && o == 0xE0) break; p32(f, o, 7); p32(f, o + 4, 8); } p32(f, 7 * S + 4, 8 + 24 - 1); for (int i = 0; i < 2; i++) { p16(f, 7 * S + 8 + i * 12, 1); f[7 * S + 10 + i * 12] = (byte) (i + 1); p32(f, 7 * S + 12 + i * 12, i * 4); p32(f, 7 * S + 16 + i * 12, i * 4 + 3); } p32(f, 8 * S, 4 + 8 - 1); p32(f, 8 * S + 8, 4); return f;
    }
    static byte[] recording() {
        byte[] f = new byte[S * 12]; for (int i = 0; i < 12; i++) { int o = i * S; p32(f, o, 0x1BA); if (i % 4 == 0) { p32(f, o + 0x26, 0x1BF); p16(f, o + 0x2A, 0x3D4); p32(f, o + 0x39, 90000 + i * 11000); p32(f, o + 0x3D, 90000 + i * 11000 + 40000); p16(f, o + 0x8D, 1); p32(f, o + 0x8F, 90000); p32(f, o + 0x93, 0xFFFFFFFFL); p16(f, o + 0x9B, 0x1000); f[o + 0x9E] = 2; for (int k = 0; k < 2; k++) { int q = o + 0xBB + k * 18; f[q] = 0x44; f[q + 1] = 1; f[q + 2] = 100; f[q + 3] = 4; f[q + 4] = 1; f[q + 5] = 90; f[q + 6] = 1; f[q + 7] = 2; } } else { boolean sub = i % 4 == 2; int q = o + 14, n = sub ? 200 : 1900; p32(f, q, sub ? 0x1BD : 0x1E0); p16(f, q + 4, n); f[q + 6] = (byte) 0x81; f[q + 7] = (byte) 0x80; f[q + 8] = 5; f[q + 9] = 0x21; f[q + 11] = 5; f[q + 13] = (byte) (i * 9 + 1); if (sub) { f[q + 14] = 0x20; System.arraycopy(drawing(), 0, f, q + 15, 90); } } } return f;
    }
    static byte[] drawing() { byte[] d = new byte[90]; p16(d, 0, 90); p16(d, 2, 40); for (int i = 4; i < 40; i++) d[i] = (byte) (i * 5 + 0x10); p16(d, 40, 0); p16(d, 42, 40); byte[] c = {0, 3, 0x32, 0x10, 4, (byte) 0xFF, (byte) 0xF0, 5, 0, 0x10, 0x20, 0, 0x10, 0x20, 6, 0, 4, 0, 20, (byte) 255}; System.arraycopy(c, 0, d, 44, c.length); return d; }

    // ---- both eyes in one stream
    static class Bits { final Out o = new Out(); int v, n; Bits u(int x, int k) { while (k-- > 0) { v = v << 1 | x >> k & 1; if (++n == 8) { o.u8(v); n = v = 0; } } return this; } Bits ue(int... all) { for (int x : all) { x++; int k = 32 - Integer.numberOfLeadingZeros(x); u(0, k - 1).u(x, k); } return this; } byte[] end() { u(1, 1); while (n > 0) u(0, 1); return o.toByteArray(); } }
    static Out unit(int... head) { return new Out().u8(0, 0, 0, 1).u8(head); }
    static byte[] eyes() {
        Out o = new Out(); for (int v = 0; v < 2; v++) { o.b(unit(v == 0 ? 0x67 : 0x6F).b(new Bits().u(v == 0 ? 100 : 128, 8).u(0, 8).u(41, 8).ue(v, 1, 0, 0).u(0, 2).ue(4, 0, 4, 3).u(0, 1).ue(119, 67).u(1, 1).u(1, 1).u(0, 2).end()).toByteArray()); o.b(unit(0x68).b(new Bits().ue(v, v).u(1, 1).u(0, 1).ue(0, 0, 0).u(0, 3).ue(0, 0, 0).u(4, 3).end()).toByteArray());
            Bits s = new Bits().ue(0, v == 0 ? 7 : 5, v).u(0, 8).ue(0).u(0, 8); if (v == 1) s.u(0, 1).u(0, 1); s.u(0, 2); if (v == 1) s.ue(0); s.ue(0, 1); while (s.n > 0) s.u(1, 1); byte[] d = new byte[300]; for (int i = 0; i < 300; i++) d[i] = (byte) (i % 50 == 0 ? 0 : i * 3 | 4); o.b((v == 0 ? unit(0x65) : unit(0x74, 0x00, 0x00, 0x07)).b(s.o.toByteArray()).b(d).toByteArray()); } return o.toByteArray();
    }

    // ---- what reads them
    static abstract class Kind { final String name; byte[] good; Kind(String n) { name = n; } abstract byte[] make(); abstract void read(byte[] b) throws Exception; /** Whoever calls this reader takes any exception as a refusal. */ boolean guarded() { return false; } }
    static final class Mem implements Disk { final byte[] d; Mem(byte[] b) { d = b; } public void read(long at, byte[] b, int o, int n) throws IOException { if (at < 0 || at + n > d.length) throw new EOFException(); System.arraycopy(d, (int) at, b, o, n); } public void peek(long at, byte[] b) throws IOException { read(at, b, 0, b.length); } public void close() { } }
    /** Files in memory as a disc. */
    static final class Files extends Udf {
        private static final class F extends Node { final byte[] b; F(String n, byte[] b) { super(n, false); this.b = b; size = b.length; } } private final Map<String, F> all = new HashMap<String, F>(); Files() { super("test"); } Files add(String n, byte[] b) { all.put(n, new F(n, b)); return this; }
        @Override Node find(String p) { return all.get(p); } @Override int read(Node f, long at, byte[] b, int o, int n) { if (at < 0) throw new IllegalArgumentException("reads before the start"); if (at >= f.size) return -1; n = (int) Math.min(n, f.size - at); System.arraycopy(((F) f).b, (int) at, b, o, n); return n; } @Override void peek(Node f, long at, byte[] b) { read(f, at, b, 0, b.length); } @Override public void close() { }
    }
    static void packets(byte[] b, int pid, Subs s, DvdOverlay d) { for (int i = 0; (i + 1) * 192 <= b.length; i++) { int o = i * 192 + 4, id = (b[o + 1] & 31) << 8 | b[o + 2] & 255, c = b[o + 3] >> 4 & 3, q = (c & 1) == 0 ? 188 : c == 3 ? 5 + (b[o + 4] & 255) : 4; if (s != null && id == pid) s.packet(id, i, b, o, q); if (d != null && (id == DvdClip.NAV || id >= DvdClip.SUB && id < DvdClip.SUB + 32)) d.packet(id, b, o, q); } }
    static final Subs.Listener NOBODY = new Subs.Listener() { public void changed(List<Subs.Pic> p, boolean h) { for (Subs.Pic x : p) if (x.w < 0 || x.h < 0) throw new IllegalStateException("size"); } };
    static class Menu implements Hdmv.Player { final int[] own = new int[128], all = new int[4096]; final Udf disc; Menu(Udf d) { disc = d; own[10] = own[11] = 0xffff; } public int reg(int n) { return n < 0 ? own[n & 127] : all[n & 4095]; } public void set(int n, int v) { if (n < 0) own[n & 127] = v; else all[n & 4095] = v; } public void title(int n) { } public boolean validTitle(int n) { return n >= 0 && n < 3; } public boolean play(int l, int i, int m) { return l == 1; } public boolean restore(int l, int i, long t) { return true; } public void stopList() { } public void link(int i, int m) { } public void still(boolean on) { } public void sound(int id) { } public void show() { bdjrt.awt.Recorder.take(); } public Udf disc() { return disc; } public Object[] graphics() { return new Object[]{"film", 0x1400}; } public boolean hdr() { return false; } volatile boolean ready; public void log(String s) { if (s.startsWith("menu graphics") || s.startsWith("menu page")) ready = true; } }
    static void menu(byte[] objects, byte[] film) throws Exception {
        Menu m = new Menu(new Files().add("film", film)); Hdmv h; try { h = new Hdmv(m, objects); } catch (RuntimeException e) { throw new IOException(e); } h.start(0); long end = System.nanoTime() + 30000000L; while (!m.ready && h.place() != null && System.nanoTime() < end) Thread.yield(); for (int i = 0; i < 6; i++) h.tick(); for (int k : new int[]{13, 15, 16, 12, 1, 11, 14, 16}) { h.key(k); h.tick(); } h.point(120, 130); h.tick(); h.suspend(); h.ended(); h.start(1); h.leave();
    }
    /** Takes the drawing of the menus away. */ static final bdjrt.awt.Toolkit.Host HOST = new bdjrt.awt.Toolkit.Host() { public Image decode(byte[] f) { return new Image(1, 1, new int[1]); } public void show() { bdjrt.awt.Recorder.take(); } public int[] read(Image i) { return new int[i.w * i.h]; } public Image text(bdjrt.awt.Font f, String s, int c) { return new Image(1, 1, new int[1]); } public int[] fontMetrics(bdjrt.awt.Font f) { return new int[]{10, 3, 1, 10}; } public int textWidth(bdjrt.awt.Font f, String s) { return s.length() * 8; } public String[] fontName(File f) { return null; } };
    static File scratch;
    static final List<Kind> KINDS = new ArrayList<Kind>(); static { Collections.addAll(KINDS,
        new Kind("image-udf") { byte[] make() { return udf(); } void read(byte[] b) throws Exception { image(b); } },
        new Kind("image-iso9660") { byte[] make() { return iso(); } void read(byte[] b) throws Exception { image(b); } },
        new Kind("index") { byte[] make() { return index(); } void read(byte[] b) throws Exception { BdFiles.titles(b); } },
        new Kind("objects") { byte[] make() { return objects(); } void read(byte[] b) throws Exception { menu(b, film()); } },
        new Kind("first-command") { byte[] make() { return objects(); } void read(byte[] b) throws Exception { BdFiles.hdmv(b, 1); } boolean guarded() { return true; } },
        new Kind("playlist") { byte[] make() { return playlist(); } boolean guarded() { return true; } void read(byte[] b) throws Exception { BdFiles.Playlist l = BdFiles.playlist(b, 1); BdFiles.film(Collections.singletonList(l)); l.once(); } },
        new Kind("clip-info") { byte[] make() { return clip(); } boolean guarded() { return true; } void read(byte[] b) throws Exception { BdFiles.video(b, 0x1011); for (long t : new long[]{0, 100000, Long.MAX_VALUE}) BdFiles.entry(b, t); BdFiles.clipStart(b); } },
        new Kind("java-list") { byte[] make() { return programs(); } boolean guarded() { return true; } void read(byte[] b) throws Exception { BdFiles.bdjo(b); } },
        new Kind("sounds") { byte[] make() { return sounds(); } boolean guarded() { return true; } void read(byte[] b) throws Exception { new SoundBank(b); } },
        new Kind("wave") { byte[] make() { return wave(); } boolean guarded() { return true; } void read(byte[] b) throws Exception { SoundBank.file(b); } },
        new Kind("subtitles") { byte[] make() { return film(); } void read(byte[] b) { Subs s = new Subs(NOBODY); s.clip("a"); s.select(0x1200, true, false, 90000); packets(b, 0x1200, s, null); for (int i = -1; i < 12; i++) s.time(i * 83); } },
        new Kind("menu-graphics") { byte[] make() { return film(); } void read(byte[] b) throws Exception { menu(objects(), b); } },
        new Kind("stream") { byte[] make() { return film(); } boolean guarded() { return true; } void read(byte[] b) throws Exception { Files f = new Files().add("a", b).add("BDMV/STREAM/SSIF/00001.ssif", b); TsSource t = new TsSource(f, "a", 0x1100, new Subs(NOBODY), false); byte[] x = new byte[50000]; for (long p = 0; ; ) { int n = t.readAt(p, x, 0, x.length); if (n <= 0) break; p += n; } t.startAt(3); for (long p = 0; p < 9000000; p += 1700000) t.readAt(p, x, 0, 500); CodecPlayer.Pic p = new CodecPlayer.Pic(); Eye e = new Eye(f, "none", "BDMV/STREAM/SSIF/00001.ssif", 187500); for (int i = 0; i < 6; i++) e.add(p, 180000 + i * 7500); } },
        new Kind("sound-track") { byte[] make() { return film(); } boolean guarded() { return true; } void read(byte[] b) throws Exception { for (int type : new int[]{0x81, 0x83}) for (int raw : RawFrames.kinds(type)) { AudioReader r = new AudioReader(new Files().add("a", b), "a", type == 0x81 ? 0x1100 : 0x1101, type); r.copy = type == 0x83 && raw == RawFrames.AC3; r.seek(200000); RawFrames f = new RawFrames(raw); while (r.next()) { f.add(r.data, r.from, r.size, r.pts); while (f.next()) if (f.from < 0 || f.from + f.len > f.data.length) throw new IllegalStateException("outside"); } } } },
        new Kind("dvd-disc-table") { byte[] make() { return ifo(true); } void read(byte[] b) throws Exception { dvd(b, ifo(false), recording()); } },
        new Kind("dvd-title-table") { byte[] make() { return ifo(false); } void read(byte[] b) throws Exception { dvd(ifo(true), b, recording()); } },
        new Kind("dvd-recording") { byte[] make() { return recording(); } void read(byte[] b) throws Exception { dvd(ifo(true), ifo(false), b); } },
        new Kind("video-cd") { byte[] make() { return VcdTest.image(true); } void read(byte[] b) throws Exception { vcd(b); } },
        new Kind("both-eyes") { byte[] make() { return eyes(); } boolean guarded() { return true; } void read(byte[] b) throws Exception { Merge m = new Merge(); m.pair(b, b.length); m.pair(b, b.length); } }); }
    static void image(byte[] b) throws Exception { Udf u = Iso9660.open(new Mem(b)); u.find("BDMV/STREAM/SSIF"); if (u.find("BDMV/index.bdmv") != null) BdFiles.threeD(u); DvdCore.is(u); File to = new File(scratch, "out"); Extract.to(u, to, new Extract.Progress() { public void at(long d, long t) { } }); File[] f = scratch.listFiles(); if (f.length != 1) throw new IllegalStateException("wrote outside its folder: " + Arrays.toString(f)); }
    static void dvd(byte[] disc, byte[] set, byte[] film) throws Exception {
        Files f = new Files().add("VIDEO_TS/VIDEO_TS.IFO", disc).add("VIDEO_TS/VTS_01_0.IFO", set).add("VIDEO_TS/VIDEO_TS.VOB", film).add("VIDEO_TS/VTS_01_0.VOB", film).add("VIDEO_TS/VTS_01_1.VOB", film); final String[] now = new String[1];
        DvdCore c = new DvdCore(f, new DiscCore.Video() { public void open(String s, long ms, boolean p, int a, long first) { now[0] = s; } public boolean audio(int p) { return true; } public void pause(boolean on) { } public void close() { } public long position() { return 500; } public boolean finished() { return false; } }, NOBODY, "en", "US");
        c.start(); for (int k : new int[]{16, 13, 16}) { DvdClip x = now[0] == null ? null : c.disc().clip(now[0]); if (x != null) { byte[] b = new byte[DvdClip.UNIT * 4]; long at = x.entry(300) * 192; for (int i = 0, n; i < 20 && (n = x.read(at, b, 0, b.length)) > 0; i++, at += n) packets(Arrays.copyOf(b, n), 0, null, x.overlay); for (int i = 0; i < 8; i++) { DvdOverlay.Buttons q = x.overlay.at(i * 200); if (q != null) x.overlay.highlight(q, 1 + i % 2, i % 3 == 0); x.overlay.select(0, true); x.overlay.time(i * 200); } x.overlay.button(300, 300); } c.key(k); } c.playMain(); c.stop();
    }

    static void vcd(byte[] b) throws Exception {
        Udf u = Iso9660.open(new Mem(b)); if (!VcdCore.is(u)) return; VcdTest.Fake v = new VcdTest.Fake(); VcdCore c = new VcdCore(u, v, NOBODY); c.start(); byte[] x = new byte[DvdClip.UNIT * 4];
        for (int k : new int[]{Ui.MENU, 13, 16, 1, 2, Ui.TOP, 16}) { DvdClip d = v.name == null ? null : c.disc().clip(v.name); if (d != null) try { long at = d.entry(300) * 192; for (int i = 0, n; i < 30 && (n = d.read(at, x, 0, x.length)) > 0; i++) at += n; } catch (IOException e) { } c.point(900, 300); c.key(k); c.userSeek(400); c.state(); } c.playMain(); c.stop();
    }

    // ---- damage
    static Random chance(String kind, int no) { return new Random(kind.hashCode() * 1000003L + no); }
    static byte[] damage(Kind k, int no) {
        byte[] b = k.good.clone(); Random r = chance(k.name, no); if (no == 0) return b; List<Integer> used = new ArrayList<Integer>(); for (int i = 0; i + 16 <= b.length; i += 16) for (int j = 0; j < 16; j++) if (b[i + j] != 0) { used.add(i); break; }
        for (int n = 1 + r.nextInt(r.nextInt(4) == 0 ? 20 : 4); n > 0 && b.length > 4; n--) {
            int o = Math.min(b.length - 4, used.get(r.nextInt(used.size())) + r.nextInt(16)); if (o < 0) o = 0; int[] odd = {0, 1, 0xff, 0x7f, 0x80, 0xffff, 0x7fff, 0x8000, -1, 0x7fffffff, 0x80000000, b.length, b.length - 1, o, o + 4, o & ~2047, r.nextInt()};
            int v = odd[r.nextInt(odd.length)]; switch (r.nextInt(9)) {
                case 0: b[o] ^= 1 << r.nextInt(8); break; case 1: b[o] = (byte) v; break; case 2: p16(b, o, v); break; case 3: p32(b, o, v); break; case 4: l16(b, o, v); break; case 5: l32(b, o, v); break;
                case 6: Arrays.fill(b, o, Math.min(b.length, o + 1 + r.nextInt(64)), (byte) (r.nextBoolean() ? 0 : 255)); break;
                case 7: { int from = r.nextInt(b.length), len = Math.min(1 + r.nextInt(200), b.length - Math.max(o, from)); System.arraycopy(b, from, b, o, len); break; }
                default: if (r.nextInt(3) == 0) b = Arrays.copyOf(b, r.nextInt(4) == 0 ? r.nextInt(b.length) : Math.max(1, o)); else b[o] += r.nextBoolean() ? 1 : -1;
            } while (!used.isEmpty() && used.get(used.size() - 1) >= b.length) used.remove(used.size() - 1); if (used.isEmpty()) break;
        } if (r.nextInt(12) == 0 && b.length < 60000) { int n = b.length; b = Arrays.copyOf(b, n + r.nextInt(300000)); if (r.nextBoolean()) for (int i = n; i < b.length; i++) b[i] = b[i - n]; } // enough behind it for tables that claim to be long
        return b;
    }
    /** Files made to ask for far more than they hold; chance hardly ever finds these. */
    static Map<String, byte[]> traps(String kind) {
        Map<String, byte[]> m = new LinkedHashMap<String, byte[]>();
        if (kind.equals("playlist")) { byte[] b = Arrays.copyOf(playlist(), 400000); int a = 58; p16(b, a + 6, 65535); Arrays.fill(b, a + 10, b.length, (byte) 0); m.put("65535 items of no length", b); b = b.clone(); Arrays.fill(b, a + 10, b.length, (byte) 255); for (int i = a + 10; i < b.length; i += 2) b[i] = 0; m.put("items full of tracks", b);
            b = playlist(); int at = 58 + 4 + 6; b = Arrays.copyOf(b, 200000); p16(b, 58 + 6, 65535); for (int i = 0; i < 65535; i++) { int o = at + i * 2; if (o + 60 > b.length) break; p16(b, o, 0); b[o + 1] = 0; } for (int i = at + 140000; i < b.length; i++) b[i] = 1; m.put("items inside one another", b); }
        if (kind.equals("dvd-title-table")) { byte[] b = Arrays.copyOf(ifo(false), 700000); int c = 5 * S; for (int i = 0; i < 20000 && c + 16 + i * 8 < b.length; i++) p32(b, c + 12 + i * 8, 200000); p16(b, c, 20000); byte[] p = new byte[0xEC]; p[2] = p[3] = (byte) 255; p16(p, 0xE4, 0xEC); System.arraycopy(p, 0, b, c + 200000, p.length); p16(b, c + 200000 + 0xEC, 40000); m.put("20000 chains with 40000 commands each", b); }
        if (kind.equals("objects")) { Out o = new Out().s("MOBJ0200").to(48).u16(65535); for (int i = 0; i < 65535; i++) o.u16(0).u16(0); m.put("65535 empty programs", o.toByteArray()); o = new Out().s("MOBJ0200").to(48).u16(2); for (int i = 0; i < 2; i++) o.u16(0x8000).u16(1).i32(JUMP & ~(3 << 24) | 1 << 24).i32(1 - i).i32(0); m.put("two programs that call each other", o.toByteArray()); }
        if (kind.equals("subtitles") || kind.equals("menu-graphics")) { int pid = kind.equals("subtitles") ? 0x1200 : 0x1400; Ts t = new Ts(); t.put(0, tables(0)); t.put(0x100, tables(1)); Out d = new Out(); if (pid == 0x1200) { Out x = new Out().u16(1920).u16(1080).u8(0x10).u16(0).u8(0x80, 0, 0, 255); for (int i = 0; i < 255; i++) x.u16(1).u8(0, 0).u16(0).u16(0); d.b(segment(0x16, x.toByteArray())); } else d.b(page()); d.b(palette()).b(segment(0x15, new Out().u16(1).u8(0, 0xC0, 0).u16(8).u16(4096).u16(4096).u8(1, 2).toByteArray())).b(segment(0x15, new Out().u16(2).u8(0, 0xC0, 0).u16(8).u16(4096).u16(4096).u8(1, 2).toByteArray())).b(segment(0x80, new byte[0])); t.pes(pid, 0xBD, 180000, d.toByteArray()); m.put("the largest pictures many times", t.toByteArray()); }
        if (kind.equals("image-udf")) { byte[] b = udf(); int e = (301 + 10) * S; for (int i = 0; i < 100; i++) { l32(b, e + 176 + i * 16, 0x3FFFF800 | 0x80000000); } l32(b, e + 172, 1600); l32(b, e + 56, -1); l32(b, e + 60, 24); m.put("a file of 100 GB without contents", b); b = udf(); byte[] own = named("AGAIN", 1, 3); System.arraycopy(own, 0, b, (301 + 4) * S, own.length); m.put("a folder inside itself", b); b = udf(); byte[] up = named("..", 1, 1); System.arraycopy(up, 0, b, (301 + 4) * S, up.length); m.put("a folder named ..", b); b = udf(); String n = "../../../out.bdmv"; up = named(n, 0, 10); System.arraycopy(up, 0, b, (301 + 4) * S, up.length); m.put("a file that wants to be elsewhere", b); }
        return m;
    }
    static void clean() { File[] f = scratch.listFiles(); if (f != null) for (File x : f) Extract.delete(x); }
    static volatile String running = ""; static volatile long since;

    /** Null = read or refused in order; else what went wrong. */
    static Throwable run(Kind k, byte[] b) { try { k.read(b); } catch (IOException e) { refused++; } catch (RuntimeException e) { if (!k.guarded()) return e; refused++; } catch (Throwable e) { return e; } return null; }
    static int refused;

    public static void main(String[] a) throws Exception {
        PrintStream none = new PrintStream(new OutputStream() { public void write(int b) { } }); System.setOut(none); System.setErr(none); bdjrt.awt.Toolkit.host = HOST; int count = 0; if (a.length > 1 && a[1].startsWith("x")) { count = Integer.parseInt(a[1].substring(1)); a = new String[]{a[0]}; } scratch = java.nio.file.Files.createTempDirectory("broken").toFile(); String only = a.length > 0 && !a[0].matches("\\d+") ? a[0] : null; int from = only != null && a.length > 1 ? Integer.parseInt(a[1]) : 0, many = only != null && a.length > 1 ? from + 1 : a.length > 0 && only == null ? Integer.parseInt(a[0]) : count > 0 ? count : 3000, bad = 0; final Thread me = Thread.currentThread();
        final Throwable[] elsewhere = new Throwable[1]; Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() { public void uncaughtException(Thread t, Throwable e) { elsewhere[0] = e; if (t == me) { OUT.println("FAIL " + running + ": " + e); OUT.println("failed: 1"); System.exit(1); } } });
        Thread w = new Thread(new Runnable() { public void run() { while (true) { try { Thread.sleep(200); } catch (InterruptedException e) { return; } long s = since; if (s != 0 && System.nanoTime() - s > 10000000000L) { OUT.println("FAIL " + running + " does not come to an end:"); for (StackTraceElement x : me.getStackTrace()) OUT.println("       " + x); OUT.println("failed: 1"); System.exit(1); } } } }); w.setDaemon(true); w.start();
        for (Kind k : KINDS) {
            if (only != null && !k.name.equals(only)) continue; k.good = k.make(); refused = 0; int wrong = 0; long slow = 0; Set<String> told = new HashSet<String>();
            if (from == 0) { Throwable t = null; int before = refused; t = run(k, k.good); if (t != null || refused != before) { bad++; OUT.println("FAIL " + k.name + ": the undamaged one is not read: " + t); } clean(); refused = 0; }
            for (int no = Math.max(1, from); no < many || no == from && from > 0 && no < many; no++) {
                byte[] b = damage(k, no); running = k.name + " " + no; since = System.nanoTime(); if (a.length > 2) { java.nio.file.Files.write(new File(k.name + "-" + no + ".bin").toPath(), b); }
                Throwable t = run(k, b); if (t == null && elsewhere[0] != null) t = elsewhere[0]; elsewhere[0] = null; slow = Math.max(slow, System.nanoTime() - since); since = 0; clean(); if (t == null) continue; wrong++;
                StackTraceElement[] s = t.getStackTrace(); String at = ""; for (StackTraceElement x : s) if (x.getClassName().startsWith("io.github.moondisc") && !x.getClassName().contains("BrokenTest")) { at = x.toString(); break; } if (told.add(t.getClass() + at)) OUT.println("FAIL " + running + ": " + t + " at " + at); if (only != null && a.length > 1) t.printStackTrace(OUT);
            }
            if (from == 0) for (Map.Entry<String, byte[]> e : traps(k.name).entrySet()) { running = k.name + ", " + e.getKey(); since = System.nanoTime(); Throwable t = run(k, e.getValue()); if (t == null) t = elsewhere[0]; elsewhere[0] = null; long took = System.nanoTime() - since; since = 0; clean(); if (t != null) { wrong++; OUT.println("FAIL " + running + ": " + t + (t.getStackTrace().length > 0 ? " at " + t.getStackTrace()[0] : "")); } else OUT.println("ok   " + running + ", " + took / 1000000 + " ms"); }
            if (wrong > 0) bad++; OUT.println((wrong == 0 ? "ok   " : "FAIL ") + k.name + ": " + (many - Math.max(1, from)) + " damaged, " + refused + " refused, " + wrong + " wrong, the slowest took " + slow / 1000000 + " ms");
        }
        clean(); scratch.delete(); OUT.println("failed: " + bad); System.exit(bad == 0 ? 0 : 1);
    }
}
