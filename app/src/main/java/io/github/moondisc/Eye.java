// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import java.io.IOException; import java.util.*;
/** The second eye's clip, read in step with the first: gives the data that belongs to one picture time. */
final class Eye {
    private static final int PID = 0x1012; private static final class Unit { byte[] d = new byte[1 << 16]; int n; long pts; } private final Udf disc; private final Udf.Node file; private final byte[] b = new byte[192 * 512]; private int have, i; private long at; private Unit cur; private final ArrayDeque<Unit> next = new ArrayDeque<Unit>(), spare = new ArrayDeque<Unit>(); private boolean found, over; int missing;
    /** from: time stamp (90 kHz) of the first picture wanted, or 0 for the start of the clip. */
    Eye(Udf u, String stream, String both, long from) throws IOException {
        disc = u; Udf.Node f = u.find(stream); if (f == null) f = u.find(both); file = f; /* some discs name only the file with both eyes mixed; packet numbers tell them apart */ if (file == null) throw new IOException(L.t("e_missing", stream)); if (from <= 0) return; long lo = 0, hi = file.size / 192; // the clip has no plain list of key pictures, but its time stamps rise
        while (hi - lo > 4096) { long mid = (lo + hi) / 2, t = stamp(mid); if (t >= 0 && t < from - 45000) lo = mid; else hi = mid; } at = lo;
    }
    private long stamp(long p) throws IOException { for (int k = 0; k < 40; k++, p += 512) { int got = disc.read(file, p * 192, b, 0, b.length); if (got < 192) return -1; for (int j = 0; j < got / 192; j++) { int o = j * 192 + 4; if (pid(o) == PID && (b[o + 1] & 0x40) != 0) { int q = load(o); if (q + 14 < o + 188 && (b[q + 7] & 0x80) != 0) return pts(q); } } } return -1; }
    private int pid(int o) { return (b[o + 1] & 31) << 8 | b[o + 2] & 255; } private int load(int o) { int c = b[o + 3] >> 4 & 3; return o + ((c & 1) == 0 ? 188 : c == 3 ? 5 + (b[o + 4] & 255) : 4); }
    private long pts(int q) { return (b[q + 9] >> 1 & 7L) << 30 | (b[q + 10] & 255L) << 22 | (b[q + 11] >> 1 & 127L) << 15 | (b[q + 12] & 255L) << 7 | b[q + 13] >> 1 & 127L; }
    private Unit read() throws IOException {
        while (!over) {
            if (i >= have) { int got = disc.read(file, at * 192, b, 0, b.length); have = got / 192; i = 0; if (got < 192) { over = true; Unit u = cur; cur = null; return u; } at += have; } int o = i++ * 192 + 4; if (pid(o) != PID) continue; int q = load(o), end = o + 188; Unit done = null;
            if ((b[o + 1] & 0x40) != 0) { done = cur; cur = null; if (q > end - 14 || (b[q + 7] & 0x80) == 0) { if (done != null) return done; continue; } cur = spare.poll(); if (cur == null) cur = new Unit(); cur.n = 0; cur.pts = pts(q); q += 9 + (b[q + 8] & 255); }
            if (cur != null && q < end) { int n = end - q; if (cur.n + n > CodecPlayer.MOST) { cur = null; n = 0; } if (cur != null) { if (cur.n + n > cur.d.length) cur.d = Arrays.copyOf(cur.d, cur.d.length * 2); System.arraycopy(b, q, cur.d, cur.n, n); cur.n += n; } } if (done != null) return done;
        } return null;
    }
    /** The length without a closing "end of sequence" or "end of stream": before the second eye's part it would close the picture too early, and an extra one without a second eye followed. */
    static int open(byte[] d, int n) { for (int i = n - 1; i >= 3 && i > n - 16; i--) { int t = d[i] & 31; if (d[i - 1] == 1 && d[i - 2] == 0 && d[i - 3] == 0 && (t == 10 || t == 11)) { n = i - 3; while (n > 0 && d[n - 1] == 0) n--; i = n; } } return n; }
    /** Appends the second eye's part of the picture with this time stamp; false when the clip has none. */
    boolean add(CodecPlayer.Pic p, long pts) throws IOException {
        int far = found ? 24 : 1500; for (int k = 0; k < far; k++) { Unit hit = null; for (Unit u : next) if (u.pts == pts) { hit = u; break; } if (hit != null) { while (next.peek() != hit) spare.add(next.poll()); next.poll(); p.n = open(p.d, p.n); if (p.n + hit.n > p.d.length) p.d = Arrays.copyOf(p.d, (p.n + hit.n) * 3 / 2); System.arraycopy(hit.d, 0, p.d, p.n, hit.n); p.n += hit.n; spare.add(hit); found = true; return true; } if (!found && next.size() > 16) spare.add(next.poll()); Unit u = read(); if (u == null) break; next.add(u); }
        while (found && next.size() > 24) spare.add(next.poll()); missing++; return false;
    }
}
