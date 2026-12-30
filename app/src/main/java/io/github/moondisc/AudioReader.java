// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import java.io.IOException;
/** Reads one audio track straight from the disc clip. Time stamps are 90 kHz. */
final class AudioReader {
    private static final int N = 512; private final Udf fs; private final Udf.Node file; private final int pid, type; private final long packets; private byte[] buf = new byte[192 * N]; private Feed feed; private long first; private long at, have = -1; private int count;
    /** Of a TrueHD track, take the Dolby Digital copy inside it instead. */ boolean copy;
    private byte[] pes = new byte[1 << 16]; private int len; private boolean open; /** The packet just returned by next(). */ byte[] data; int from, size; long pts;
    AudioReader(Udf fs, String path, int pid, int type) throws IOException { this.fs = fs; file = fs.find(path); if (file == null) throw new IOException(path); this.pid = pid; this.type = type; packets = file.size / 192; }
    /** Takes the packets from what the picture's reader collects. first = 90 kHz time stamp of the clip's start. */
    AudioReader(Feed f, int pid, int type, long first) { feed = f; fs = null; file = null; packets = 0; this.pid = pid; this.type = type; this.first = first; }
    /** Offset in buf of a packet, or -1 at the end. */
    private int packet(long i) throws IOException { if (have < 0 || i < have || i >= have + count) { if (feed != null) { Feed.Group g = feed.at(i); if (g == null) return -1; buf = g.b; have = g.no; count = g.count; if (g.no > i) { at = i = g.no; open = false; } return (int) (i - have) * 192 + 4; } if (i >= packets) return -1; int n = fs.read(file, i * 192, buf, 0, buf.length); if (n < 192) return -1; have = i; count = n / 192; } return (int) (i - have) * 192 + 4; }
    private boolean mine(int o) { return ((buf[o + 1] & 31) << 8 | buf[o + 2] & 255) == pid; }
    private static int payload(byte[] b, int o) { int c = b[o + 3] >> 4 & 3; return (c & 1) == 0 ? 188 : c == 3 ? 5 + (b[o + 4] & 255) : 4; }
    private static long stamp(byte[] b, int o) { return (b[o + 7] & 0x80) == 0 ? -1 : (b[o + 9] >> 1 & 7L) << 30 | (b[o + 10] & 255L) << 22 | (b[o + 11] >> 1 & 127L) << 15 | (b[o + 12] & 255L) << 7 | b[o + 13] >> 1 & 127L; }
    /** First time stamp at or after a packet; -1 when there is none nearby. */
    private long stampFrom(long i) throws IOException { for (long e = Math.min(packets, i + 60000); i < e; i++) { int o = packet(i); if (o < 0) return -1; if (!mine(o) || (buf[o + 1] & 0x40) == 0) continue; int q = payload(buf, o); if (q > 174) continue; long p = stamp(buf, o + q); if (p >= 0) return p; } return -1; }
    /** The clip's own index, if known: far fewer places to look at, which matters on a network drive. */ byte[] index;
    /** Goes to the last point before a time. */
    void seek(long want) throws IOException { if (feed != null) { at = feed.before((want - first) * 100 / 9 - 300000); have = -1; open = false; len = 0; return; } long lo = 0, hi = packets; if (index != null) { long[] a = BdFiles.entry(index, want / 2 - 90000), b = BdFiles.entry(index, want / 2 + 135000), z = BdFiles.entry(index, Long.MAX_VALUE); if (a != null && a[0] < packets) lo = a[0]; if (b != null && z != null && b[0] < z[0] && b[0] > lo) hi = b[0]; } while (hi - lo > 1024) { long m = (lo + hi) / 2, p = stampFrom(m); if (p < 0 || p > want) hi = m; else lo = m; } at = lo; open = false; len = 0; }
    /** Reads the next audio packet into data/from/size/pts; false at the end of the clip. */
    boolean next() throws IOException {
        while (true) {
            int o = packet(at); if (o < 0) { boolean r = open && finish(); open = false; len = 0; return r; } if (!mine(o)) { at++; continue; } int q = payload(buf, o); boolean start = (buf[o + 1] & 0x40) != 0;
            if (start && open) { open = false; if (finish()) return true; } at++; if (start) { open = true; len = 0; } if (!open || q >= 188) continue; int n = 188 - q; if (len + n > pes.length) { if (len > 1 << 22) { open = false; continue; } pes = java.util.Arrays.copyOf(pes, pes.length * 2); } System.arraycopy(buf, o + q, pes, len, n); len += n;
            if (len > 6) { int l = (pes[4] & 255) << 8 | pes[5] & 255; if (l > 0 && len >= l + 6) { len = l + 6; open = false; if (finish()) return true; } }
        }
    }
    private boolean finish() {
        if (len < 14 || pes[0] != 0 || pes[1] != 0 || pes[2] != 1) return false; int h = 9 + (pes[8] & 255); if (h + 2 >= len) return false; if (type == 0x83 && (pes[h] == 0x0B && pes[h + 1] == 0x77) != copy) return false;
        pts = stamp(pes, 0); data = pes; from = h; size = len - h; return true;
    }
}
