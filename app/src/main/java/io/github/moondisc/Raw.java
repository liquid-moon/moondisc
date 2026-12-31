// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;

import java.io.IOException;

/** An image of a CD with whole sectors of 2352 bytes (BIN, IMG): shows the 2048 bytes of each that belong to files. Only such images hold a Video CD completely, as its films use more of each sector. */
final class Raw implements Disk {
    static final int SECTOR = 2352, DATA = 2048;
    private final Disk in;
    private Raw(Disk d) { in = d; }

    /** Whether a file may be a disc image, by its name and size (below 0 = not known): BIN and IMG are also names of other things, so those must consist of whole CD sectors. */
    static boolean image(String name, long size) { String n = name.toLowerCase(java.util.Locale.ROOT); return n.endsWith(".iso") || (n.endsWith(".bin") || n.endsWith(".img")) && (size < 0 || size > 1000L * SECTOR && size % SECTOR == 0); }
    /** The disk itself, or this view of it when it is made of whole sectors. */
    static Disk wrap(Disk d) { try { byte[] b = new byte[16], c = new byte[16]; d.read(0, b, 0, 16); if (!sync(b, 0)) return d; d.read(16L * SECTOR, c, 0, 16); return sync(c, 0) ? new Raw(d) : d; } catch (IOException e) { return d; } }
    private static boolean sync(byte[] b, int o) { if (b[o] != 0 || b[o + 11] != 0) return false; for (int i = 1; i < 11; i++) if (b[o + i] != -1) return false; return b[o + 15] == 1 || b[o + 15] == 2; }

    /** Whole sectors as they are. */
    void sectors(int first, byte[] b, int o, int count) throws IOException { if (first < 0) throw new IOException(L.t("e_cut")); in.read(first * (long) SECTOR, b, o, count * SECTOR); }
    /** Where the data of a sector begins: later on discs with a second heading in each sector. */ private static int data(byte[] b, int o) { return o + (b[o + 15] == 2 ? 24 : 16); }

    public void read(long at, byte[] b, int o, int n) throws IOException {
        byte[] s = null;
        while (n > 0) {
            long first = at / DATA; int in = (int) (at % DATA), k = (int) Math.min(64, (in + (long) n + DATA - 1) / DATA);
            if (s == null || s.length < k * SECTOR) s = new byte[k * SECTOR];
            this.in.read(first * SECTOR, s, 0, k * SECTOR);
            for (int i = 0; i < k; i++) { int c = Math.min(n, DATA - in); System.arraycopy(s, data(s, i * SECTOR) + in, b, o, c); at += c; o += c; n -= c; in = 0; }
        }
    }
    public void peek(long at, byte[] b) throws IOException { read(at, b, 0, b.length); }
    public void close() throws IOException { in.close(); }
}
