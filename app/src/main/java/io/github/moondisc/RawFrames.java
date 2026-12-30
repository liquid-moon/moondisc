// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
/** Cuts a coded sound track into the pieces a receiver takes whole. Time stamps are 90 kHz. */
final class RawFrames {
    static final int AC3 = 1, EAC3 = 2, DTS = 3, DTSHD = 4, TRUEHD = 5;
    /** What a track can be sent as, best first. The later ones are the simpler copy that the format carries along. */
    static int[] kinds(int type) { switch (type) { case 0x81: return new int[]{AC3}; case 0x84: case 0xA1: return new int[]{EAC3}; case 0x82: return new int[]{DTS}; case 0x85: case 0x86: return new int[]{DTSHD, DTS}; case 0x83: return new int[]{TRUEHD, AC3}; default: return new int[0]; } }
    static String name(int k) { return k == AC3 ? "Dolby Digital" : k == EAC3 ? "Dolby Digital Plus" : k == DTS ? "DTS" : k == DTSHD ? "DTS-HD" : "TrueHD"; }
    private static final int[] AC3_RATE = {32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 384, 448, 512, 576, 640}, DTS_RATE = {0, 8000, 16000, 32000, 0, 0, 11025, 22050, 44100, 0, 0, 12000, 24000, 48000, 96000, 192000}, BLOCKS = {1, 2, 3, 6};
    private static final int GROUP = 16;
    private final int kind; private int n, o; /** Time stamps not used yet: place in data, time. A frame can wait for the packet after it, so there may be several. */ private final java.util.ArrayDeque<long[]> marks = new java.util.ArrayDeque<long[]>(); private double time = -1; private boolean synced;
    /** The frame found by next(): where it is in data, how many samples it stands for, and when it belongs. */ byte[] data = new byte[1 << 16]; int from, len, samples, rate; long pts;
    /** What piece() learnt about the bytes at a place. */ private int size, count, hz; private boolean more;
    RawFrames(int kind) { this.kind = kind; }
    void reset() { n = o = 0; marks.clear(); time = -1; synced = false; }
    /** Packet from the disc; pts belongs to the first frame that starts in it, -1 = not known. */
    void add(byte[] b, int at, int size, long pts) {
        if (o > 0) { System.arraycopy(data, o, data, 0, n - o); n -= o; for (long[] m : marks) m[0] -= o; o = 0; }
        if (n + size > data.length) data = java.util.Arrays.copyOf(data, (n + size) * 2); if (pts >= 0) marks.add(new long[]{n, pts}); System.arraycopy(b, at, data, n, size); n += size;
    }
    private int u(int i) { return data[i] & 255; }
    /** 1 = a piece begins here, 0 = not enough bytes to tell, -1 = no. more = it belongs to the piece before. */
    private int piece(int i) {
        more = false; if (n - i < 12) return 0;
        if (kind == AC3 || kind == EAC3) {
            if (u(i) != 0x0B || u(i + 1) != 0x77) return -1; int id = u(i + 5) >> 3;
            if (id <= 10) { int f = u(i + 4) >> 6, c = u(i + 4) & 63; if (f == 3 || c >= 38) return -1; int k = AC3_RATE[c / 2]; size = f == 0 ? k * 4 : f == 2 ? k * 6 : (k * 320 / 147 + (c & 1)) * 2; count = 1536; hz = f == 0 ? 48000 : f == 1 ? 44100 : 32000; return 1; }
            if (id > 16 || kind == AC3) return -1; size = (((u(i + 2) & 7) << 8 | u(i + 3)) + 1) * 2; int f = u(i + 4) >> 6; if (f == 3) return -1; hz = f == 0 ? 48000 : f == 1 ? 44100 : 32000; count = 256 * BLOCKS[u(i + 4) >> 4 & 3]; more = u(i + 2) >> 6 == 1 || (u(i + 2) >> 3 & 7) != 0; return 1;
        }
        if (kind == DTS || kind == DTSHD) {
            if (u(i) == 0x7F && u(i + 1) == 0xFE && u(i + 2) == 0x80 && u(i + 3) == 1) { size = ((u(i + 5) & 3) << 12 | u(i + 6) << 4 | u(i + 7) >> 4) + 1; count = (((u(i + 4) & 1) << 6 | u(i + 5) >> 2) + 1) * 32; hz = DTS_RATE[u(i + 8) >> 2 & 15]; return size < 96 || hz == 0 ? -1 : 1; }
            if (u(i) == 0x64 && u(i + 1) == 0x58 && u(i + 2) == 0x20 && u(i + 3) == 0x25) { boolean big = (u(i + 5) & 0x20) != 0; size = big ? ((u(i + 6) & 1) << 19 | u(i + 7) << 11 | u(i + 8) << 3 | u(i + 9) >> 5) + 1 : ((u(i + 6) & 31) << 11 | u(i + 7) << 3 | u(i + 8) >> 5) + 1; more = true; return size < 12 ? -1 : 1; }
            return -1;
        }
        boolean major = u(i + 4) == 0xF8 && u(i + 5) == 0x72 && u(i + 6) == 0x6F && u(i + 7) == 0xBA; if (!major && !synced) return -1; size = ((u(i) & 15) << 8 | u(i + 1)) * 2; if (size < 4) return -1;
        if (major) { int r = u(i + 8) >> 4; if ((r & 7) > 2) return -1; hz = ((r & 8) == 0 ? 48000 : 44100) << (r & 7); count = 40 << (r & 7); } return 1;
    }
    /** Looks for the next whole frame; false = more packets are needed. */
    boolean next() {
        while (true) {
            int k = piece(o); if (k == 0) return false; if (k < 0 || more) { synced = false; o++; if (k > 0) o += size - 1; if (o > n) o = n; continue; }
            int end = o + size, all = count, r = hz, pieces = 1; if (end > n) return false;
            if (kind == TRUEHD) { synced = true; while (pieces < GROUP) { int s = piece(end); if (s == 0 || s > 0 && end + size > n) return false; if (s < 0) break; end += size; all += count; pieces++; } if (pieces < GROUP) { synced = false; o = end; continue; } }
            else if (kind != AC3) while (true) { int s = piece(end); if (s == 0) return false; if (s < 0 || !more) break; if (end + size > n) return false; if (kind == DTS) { skip = size; break; } end += size; }
            while (!marks.isEmpty() && marks.peek()[0] <= o) time = marks.poll()[1]; if (time < 0) { o = end + skip; skip = 0; continue; }
            from = o; len = end - o; samples = all; rate = r; pts = Math.round(time); time += all * 90000.0 / r; o = Math.min(n, end + skip); skip = 0; return true;
        }
    }
    /** Bytes to leave out after the frame: what a plain DTS receiver does not know. */ private int skip;
}
