// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;

import java.io.IOException;
import java.util.*;

/** A part of a Video CD track, or one of its menu pictures, handed to the player in the same way as cells of a DVD. Every sector holds one pack of an MPEG-1 stream. */
final class VcdClip extends DvdClip {
    /** Bytes of a sector that belong to the film, and where they begin. */ private static final int PACK = 2324, HEAD = 24;
    /** Packet ids of the film, and of still pictures in normal and in high resolution. */ static final int FILM = 0xE0, STILL = 0xE1, FINE = 0xE2;

    /** What was found on looking at a range of sectors. */
    static final class Range {
        final Raw disc; final int first; int count; /** Kind of picture, see FILM. */ int picture; /** Time stamps of the first and of the last picture, -1 = none. */ long begin = -1, end = -1; boolean pal, sound, mono; int width, height;
        Range(Raw disc, int first, int count) { this.disc = disc; this.first = first; this.count = count; }
        long ms() { long byTime = begin >= 0 && end > begin ? (end - begin) / 90 + (pal ? 40 : 33) : 0, bySize = count * 1000L / 75; return picture != FILM ? 200 : byTime > 0 && byTime < bySize * 3 / 2 + 5000 && byTime > bySize / 2 ? byTime : bySize; }
    }

    private final Range range;

    VcdClip(Range r, DvdOverlay overlay) { super(r.ms(), false, r.pal, r.sound ? Collections.singletonMap(SOUND + 0xC0, 3) : Collections.<Integer, Integer>emptyMap(), overlay, r.count); range = r; waits = r.picture != FILM; }
    @Override String form() { return "MPEG-1"; }
    @Override String size() { return range.width > 0 ? range.width + "×" + range.height : super.size(); }

    /** Looks at the beginning and the end of a range: which pictures there are, how large, and their time stamps. */
    static Range look(Raw disc, int first, int count) throws IOException {
        Range r = new Range(disc, first, count); byte[] b = new byte[32 * Raw.SECTOR]; Set<Integer> seen = new HashSet<Integer>(); long[] t = new long[1];
        for (int at = 0; at < Math.min(count, 750); at += 32) {
            int n = Math.min(32, count - at); disc.sectors(first + at, b, 0, n);
            for (int i = 0; i < n; i++) for (int q = begin(b, i * Raw.SECTOR + HEAD), end = i * Raw.SECTOR + HEAD + PACK; q >= 0 && q + 6 < end; ) {
                int id = id(b, q, end); if (id < 0) break; int next = next(b, q, end); if (id == 0xC0 && !seen.contains(id)) { int from = payload(b, q, next, t); for (int k = from; k + 3 < next; k++) if (b[k] == -1 && (b[k + 1] & 0xFE) == 0xFC) { r.mono = (b[k + 3] & 0xC0) == 0xC0; break; } } seen.add(id);
                if (id == FILM || id == STILL || id == FINE) { int from = payload(b, q, next, t); if (id == FILM && r.begin < 0) r.begin = t[0]; if (from + 8 < next && (r.width == 0 || id == FINE && r.width < 700)) for (int k = from; k + 8 < next; k++) if (start(b, k, 0xB3)) { r.width = (b[k + 4] & 255) << 4 | (b[k + 5] & 255) >> 4; r.height = (b[k + 5] & 15) << 8 | b[k + 6] & 255; int rate = b[k + 7] & 15; r.pal = r.height % 288 == 0 && r.height > 0 || rate == 3; break; } }
                q = next;
            }
            if (r.begin >= 0 && r.width > 0 && at > 150) break;
        }
        r.picture = seen.contains(FILM) ? FILM : seen.contains(FINE) ? FINE : STILL; r.sound = seen.contains(0xC0) || r.picture == FILM;
        if (r.picture == FILM) for (int at = count; at > 0 && at > count - 1500 && r.end < 0; ) {
            int n = Math.min(32, at); at -= n; disc.sectors(first + at, b, 0, n);
            for (int i = 0; i < n; i++) for (int q = begin(b, i * Raw.SECTOR + HEAD), end = i * Raw.SECTOR + HEAD + PACK; q >= 0 && q + 6 < end; ) { int id = id(b, q, end); if (id < 0) break; int next = next(b, q, end); if (id == FILM) { payload(b, q, next, t); r.end = Math.max(r.end, t[0]); } q = next; }
        }
        return r;
    }

