// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import java.io.IOException; import java.util.Arrays;
/** Turns both eyes of a 3D Blu-ray (H.264 MVC) into one ordinary H.264 stream at twice the rate, first eye, second eye, first, second: any decoder of a device takes that. Only the few bits in front of each picture change, the pictures themselves stay as they are.
 *  A picture n of the first eye becomes number 2n, of the second 2n + 1, and every list of earlier pictures is written out in full. What does not fit into this is refused, and edge264 does it instead. */
final class Merge {
    /** Pictures the decoder must keep: four of 1920×1080 are what level 4.2 allows. */ private static final int KEEP = 4;
    private static final class Sps { int id, numBits, pocBits, refs, crop, after; byte[] d; } private static final class Pps { int sps, r0; boolean bottom, weights, filter; }
    private final Sps[] sps = new Sps[2]; private final Pps[][] pps = new Pps[2][256]; private final int[] have = {99, 99};
    /** The result: the first eye's picture up to cut, the second eye's up to end. */ byte[] out = new byte[1 << 18]; int cut, end; /** For setting up a decoder. */ byte[] sets, names = new byte[0];
    /** After a jump nothing is known about earlier pictures. */ void reset() { have[0] = have[1] = 99; }

    // ---- bits
    private byte[] r = new byte[1024]; private int at, size; private final byte[] w = new byte[1200]; private int wn;
    private int u(int n) throws IOException { int v = 0; while (n-- > 0) { if (at >= size * 8) throw new IOException("header too long"); v = v << 1 | r[at >> 3] >> 7 - (at & 7) & 1; at++; } return v; }
    private int ue() throws IOException { int z = 0; while (u(1) == 0) if (++z > 31) throw new IOException("damaged header"); return (1 << z) - 1 + u(z); }
    private void put(int v, int n) { while (n-- > 0) { if ((wn & 7) == 0) w[wn >> 3] = 0; w[wn >> 3] |= (v >> n & 1) << 7 - (wn & 7); wn++; } }
    private void pue(int v) { v++; int n = 32 - Integer.numberOfLeadingZeros(v); put(0, n - 1); put(v, n); }
    private void copy(int to) throws IOException { while (at < to) put(u(1), 1); }
    private int cue() throws IOException { int v = ue(); pue(v); return v; }
    private int cu(int n) throws IOException { int v = u(n); put(v, n); return v; }
    private void end() { put(1, 1); while ((wn & 7) != 0) put(0, 1); }
    /** Takes the escape bytes out of the first part of a unit. Gives the place behind it in d. */
    private int from; private void load(byte[] d, int a, int e, int most) { size = 0; at = 0; int z = 0; while (a < e && size < most) { int c = d[a++]; if (z >= 2 && c == 3) { z = 0; continue; } r[size++] = (byte) c; z = c == 0 ? z + 1 : 0; } from = a; }
    private int zeros; private void room(int n) { if (end + n > out.length) out = Arrays.copyOf(out, (end + n) * 3 / 2); }
    private void start(int head) { room(8); out[end++] = 0; out[end++] = 0; out[end++] = 0; out[end++] = 1; out[end++] = (byte) head; zeros = 0; }
    private void add(int c) { room(2); if (zeros >= 2 && (c & 0xFC) == 0) { out[end++] = 3; zeros = 0; } out[end++] = (byte) c; zeros = c == 0 ? zeros + 1 : 0; }
    private void written() { for (int i = 0; i < wn >> 3; i++) add(w[i]); }

