// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import java.io.*; import java.util.*; import org.videolan.*; import org.videolan.bdjo.*;
/** Parsers for the disc's own tables. Times are in 45 kHz ticks. */
final class BdFiles {
    static final class Item { /** Clip with the picture for the second eye on 3D discs, or null. */ String second; String clip; long in, out, title; StreamInfo[][] streams = new StreamInfo[6][0]; /** Packet ids matching streams; -1 = in another file. */ int[][] pids = new int[6][0]; /** Clip and packet id of each menu graphics stream. */ String[] menuClip = new String[0]; int[] menuPid = new int[0]; private int[] menuSub = new int[0], soundSub = new int[0], soundPid = new int[0]; /** For each sound track that lies in another file, where; else null. */ Music[] music = new Music[0]; int still, stillSeconds; }
    /** A sound track in a clip of its own. Times 45 kHz. */ static final class Music { String clip; int pid, code; long in, out; boolean repeat; boolean same(Music m) { return clip.equals(m.clip) && pid == m.pid && in == m.in; } }
    static final class Playlist { int id; boolean hdr; /** The main clip is the right eye. */ boolean rightFirst; Item[] items; long duration; int[] markType, markItem; long[] mark; List<Integer> chapters = new ArrayList<Integer>(); private long once = -1;
        /** Length without parts that are repeated. */ long once() { if (once < 0) { long n = 0; Set<String> seen = new HashSet<String>(); for (Item i : items) if (seen.add(i.clip + " " + i.in)) n += i.out - i.in; once = n; } return once; } }
    private final byte[] b; private int p; private boolean hdr; private int lastPid, lastSub, realPid; private BdFiles(byte[] b, String sig) throws IOException { this.b = b; if (b.length < 8 || !str(0, 4).equals(sig)) throw new IOException("bad " + sig + " file"); }
    private int u8() { return b[p++] & 255; } private int u16() { return u8() << 8 | u8(); } private int i32() { return u16() << 16 | u16(); } private long u32() { return i32() & 0xFFFFFFFFL; } private String str(int o, int n) { StringBuilder s = new StringBuilder(); for (int i = 0; i < n; i++) s.append((char) (b[o + i] & 255)); return s.toString(); } private String str(int n) { String s = str(p, n); p += n; return s; }
    /** Whether a disc has films in 3D: it says so in its index, and keeps the interleaved files of both eyes in a folder of their own. */
    static boolean threeD(Udf fs) throws IOException { byte[] b = fs.bytes("BDMV/index.bdmv"); Udf.Node n = fs.find("BDMV/STREAM/SSIF"); return b.length > 44 && (b[44] & 0x20) != 0 || n != null && n.dir && !fs.list(n).isEmpty(); }
    static byte[] read(File f) throws IOException { RandomAccessFile r = new RandomAccessFile(f, "r"); try { if (r.length() > Udf.MOST) throw new IOException(f.getName() + ": " + r.length() + " bytes"); byte[] b = new byte[(int) r.length()]; r.readFully(b); return b; } finally { r.close(); } }
    /** Element 0 is the top menu, the last one the first-play object. */
    static TitleInfo[] titles(byte[] file) throws IOException { try { return titles0(file); } catch (RuntimeException e) { throw new IOException(L.t("e_udf", "index.bdmv"), e); } }
    private static TitleInfo[] titles0(byte[] file) throws IOException {
        BdFiles f = new BdFiles(file, "INDX"); f.p = 8; f.p = f.i32() + 4; TitleInfo first = f.object(65535), top = f.object(0); int n = f.u16(); TitleInfo[] t = new TitleInfo[n + 2]; t[0] = top; t[n + 1] = first; for (int i = 1; i <= n; i++) t[i] = f.object(i); return t;
    }
    private TitleInfo object(int title) { int type = u8() >> 6; p += 3; int play = u8() >> 6; p++; if (type == 2) { String s = str(5); p++; return new TitleInfo(title, 2, play, Integer.parseInt(s)); } int id = u16(); p += 4; return new TitleInfo(title, type, play, id); }
    /** What an HDMV object does first: {kind, number}; kind 1 = go to title, 2 = play playlist, 0 = nothing we understand. */
    static int[] hdmv(byte[] file, int object) throws IOException {
        BdFiles f = new BdFiles(file, "MOBJ"); f.p = 48; int n = f.u16(); for (int i = 0; i < n; i++) { f.p += 2; int c = f.u16(); for (int k = 0; k < c; k++) { int op = f.i32(); long dst = f.u32(); f.i32(); if (i != object) continue; int group = op >>> 27 & 3, sub = op >>> 24 & 7, branch = op >>> 16 & 15; boolean imm = (op >>> 23 & 1) != 0; if (group == 0 && imm) { if (sub == 1 && (branch == 1 || branch == 3)) return new int[]{1, (int) dst}; if (sub == 2 && branch < 3) return new int[]{2, (int) dst}; } } } return new int[]{0, 0};
    }
    static String[] discId(byte[] file) throws IOException { BdFiles f = new BdFiles(file, "BDID"); StringBuilder s = new StringBuilder(); for (int i = 0; i < 16; i++) s.append(String.format("%02x", f.b[44 + i] & 255)); return new String[]{s.toString()}; }
    private String app(boolean align) { int n = u8(); String s = str(n); if (align && (n & 1) == 0) p++; return s; }
    static Bdjo bdjo(byte[] file) throws IOException {
        BdFiles f = new BdFiles(file, "BDJO"); f.p = 48; f.p += 4; String font = f.str(5); int x = f.u8(); TerminalInfo ti = new TerminalInfo(font, x >> 4, (x & 8) != 0, (x & 4) != 0); f.p += 4;
        f.p += 4; AppCache[] c = new AppCache[f.u8()]; f.p++; for (int i = 0; i < c.length; i++) { int t = f.u8(); String r = f.str(5), l = f.str(3); f.p += 3; c[i] = new AppCache(t, r, l); }
        f.p += 4; x = f.i32(); String[] pl = new String[x >>> 21]; for (int i = 0; i < pl.length; i++) { pl[i] = f.str(5); f.p++; } PlayListTable table = new PlayListTable((x >>> 20 & 1) != 0, (x >>> 19 & 1) != 0, pl);
        f.p += 4; AppEntry[] a = new AppEntry[f.u8()]; f.p++;
        for (int i = 0; i < a.length; i++) {
            int control = f.u8(), type = f.u8() >> 4, org = f.i32(); short id = (short) f.u16(); f.p += 10; AppProfile[] pr = new AppProfile[f.u16() >> 12]; for (int k = 0; k < pr.length; k++) { pr[k] = new AppProfile((short) f.u16(), (byte) f.u8(), (byte) f.u8(), (byte) f.u8()); f.p++; }
            short prio = (short) f.u8(); x = f.u8(); int nl = f.u16(), end = f.p + nl; List<String[]> names = new ArrayList<String[]>(); while (f.p < end) { String l = f.str(3); int n = f.u8(); names.add(new String[]{l, new String(f.b, f.p, n, "UTF-8")}); f.p += n; } f.p = end + (nl & 1);
            String icon = f.app(true); short fl = (short) f.u16(); String base = f.app(true), ext = f.app(true), cls = f.app(true); nl = f.u8(); end = f.p + nl; List<String> args = new ArrayList<String>(); while (f.p < end) args.add(f.app(false)); f.p = end + (nl & 1 ^ 1);
            a[i] = new AppEntry(control, type, org, id, pr, prio, x >> 6, x >> 4 & 3, names.toArray(new String[0][]), icon, fl, base, ext, cls, args.toArray(new String[0]));
        }
        int keys = Integer.reverse(f.i32()); return new Bdjo(ti, c, table, a, keys & 0x7FF, f.str(Math.min(f.u16(), f.b.length - f.p)));
    }
    private StreamInfo stream(int sub) {
        int n = u8(), e = p + n, type = u8(); if (type >= 2) sub = u8(); lastSub = -1; int pid = 0; if (type == 2) { lastSub = sub << 8 | u8(); } pid = u16(); realPid = pid; lastPid = type == 2 ? -1 : pid; p = e; n = u8(); e = p + n; int code = u8(), format = 0, rate = 0, ch = 0; String lang = "";
        if (code == 1 || code == 2 || code == 0xea || code == 0x1b || code == 0x24) { int x = u8(); format = x >> 4; rate = x & 15; if (code == 0x24 && p < e && (b[p] >> 4 & 15) != 0) hdr = true; } else if (code == 0x90 || code == 0x91) lang = str(3); else if (code == 0x92) { ch = u8(); lang = str(3); } else { int x = u8(); format = x >> 4; rate = x & 15; lang = str(3); }
        p = e; return new StreamInfo((byte) code, (byte) format, (byte) rate, (char) ch, lang, (byte) 0, (byte) sub);
    }
    static Playlist playlist(byte[] file, int id) throws IOException {
        BdFiles f = new BdFiles(file, "MPLS"); f.p = 8; int po = f.i32(), mo = f.i32(); Playlist l = new Playlist(); l.id = id; f.p = po + 6; l.items = new Item[f.u16()]; f.p += 2;
        for (int i = 0; i < l.items.length; i++) {
            int n = f.u16(), s = f.p; Item t = l.items[i] = new Item(); t.clip = f.str(5); t.in = 0; f.p = s + 12; f.p = s + 12; t.in = f.u32(); t.out = f.u32(); t.still = f.b[s + 29] & 255; t.stillSeconds = (f.b[s + 30] & 255) << 8 | f.b[s + 31] & 255; t.title = l.duration; l.duration += t.out - t.in; f.p = s + 32; if ((f.b[s + 10] >> 4 & 1) != 0) { int angles = f.u8(); f.p += 1 + (angles - 1) * 10; }
            f.p += 4; int[] c = new int[8]; for (int k = 0; k < 8; k++) c[k] = f.u8(); f.p += 4; c[2] += c[6]; try { for (int k = 0; k < 4; k++) { t.streams[k] = new StreamInfo[c[k]]; t.pids[k] = new int[c[k]]; if (k == 1) { t.soundSub = new int[c[k]]; t.soundPid = new int[c[k]]; } if (k == 3) { t.menuClip = new String[c[k]]; t.menuPid = new int[c[k]]; t.menuSub = new int[c[k]]; } for (int q = 0; q < c[k]; q++) { t.streams[k][q] = f.stream(0); t.pids[k][q] = f.lastPid; if (k == 1) { t.soundSub[q] = f.lastSub; t.soundPid[q] = f.realPid; } if (k == 3) { t.menuClip[q] = t.clip; t.menuPid[q] = f.realPid; t.menuSub[q] = f.lastSub; } } } } catch (RuntimeException e) { t.streams = new StreamInfo[6][0]; } if (c[6] > 0) t.streams[2] = java.util.Arrays.copyOf(t.streams[2], c[2] - c[6]); f.p = s + n;
        }
        int subs = (f.b[po + 8] & 255) << 8 | f.b[po + 9] & 255; List<List<String>> paths = new ArrayList<List<String>>(); List<List<Music>> tracks = new ArrayList<List<Music>>(); try { for (int i = 0; i < subs; i++) { long len = f.u32(); int s = f.p; List<String> c = new ArrayList<String>(); List<Music> h = new ArrayList<Music>(); int k = f.b[s + 5] & 255; for (int a = 0, o = s + 6; a < k; a++) { int m = (f.b[o] & 255) << 8 | f.b[o + 1] & 255; c.add(f.str(o + 2, 5)); Music x = new Music(); x.clip = f.str(o + 2, 5); x.repeat = f.b[s + 1] == 2 && (f.b[s + 3] & 1) != 0; f.p = o + 16; x.in = f.u32(); x.out = f.u32(); h.add(x); o += 2 + m; } paths.add(c); tracks.add(h); f.p = s + (int) len; } } catch (RuntimeException e) { }
        for (Item t : l.items) for (int i = 0; i < t.menuSub.length; i++) if (t.menuSub[i] >= 0) { int a = t.menuSub[i] >> 8, b = t.menuSub[i] & 255; t.menuClip[i] = a < paths.size() && b < paths.get(a).size() ? paths.get(a).get(b) : null; }
        for (Item t : l.items) { t.music = new Music[t.soundSub.length]; for (int i = 0; i < t.music.length; i++) { int a = t.soundSub[i] >> 8, b = t.soundSub[i] & 255; if (t.soundSub[i] < 0 || a >= tracks.size() || b >= tracks.get(a).size() || i >= t.streams[1].length || t.streams[1][i] == null) continue; Music x = tracks.get(a).get(b), y = new Music(); y.clip = x.clip; y.in = x.in; y.out = x.out; y.repeat = x.repeat; y.pid = t.soundPid[i]; y.code = t.streams[1][i].getCodingTypeValue() & 255; if (y.out > y.in) t.music[i] = y; } }
        f.p = mo + 4; int n = f.u16(); l.mark = new long[n]; l.markType = new int[n]; l.markItem = new int[n]; for (int i = 0; i < n; i++) { f.p++; l.markType[i] = f.u8(); int r = Math.min(f.u16(), l.items.length - 1); l.markItem[i] = r; l.mark[i] = l.items[r].title + Math.max(0, f.u32() - l.items[r].in); f.p += 6; if (l.markType[i] == 1) l.chapters.add(i); } l.hdr = f.hdr; second(file, l); return l;
    }
    /** 3D lists name the clips for the second eye in an extension: sub path type 8, one clip per item. */
    private static void second(byte[] b, Playlist l) {
        try { int x = i32(b, 16); if (x <= 0) return; l.rightFirst = (b[56] & 0x10) != 0; int n = b[x + 11] & 255; for (int i = 0; i < n; i++) { int e = x + 12 + 12 * i; if (i32(b, e) != 0x20002) continue; int p = x + i32(b, e + 4) + 4, c = (b[p] & 255) << 8 | b[p + 1] & 255; p += 2; for (; c > 0; c--) { int len = i32(b, p); p += 4; if ((b[p + 1] & 255) == 8) { int k = b[p + 5] & 255; for (int o = p + 6, a = 0; a < k && a < l.items.length; a++) { l.items[a].second = new String(b, o + 2, 5, "US-ASCII"); o += 2 + ((b[o] & 255) << 8 | b[o + 1] & 255); } return; } p += len; } } } catch (Exception e) { for (Item i : l.items) i.second = null; }
    }
    /** Time stamp of the first picture in a clip file. */
    /** Length without repeated parts: menus loop the same clip many times. */
    private static long real(Playlist l) { Set<String> once = new HashSet<String>(); long t = 0; for (Item i : l.items) if (once.add(i.clip + i.in)) t += i.out - i.in; return t; }
    /** The film itself. The longest list can be a version with extras cut in, which has fewer languages; so of the long ones take the one with most tracks, then the one in fewest pieces. */
    static Playlist film(List<Playlist> all) {
        long top = 0; for (Playlist l : all) top = Math.max(top, real(l)); Playlist best = null; int most = -1; for (Playlist l : all) { if (l.items.length == 0 || real(l) < top * 7 / 10) continue; int n = 3 * l.items[0].streams[1].length + l.items[0].streams[2].length; if (best == null || n > most || n == most && (l.items.length < best.items.length || l.items.length == best.items.length && real(l) > real(best))) { best = l; most = n; } } return best;
    }
    /** Picture track of a clip: {width, height, dynamic range type, pictures in 1000 seconds or 0, 1 when it is 4:3}. Null = not listed. */
    static int[] video(byte[] b, int pid) {
        try { int p = i32(b, 12) + 5, n = b[p++] & 255; for (; n > 0; n--) { p += 6; int k = b[p] & 255; p += 2; for (; k > 0; k--) { int id = (b[p] & 255) << 8 | b[p + 1] & 255, l = b[p + 2] & 255, type = b[p + 3] & 255; if (id == pid) { int f = b[p + 4] >> 4 & 15; int[][] z = {null, {720, 480}, {720, 576}, {720, 480}, {1920, 1080}, {1280, 720}, {1920, 1080}, {720, 576}, {3840, 2160}}; return f < 1 || f > 8 ? null : new int[]{z[f][0], z[f][1], type == 0x24 && l > 3 ? b[p + 6] >> 4 & 15 : 0, new int[]{0, 23976, 24000, 25000, 29970, 0, 50000, 59940}[Math.min(7, b[p + 4] & 15)], (b[p + 5] >> 4 & 15) == 2 ? 1 : 0}; } p += 3 + l; } } } catch (RuntimeException e) { } return null;
    }
    /** Where to start reading a clip to show a given time: {source packet, time stamp in 45 kHz}, from the clip's own list of key pictures. Null = the list has nothing usable. */
    static long[] entry(byte[] b, long want) {
        try {
            int cpi = i32(b, 16); if (cpi <= 0 || i32(b, cpi) < 4) return null; int map = cpi + 6; if ((b[map + 1] & 255) < 1) return null;
            long n = (b[map + 4] & 255L) << 40 | (b[map + 5] & 255L) << 32 | i32(b, map + 6) & 0xFFFFFFFFL; int coarse = (int) (n >> 18 & 0xFFFF), fine = (int) (n & 0x3FFFF), at = map + i32(b, map + 10), f = at + i32(b, at); long[] best = null;
            for (int c = 0; c < coarse; c++) {
                int e = at + 4 + 8 * c, w = i32(b, e), from = w >>> 14, to = c + 1 < coarse ? i32(b, e + 8) >>> 14 : fine; long pts = (w & 0x3FFEL) << 18, spn = i32(b, e + 4) & 0xFFFFFFFFL; if (pts > want && best != null) break;
                for (int k = from; k < to; k++) { int v = i32(b, f + 4 * k); long t = pts + ((v >> 17 & 0x7FFL) << 8); if (t > want) break; best = new long[]{(spn & ~0x1FFFFL) + (v & 0x1FFFF), t}; }
            }
            return best;
        } catch (RuntimeException x) { return null; }
    }
    private static int i32(byte[] b, int o) { return (b[o] & 255) << 24 | (b[o + 1] & 255) << 16 | (b[o + 2] & 255) << 8 | b[o + 3] & 255; }
    static long clipStart(byte[] file) throws IOException { BdFiles f = new BdFiles(file, "HDMV"); f.p = 8; f.p = f.i32() + 6; int at = f.p; f.p = at + 4; int n = f.u8(); f.p++; if (n < 1) return 0; f.p += 6; return f.u32(); }
}