    // ---- one pack
    /** Place of the first packet, or -1 when the sector holds no pack. */
    private static int begin(byte[] b, int o) { return !start(b, o, 0xBA) ? -1 : (b[o + 4] & 0xF0) == 0x20 ? o + 12 : (b[o + 4] & 0xC0) == 0x40 ? o + 14 + (b[o + 13] & 7) : -1; }
    /** Time of a pack, 90 kHz, or -1. */
    private static long clock(byte[] b, int o) { return start(b, o, 0xBA) && (b[o + 4] & 0xF0) == 0x20 ? stamp(b, o + 4) : -1; }
    private static long stamp(byte[] b, int o) { return (b[o] >> 1 & 7L) << 30 | (b[o + 1] & 255L) << 22 | (b[o + 2] >> 1 & 127L) << 15 | (b[o + 3] & 255L) << 7 | b[o + 4] >> 1 & 127L; }
    private static int id(byte[] b, int q, int end) { return q + 6 > end || b[q] != 0 || b[q + 1] != 0 || b[q + 2] != 1 ? -1 : (b[q + 3] & 255) < 0xBB ? -1 : b[q + 3] & 255; }
    private static int next(byte[] b, int q, int end) { return Math.min(end, q + 6 + u16(b, q + 4)); }
    /** Where the contents of a packet begin; its time stamp, or -1, goes to t. */
    private static int payload(byte[] b, int q, int end, long[] t) {
        t[0] = -1; int p = q + 6;
        if (p + 9 < end && (b[p] & 0xC0) == 0x80) { if ((b[p + 1] & 0x80) != 0) t[0] = stamp(b, p + 3); return p + 3 + (b[p + 2] & 255); }
        while (p < end && b[p] == -1) p++;
        if (p + 1 < end && (b[p] & 0xC0) == 0x40) p += 2;
        if (p >= end) return end; int k = b[p] >> 4 & 15;
        if ((k == 2 || k == 3) && p + 5 <= end) { t[0] = stamp(b, p); return p + (k == 2 ? 5 : 10); }
        return p + 1;
    }

    // ---- for the player
    @Override long entry(long ms) throws IOException {
        long want = (range.begin < 0 ? 0 : range.begin) + ms * 90; int lo = 0, hi = sectors; byte[] b = new byte[Raw.SECTOR];
        while (hi - lo > 1) { int m = lo + hi >>> 1; long t = -1; for (int i = m; i < Math.min(hi, m + 40) && t < 0; i++) { range.disc.sectors(range.first + i, b, 0, 1); t = clock(b, HEAD); } if (t >= 0 && t <= want) lo = m; else hi = m; }
        // pictures come after their pack by up to a second, so the search begins late; decoding can only begin where the picture is described again
        byte[] c = new byte[32 * Raw.SECTOR]; long[] t = new long[1]; int near = -1;
        for (int end = Math.min(sectors, lo + 1); end > 0 && end > lo - 900; ) {
            int n = Math.min(32, end), from = end - n; range.disc.sectors(range.first + from, c, 0, n);
            for (int i = n - 1; i >= 0; i--) for (int q = begin(c, i * Raw.SECTOR + HEAD), z = i * Raw.SECTOR + HEAD + PACK; q >= 0 && q + 6 < z; ) {
                int id = id(c, q, z); if (id < 0) break; int next = next(c, q, z);
                if (id == range.picture) for (int k = payload(c, q, next, t); k + 4 < next; k++) if (start(c, k, 0xB3)) { if (t[0] >= 0 && t[0] <= want) return (from + i) * (long) PACKETS; near = from + i; break; }
                q = next;
            }
            end = from;
        }
        return near < 0 ? 0 : near * (long) PACKETS;
    }

    @Override int read(long from, byte[] out, int o, int n) throws IOException {
        long all = sectors * (long) UNIT; if (from >= all) return -1; n = (int) Math.min(n, all - from);
        int s = (int) (from / UNIT), last = (int) ((from + n - 1) / UNIT); byte[] raw = new byte[(last - s + 1) * Raw.SECTOR], unit = new byte[UNIT]; range.disc.sectors(range.first + s, raw, 0, last - s + 1);
        long shift = ZERO - (range.begin < 0 ? 0 : range.begin);
        for (int i = s; i <= last; i++) { convert(raw, (i - s) * Raw.SECTOR + HEAD, shift, unit); long at = i * (long) UNIT; int a = (int) Math.max(0, from - at), b = (int) Math.min(UNIT, from + n - at); System.arraycopy(unit, a, out, o + (int) (at + a - from), b - a); }
        return n;
    }
    private void convert(byte[] b, int o, long shift, byte[] out) {
        Arrays.fill(out, (byte) 0); Writer w = new Writer(out); long[] t = new long[1]; boolean film = range.picture == FILM;
        for (int q = begin(b, o), end = o + PACK; q >= 0 && q + 6 < end; ) {
            int id = id(b, q, end); if (id < 0) break; int next = next(b, q, end);
            if (id == range.picture || id == 0xC0) { int from = payload(b, q, next, t); if (from < next) { long at = t[0] < 0 ? -1 : film ? Math.max(0, t[0] + shift) : ZERO; w.put(id == 0xC0 ? SOUND + 0xC0 : VIDEO, id == 0xC0 || at >= 0 ? head(at) : null, b, from, next - from, id == 0xC0 || at >= 0); } }
            q = next;
        }
        w.fill();
    }
}