    // ---- units
    /** d holds the units of the first eye's picture, then those of the second's. */
    void pair(byte[] d, int n) throws IOException {
        end = cut = 0; boolean right = false, any = false, seen = false, sync = false; int i = next(d, 0, n);
        while (i < n) {
            int a = i + 3, b = next(d, a, n), e = b; while (e > a && d[e - 1] == 0) e--; i = b; if (e <= a) continue; int t = d[a] & 31; if (!right && (t == 15 || t == 20)) { if (!seen) throw new IOException("no picture for the first eye"); right = true; cut = end; }
            if (t == 7) set(d, a, e, 0); else if (t == 15) set(d, a, e, 1); else if (t == 8) name(d, a, e, right ? 1 : 0); else if (t == 1 || t == 5) { if (right) throw new IOException("units out of order"); boolean k = slice(d, a, e, 0, t == 5); if (!seen) sync = k; seen = true; } else if (t == 20) { boolean k = (d[a + 1] & 0x40) == 0; if ((d[a + 1] & 0x80) != 0) throw new IOException("not MVC"); if (k != sync) throw new IOException("only one eye starts anew"); slice(d, a, e, 1, k); any = true; }
        }
        if (!any) throw new IOException("no picture for the second eye"); for (int v = 0; v < 2; v++) have[v] = Math.min(99, sync ? 1 : have[v] + 1);
    }
    /** Where the next 00 00 01 begins. */
    private static int next(byte[] d, int i, int n) { i += 2; while (i < n) { int c = d[i]; if (c > 1 || c < 0) i += 3; else if (c == 0) i++; else { if (d[i - 1] == 0 && d[i - 2] == 0) return i - 2; i += 3; } } return n; }
    private void set(byte[] d, int a, int e, int v) throws IOException {
        Sps s = sps[v]; if (s != null && s.d.length == e - a && same(s.d, d, a)) { if (v == 0 && sets != null) raw(sets); return; } s = new Sps(); s.d = Arrays.copyOfRange(d, a, e); load(d, a + 1, e, 1024); int profile = u(8); u(8); u(8); s.id = ue(); if (profile != 100 && profile != 118 && profile != 128) throw new IOException("profile " + profile);
        if (ue() != 1 || ue() != 0 || ue() != 0 || u(1) != 0) throw new IOException("not 8 bit 4:2:0"); if (u(1) != 0) throw new IOException("scaling lists"); s.numBits = ue() + 4; if (ue() != 0) throw new IOException("order of pictures"); s.pocBits = ue() + 4; s.refs = ue(); if (u(1) != 0) throw new IOException("gaps"); int wide = ue(), high = ue(); if (u(1) == 0) throw new IOException("interlaced"); int direct = u(1); int[] c = new int[4]; boolean crop = u(1) != 0; if (crop) for (int k = 0; k < 4; k++) c[k] = ue();
        Sps o = sps[0]; if (v == 1 && (o == null || o.numBits != s.numBits || o.pocBits != s.pocBits)) throw new IOException("the eyes count differently"); sps[v] = s; if (v == 1) return;
        wn = 0; put(100, 8); put(0, 8); put(42, 8); pue(0); pue(1); pue(0); pue(0); put(0, 1); put(0, 1); pue(s.numBits - 4); pue(0); pue(s.pocBits - 4); pue(KEEP); put(0, 1); pue(wide); pue(high); put(1, 1); put(direct, 1); put(crop ? 1 : 0, 1); if (crop) for (int k = 0; k < 4; k++) pue(c[k]);
        // no picture waits for a later one, and the colours are those of HD
        put(1, 1); put(1, 1); put(1, 8); put(0, 1); put(1, 1); put(5, 3); put(0, 1); put(1, 1); for (int k = 0; k < 3; k++) put(1, 8); put(0, 1); put(0, 1); put(0, 1); put(0, 1); put(0, 1); put(1, 1); put(1, 1); pue(0); pue(0); pue(16); pue(16); pue(0); pue(KEEP); end();
        int k = end; start(0x67); written(); sets = Arrays.copyOfRange(out, k, end);
    }
    private static boolean same(byte[] s, byte[] d, int a) { for (int i = 0; i < s.length; i++) if (s[i] != d[a + i]) return false; return true; } private void raw(byte[] b) { room(b.length); System.arraycopy(b, 0, out, end, b.length); end += b.length; }
    private void name(byte[] d, int a, int e, int v) throws IOException {
        load(d, a + 1, e, 1024); int bits = size * 8; while (bits > 0 && (r[bits - 1 >> 3] >> 7 - (bits - 1 & 7) & 1) == 0) bits--; bits--; int id = ue(); if (id > 127) throw new IOException("PPS " + id); boolean fresh = pps[v][id] == null; Pps p = new Pps(); p.sps = ue(); wn = 0; pue(id * 2 + v); pue(0); if (cu(1) == 0) throw new IOException("CAVLC"); p.bottom = cu(1) != 0; if (cue() != 0) throw new IOException("slice groups"); p.r0 = cue() + 1; cue(); p.weights = cu(1) != 0; cu(2); cue(); cue(); cue(); p.filter = cu(1) != 0; cu(1); if (cu(1) != 0) throw new IOException("redundant pictures"); copy(bits); end();
        int k = end; start(0x68); written(); pps[v][id] = p; byte[] one = Arrays.copyOfRange(out, k, end); if (fresh) { names = Arrays.copyOf(names, names.length + one.length); System.arraycopy(one, 0, names, names.length - one.length, one.length); }
    }
    private final int[] list = new int[40]; private static final int OTHER = Integer.MIN_VALUE;
    private boolean slice(byte[] d, int a, int e, int v, boolean idr) throws IOException {
        int ref = d[a] >> 5 & 3; load(d, a + (v == 0 ? 1 : 4), e, 700); wn = 0; Sps s = sps[v]; cue(); int type = cue() % 5, id = ue(); if (type != 0 && type != 2) throw new IOException(type == 1 ? "B pictures" : "slice type " + type); Pps p = id > 255 ? null : pps[v][id]; if (s == null || p == null) throw new IOException("no parameters yet"); if (ref == 0) throw new IOException("pictures no other uses"); pue(id * 2 + v);
        int num = u(s.numBits), mask = (1 << s.numBits) - 1; boolean key = v == 0 && idr; put(2 * num + v & mask, s.numBits); int idrId = idr ? ue() : 0; if (key) pue(idrId); put(2 * u(s.pocBits) + v & (1 << s.pocBits) - 1, s.pocBits); if (p.bottom) { ue(); pue(0); }
        if (type == 0) {
            int n = p.r0, m = 0; if (cu(1) != 0) n = cue() + 1; if (n > 32) throw new IOException("damaged header"); if (!idr) for (int k = 1; k <= Math.min(s.refs, have[v]) && m < n; k++) list[m++] = num - k; if (v == 1 && m < n) list[m++] = OTHER; // the order without any changes
            if (u(1) != 0) for (int k = 0, last = num; ; k++) { int c = ue(); if (c == 3) break; int x = ue(); if (k >= n) throw new IOException("damaged header"); if (c == 0) x = last -= x + 1; else if (c == 1) x = last += x + 1; else if (c == 2 || v == 0) throw new IOException("long-term pictures"); else x = OTHER; int f = k; while (f < m && list[f] != x) f++; if (f >= m) { f = Math.min(m, n - 1); if (m < n) m++; } for (; f > k; f--) list[f] = list[f - 1]; list[k] = x; }
            put(1, 1); int last = 2 * num + v; for (int k = 0; k < m; k++) { int x = list[k]; if (x != OTHER && (num - x & mask) * 2 > KEEP) throw new IOException("looks back " + (num - x & mask) + " pictures"); int y = x == OTHER ? 2 * num : 2 * x + v, off = last - y; if (off > 0) { pue(0); pue(off - 1); } else if (off < 0) { pue(1); pue(-off - 1); } else { pue(0); pue(mask); } last = y; } pue(3);
            if (p.weights) { cue(); cue(); for (int k = 0; k < n; k++) { if (cu(1) != 0) { cue(); cue(); } if (cu(1) != 0) for (int c = 0; c < 4; c++) cue(); } }
        }
        if (idr) { int k = u(1); if (u(1) != 0) throw new IOException("long-term pictures"); put(key ? k : 0, 1); if (key) put(0, 1); } else { if (u(1) != 0) throw new IOException("marked pictures"); put(0, 1); }
        if (type == 0) cue(); cue(); if (p.filter) if (cue() != 1) { cue(); cue(); } while ((at & 7) != 0) u(1); while ((wn & 7) != 0) put(1, 1);
        start(ref << 5 | (key ? 5 : 1)); written(); int k = at >> 3; if (from < e) { // the rest is as it was, from the first byte on that is not 0
            load(d, a + (v == 0 ? 1 : 4), e, k); while (from < e) { int c = d[from++]; if (c == 3 && from >= 3 && d[from - 2] == 0 && d[from - 3] == 0) continue; add(c); if (c != 0) break; } room(e - from); System.arraycopy(d, from, out, end, e - from); end += e - from; } else while (k < size) add(r[k++]);
        return idr;
    }
}
