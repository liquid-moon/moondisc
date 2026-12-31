// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;

import java.io.*;
import java.util.*;

/** Disc images and discs with the older ISO 9660 file system only, as some burnt DVDs have. */
final class Iso9660 extends Udf {
    private static final int S = 2048;
    private static final class File9 extends Node {
        /** Where the parts lie and where in the file they begin: files over 4 GB have several. */ private long[] at = {}, from = {};
        File9(String n, boolean d, long at, long size) { super(n, d); add(at, size); }
        void add(long where, long size) { int k = at.length; at = Arrays.copyOf(at, k + 1); from = Arrays.copyOf(from, k + 1); at[k] = where; from[k] = this.size; this.size += size; }
        int part(long p) { int k = at.length - 1; while (k > 0 && p < from[k]) k--; return k; }
        long end(int k) { return k + 1 < at.length ? from[k + 1] : size; }
    }
    /** Whole sectors, when this is an image of a CD that has them. */ Raw raw() { return disk instanceof Raw ? (Raw) disk : null; } /** First sector of a file. */ static int place(Node f) { return (int) (((File9) f).at[0] / S); }
    private final Disk disk; private final File9 top; private final Map<Node, Map<String, Node>> known = new IdentityHashMap<Node, Map<String, Node>>();

    /** Names as they were, in 16 bits, instead of capitals only. */ private final boolean joliet;

    private Iso9660(Disk d, byte[] v, boolean j) {
        super(new String(v, 40, 32, java.nio.charset.Charset.forName(j ? "UTF-16BE" : "US-ASCII")).trim());
        disk = d; joliet = j;
        top = new File9("", true, le(v, 156 + 2) * S, le(v, 156 + 10));
    }
    /** The file system on a disk, whichever of the two it has. */
    static Udf open(Disk d) throws IOException {
        IOException no; d = Raw.wrap(d);
        try { return new Udf(d); } catch (IOException e) { no = e; }
        byte[] v = new byte[S];
        try { d.read(16L * S, v, 0, S); } catch (IOException e) { throw no; }
        if (v[0] != 1 || v[1] != 'C' || v[2] != 'D' || v[3] != '0' || v[4] != '0' || v[5] != '1') throw no;
        byte[] w = new byte[S];
        for (int i = 17; i < 32; i++) { // the descriptor with the real names, if there is one
            try { d.read((long) i * S, w, 0, S); } catch (IOException e) { break; }
            if (w[1] != 'C' || w[2] != 'D' || w[3] != '0' || (w[0] & 255) == 255) break;
            if (w[0] == 2 && w[88] == '%' && w[89] == '/' && (w[90] == '@' || w[90] == 'C' || w[90] == 'E')) return new Iso9660(d, w, true);
        }
        return new Iso9660(d, v, false);
    }
    private static long le(byte[] b, int o) { return b[o] & 255L | (b[o + 1] & 255L) << 8 | (b[o + 2] & 255L) << 16 | (b[o + 3] & 255L) << 24; }

    @Override Node top() { return top; }
    @Override synchronized Map<String, Node> list(Node d) throws IOException {
        Map<String, Node> m = known.get(d);
        if (m != null) return m;
        m = new TreeMap<String, Node>();
        if (d.size > 16 << 20) throw new IOException(L.t("e_udf", d.name));
        byte[] b = new byte[(int) d.size];
        read(d, 0, b, 0, b.length);
        File9 more = null;
        for (int o = 0; o + 34 <= b.length; ) {
            int n = b[o] & 255;
            if (n == 0) { o = (o / S + 1) * S; continue; }
            int k = b[o + 32] & 255;
            if (o + 33 + k > b.length) break;
            if (k > 1 || b[o + 33] > 1) {
                String s = new String(b, o + 33, k, joliet ? "UTF-16BE" : "US-ASCII");
                int i = s.indexOf(';'); if (i >= 0) s = s.substring(0, i);
                if (s.endsWith(".")) s = s.substring(0, s.length() - 1);
                long at = le(b, o + 2) * S, size = le(b, o + 10);
                if (more != null && more.name.equals(s)) more.add(at, size); else m.put(s.toUpperCase(Locale.ROOT), more = new File9(s, (b[o + 25] & 2) != 0, at, size));
                if ((b[o + 25] & 0x80) == 0) more = null;
            }
            o += n;
        }
        known.put(d, m);
        return m;
    }
    @Override protected void ready(Node n) { }
    @Override int read(Node f, long at, byte[] b, int o, int n) throws IOException { if (at >= f.size) return -1; n = (int) Math.min(n, f.size - at); File9 q = (File9) f; for (int done = 0; done < n; ) { int k = q.part(at + done), c = (int) Math.min(n - done, q.end(k) - at - done); if (c <= 0) throw new EOFException(f.name); disk.read(q.at[k] + at + done - q.from[k], b, o + done, c); done += c; } return n; }
    @Override void peek(Node f, long at, byte[] b) throws IOException { File9 q = (File9) f; int k = q.part(at); if (at + b.length <= q.end(k)) disk.peek(q.at[k] + at - q.from[k], b); else read(f, at, b, 0, b.length); }
    @Override public void close() throws IOException { disk.close(); }
}
