// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import bdjrt.awt.Image; import java.util.*;
/** Blu-ray subtitles (PGS): collects them while the player reads the clip, and draws the ones due now. */
final class Subs {
    /** One picture on the 1920x1080 subtitle plane. */
    static final class Pic { final Image image; final int x, y, w, h; Pic(Image i, int x, int y) { this(i, x, y, i.w, i.h); } /** Drawn in another size. */ Pic(Image i, int x, int y, int w, int h) { image = i; this.x = x; this.y = y; this.w = w; this.h = h; } }
    interface Listener { void changed(List<Pic> pics, boolean hdr); }
    private static final class Set { long pts; int state; final List<byte[]> parts = new ArrayList<byte[]>(); int bytes; }
    private static final class Track { final TreeMap<Long, Set> sets = new TreeMap<Long, Set>(); Set open; byte[] pes; int have; long last = -1; }
    private final Listener out; private String stream; private final Map<Integer, Track> tracks = new HashMap<Integer, Track>(); private int pid; private boolean on, hdr; private long first; private Set shown; private boolean blank = true; private final Map<Integer, int[]> palettes = new HashMap<Integer, int[]>(); private final Map<Integer, byte[]> objects = new HashMap<Integer, byte[]>(); private long bytes;
    Subs(Listener l) { out = l; }
    synchronized void clip(String s) { if (!s.equals(stream)) { stream = s; tracks.clear(); bytes = 0; shown = null; hide(); } for (Track t : tracks.values()) { t.pes = null; t.open = null; t.last = -1; } }
    /** on = false still shows subtitles marked as forced. start = time stamp of the clip's first picture, 45 kHz. */
    synchronized void select(int pid, boolean on, boolean hdr, long start) { if (pid == this.pid && on == this.on && hdr == this.hdr && start == first) return; this.pid = pid; this.on = on; this.hdr = hdr; first = start; shown = null; hide(); }
    private void hide() { if (!blank) { blank = true; out.changed(new ArrayList<Pic>(), hdr); } }
    /** One transport packet of a subtitle track. index = its place in the file; q = where its payload starts. */
    synchronized void packet(int id, long index, byte[] b, int o, int q) {
        Track t = tracks.get(id); if (t == null) tracks.put(id, t = new Track()); if (index <= t.last && index > t.last - 512) return; if (index < t.last || t.last >= 0 && index > t.last + 200000) { t.pes = null; t.open = null; } t.last = index; if (q >= 188) return;
        if ((b[o + 1] & 0x40) != 0) { t.pes = null; if (q > 174 || b[o + q] != 0 || b[o + q + 1] != 0 || b[o + q + 2] != 1) return; int len = (b[o + q + 4] & 255) << 8 | b[o + q + 5] & 255; if (len == 0) return; t.pes = new byte[len + 6]; t.have = 0; } if (t.pes == null) return;
        int n = Math.min(188 - q, t.pes.length - t.have); System.arraycopy(b, o + q, t.pes, t.have, n); t.have += n; if (t.have == t.pes.length) { byte[] p = t.pes; t.pes = null; try { segment(t, p); } catch (RuntimeException e) { t.open = null; } }
    }
    private static int u16(byte[] b, int o) { return (b[o] & 255) << 8 | b[o + 1] & 255; }
    private void segment(Track t, byte[] p) {
        int o = 9 + (p[8] & 255); long pts = (p[7] & 0x80) == 0 ? -1 : ((p[9] >> 1 & 7L) << 30 | (p[10] & 255L) << 22 | (p[11] >> 1 & 127L) << 15 | (p[12] & 255L) << 7 | p[13] >> 1 & 127L) >> 1;
        while (o + 3 <= p.length) { int type = p[o] & 255, n = u16(p, o + 1); if (o + 3 + n > p.length) return; byte[] s = Arrays.copyOfRange(p, o, o + 3 + n); o += 3 + n;
            if (type == 0x16) { t.open = new Set(); t.open.pts = pts; t.open.state = s[10] >> 6 & 3; } Set d = t.open; if (d == null) continue; if (type != 0x80) { d.parts.add(s); d.bytes += s.length; continue; }
            Set old = t.sets.put(d.pts, d); bytes += d.bytes - (old == null ? 0 : old.bytes); if (old != null && old == shown) shown = d; t.open = null; }
    }
    /** ms = position in the clip. */
    synchronized void time(long ms) {
        long now = first + ms * 45; if (bytes > 40000000) for (Track t : tracks.values()) while (!t.sets.isEmpty() && t.sets.firstKey() < now - 90 * 45000) bytes -= t.sets.pollFirstEntry().getValue().bytes;
        Track t = tracks.get(pid); Map.Entry<Long, Set> e = t == null ? null : t.sets.floorEntry(now); if (e == null || now - e.getKey() > 60 * 45000) { shown = null; hide(); return; } Set s = e.getValue(); if (s == shown) return;
        LinkedList<Set> run = new LinkedList<Set>(); for (Map.Entry<Long, Set> k = e; k != null; k = t.sets.lowerEntry(k.getKey())) { if (k.getValue() == shown) break; run.addFirst(k.getValue()); if (k.getValue().state != 0) { palettes.clear(); objects.clear(); break; } }
        for (Set k : run) load(k); shown = s; List<Pic> pics; try { pics = compose(s); } catch (RuntimeException x) { pics = new ArrayList<Pic>(); } if (pics.isEmpty()) hide(); else { blank = false; out.changed(pics, hdr); }
    }
    private void load(Set s) {
        for (byte[] b : s.parts) if (b[0] == 0x14) palette(palettes, b, hdr); else if (b[0] == 0x15) object(objects, b);
    }
    static void palette(Map<Integer, int[]> to, byte[] b, boolean hdr) { if (b.length < 5) return; int k = b[3] & 255; int[] old = to.get(k), c = old == null ? new int[256] : old.clone(); for (int i = 5; i + 5 <= b.length; i += 5) c[b[i] & 255] = color(b[i + 1] & 255, b[i + 2] & 255, b[i + 3] & 255, b[i + 4] & 255, hdr); to.put(k, c); }
    static void object(Map<Integer, byte[]> to, byte[] b) { if (b.length < 7 || (b[6] & 0x80) != 0 && b.length < 14) return; /* too short to say its size */ int k = u16(b, 3); if ((b[6] & 0x80) != 0) to.put(k, Arrays.copyOfRange(b, 10, b.length)); else { byte[] a = to.get(k); if (a != null && a.length < CodecPlayer.MOST) { byte[] j = Arrays.copyOf(a, a.length + b.length - 7); System.arraycopy(b, 7, j, a.length, b.length - 7); to.put(k, j); } } }
    /** Run-length data to straight ARGB. */
    static int[] unpack(byte[] d, int[] pal) { int w = u16(d, 0), h = u16(d, 2), q = 4, px = 0, py = 0; int[] p = new int[w * h]; while (q < d.length && py < h) { int c = d[q++] & 255, n = 1; if (c == 0) { if (q >= d.length) break; int k = d[q++] & 255; if (k == 0) { px = 0; py++; continue; } n = k & 63; if ((k & 64) != 0 && q < d.length) n = n << 8 | d[q++] & 255; if ((k & 128) != 0 && q < d.length) c = d[q++] & 255; } n = Math.min(n, w - px); if (n > 0) { Arrays.fill(p, py * w + px, py * w + px + n, pal[c]); px += n; } } return p; }
    private static int color(int y, int cr, int cb, int a, boolean hdr) { double l = 1.1644 * (y - 16), r = cr - 128, b = cb - 128; return a << 24 | (hdr ? clip(l + 1.6787 * r) << 16 | clip(l - .1873 * b - .6504 * r) << 8 | clip(l + 2.1418 * b) : clip(l + 1.7927 * r) << 16 | clip(l - .2132 * b - .5329 * r) << 8 | clip(l + 2.1124 * b)); }
    private static int clip(double v) { return v < 0 ? 0 : v > 255 ? 255 : (int) (v + .5); }
    private List<Pic> compose(Set s) {
        byte[] b = s.parts.get(0); int[] pal = palettes.get(b[12] & 255); List<Pic> l = new ArrayList<Pic>(); if (pal == null) return l; long area = 0; /* two pictures of a full screen are what the format allows */
        for (int i = 0, o = 14; i < (b[13] & 255); i++) {
            byte[] d = objects.get(u16(b, o)); int f = b[o + 3], x = u16(b, o + 4), y = u16(b, o + 6), cx = 0, cy = 0, cw = -1, ch = 0; o += 8; if ((f & 0x80) != 0) { cx = u16(b, o); cy = u16(b, o + 2); cw = u16(b, o + 4); ch = u16(b, o + 6); o += 8; } if (d == null || !on && (f & 0x40) == 0) continue;
            int w = u16(d, 0), h = u16(d, 2); if (w == 0 || h == 0 || w > 4096 || h > 4096) continue; if ((area += w * (long) h) > 1 << 23) break; int[] p = unpack(d, pal);
            if (cw > 0 && ch > 0) { cw = Math.min(cw, w - cx); ch = Math.min(ch, h - cy); if (cw <= 0 || ch <= 0) continue; int[] c = new int[cw * ch]; for (int j = 0; j < ch; j++) System.arraycopy(p, (cy + j) * w + cx, c, j * cw, cw); p = c; w = cw; h = ch; }
            l.add(new Pic(new Image(w, h, p), x, y));
        } return l;
    }
}
