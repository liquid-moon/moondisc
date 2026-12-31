// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import java.io.*; import java.nio.*; import java.nio.channels.FileChannel; import java.util.*;
/** Read-only access to the files of a UDF 2.50 image (what Blu-ray discs use). */
class Udf implements Closeable {
    private static final int S = 2048; /** The largest table read in one go; real ones have a few megabytes at most. */ static final int MOST = 32 << 20;
    static class Node { final String name; final boolean dir; long size; private long[] pos, len; private byte[] inline; private Map<String, Node> kids; private int icbBlock, icbPart; Node(String n, boolean d) { name = n; dir = d; } }
    private final Disk disk; private long partStart; private int metaMap = -1; private Node meta; final Node root; String label = "";
    /** For discs that are not a UDF image. */ protected Udf(String label) { disk = null; root = new Node("", true); this.label = label; }
    /** A made-up clip of a DVD, null for ordinary files. */ DvdClip clip(String path) { return null; }
    Udf(FileChannel c, long offset, Closeable owner) throws IOException { this(new Disk.Local(c, offset, owner)); }
    Udf(Disk d) throws IOException {
        disk = d; try { root = mount(); } catch (RuntimeException e) { throw broken("", e); }
    }
    /** Damaged tables lead anywhere; for whoever opens the disc that is a disc that cannot be read, like any other. */
    private static IOException broken(String what, RuntimeException e) { return new IOException(L.t("e_udf", what.length() == 0 ? String.valueOf(e.getMessage()) : what), e); }
    private Node mount() throws IOException {
        byte[] a = raw(256L * S, S); if (u16(a, 0) != 2) throw new IOException(L.t("e_not_udf"));
        int len = i32(a, 16) / S, at = i32(a, 20); byte[] lvd = null;
        for (int i = 0; i < Math.min(len, 1024); i++) { byte[] b = raw((at + (long) i) * S, S); int t = u16(b, 0); if (t == 5) partStart = i32(b, 188) & 0xFFFFFFFFL; else if (t == 6) lvd = b; else if (t == 8) break; }
        if (lvd == null) throw new IOException(L.t("e_udf", "no volume")); label = dstring(lvd, 84, 128);
        int maps = i32(lvd, 268), p = 440, metaFile = -1;
        for (int i = 0; i < maps && p + 44 <= S && lvd[p + 1] != 0; i++) { if (lvd[p] == 2 && new String(lvd, p + 5, 23, "US-ASCII").startsWith("*UDF Metadata")) { metaMap = i; metaFile = i32(lvd, p + 40); } p += lvd[p + 1] & 255; }
        if (metaFile >= 0) { int m = metaMap; metaMap = -1; meta = new Node("metadata", false); meta.icbBlock = metaFile; load(meta); metaMap = m; }
        byte[] fsd = block(i32(lvd, 252), u16(lvd, 256)); if (u16(fsd, 0) != 256) throw new IOException(L.t("e_udf", "folders"));
        Node root = new Node("", true); root.icbBlock = i32(fsd, 404); root.icbPart = u16(fsd, 408); load(root); return root;
    }
    private static int u16(byte[] b, int o) { return b[o] & 255 | (b[o + 1] & 255) << 8; }
    private static int i32(byte[] b, int o) { return u16(b, o) | u16(b, o + 2) << 16; }
    private static long i64(byte[] b, int o) { return i32(b, o) & 0xFFFFFFFFL | (long) i32(b, o + 4) << 32; }
    private static String text(byte[] b, int o, int n) { StringBuilder s = new StringBuilder(); if (n > 0) if (b[o] == 16) for (int i = 1; i + 1 < n; i += 2) s.append((char) ((b[o + i] & 255) << 8 | b[o + i + 1] & 255)); else for (int i = 1; i < n; i++) s.append((char) (b[o + i] & 255)); return s.toString(); }
    private static String dstring(byte[] b, int o, int field) { return text(b, o, Math.min(field - 1, b[o + field - 1] & 255)); }
    private byte[] raw(long pos, int n) throws IOException { byte[] b = new byte[n]; full(pos, b, 0, n); return b; }
    private void full(long pos, byte[] b, int o, int n) throws IOException { disk.read(pos, b, o, n); }
    private byte[] block(int lb, int part) throws IOException { if (part == metaMap && meta != null) { byte[] b = new byte[S]; if (read(meta, (long) lb * S, b, 0, S) != S) throw new EOFException("UDF metadata"); return b; } return raw((partStart + (lb & 0xFFFFFFFFL)) * S, S); }
    private long where(int lb, int part) throws IOException {
        if (part != metaMap || meta == null) return (partStart + (lb & 0xFFFFFFFFL)) * S;
        long o = (long) lb * S; for (int i = 0; i < meta.pos.length; i++) { if (o < meta.len[i]) return meta.pos[i] + o; o -= meta.len[i]; } throw new IOException(L.t("e_udf", "metadata"));
    }
    private void load(Node n) throws IOException { try { load0(n); } catch (RuntimeException e) { throw broken(n.name, e); } }
    private void load0(Node n) throws IOException {
        byte[] b = block(n.icbBlock, n.icbPart); int tag = u16(b, 0); if (tag != 261 && tag != 266) throw new IOException(L.t("e_udf", n.name));
        n.size = i64(b, 56); int type = u16(b, 34) & 7, head = tag == 261 ? 176 : 216, ea = i32(b, head - 8), ad = i32(b, head - 4), o = head + ea;
        if (type == 3) { if (n.size < 0 || o < 0 || o + n.size > b.length) throw new IOException(L.t("e_udf", n.name)); n.inline = Arrays.copyOfRange(b, o, o + (int) n.size); n.pos = n.len = new long[0]; return; }
        List<long[]> x = new ArrayList<long[]>(); int step = type == 1 ? 16 : 8, end = o + ad, more = 0;
        while (o + step <= end) {
            int l = i32(b, o), kind = l >>> 30; l &= 0x3FFFFFFF; if (l == 0) break; int lb = i32(b, o + 4), part = type == 1 ? u16(b, o + 8) : n.icbPart; o += step;
            if (kind == 3) { if (++more > 10000) throw new IOException(L.t("e_udf", n.name)); b = block(lb, part); o = 24; end = 24 + i32(b, 20); } else x.add(new long[]{kind == 0 ? where(lb, part) : -1, l});
        }
        n.pos = new long[x.size()]; n.len = new long[x.size()]; for (int i = 0; i < x.size(); i++) { n.pos[i] = x.get(i)[0]; n.len[i] = x.get(i)[1]; }
    }
    /** Reads up to n bytes; returns -1 at the end of the file. */
    int read(Node f, long at, byte[] b, int o, int n) throws IOException {
        if (at >= f.size) return -1; n = (int) Math.min(n, f.size - at); if (f.inline != null) { System.arraycopy(f.inline, (int) at, b, o, n); return n; }
        int done = 0; for (int i = 0; i < f.pos.length && done < n; i++) { if (at >= f.len[i]) { at -= f.len[i]; continue; } int c = (int) Math.min(n - done, f.len[i] - at); if (f.pos[i] < 0) Arrays.fill(b, o + done, o + done + c, (byte) 0); else full(f.pos[i] + at, b, o + done, c); done += c; at = 0; }
        return done == 0 ? -1 : done;
    }
    /** A few bytes, without reading ahead of them. */
    void peek(Node f, long at, byte[] b) throws IOException { long p = at; for (int i = 0; i < f.pos.length; i++) { if (p >= f.len[i]) { p -= f.len[i]; continue; } if (f.pos[i] >= 0 && p + b.length <= f.len[i]) { disk.peek(f.pos[i] + p, b); return; } break; } read(f, at, b, 0, b.length); }
    synchronized Map<String, Node> list(Node d) throws IOException {
        if (d.kids != null) return d.kids; if (d.pos == null) load(d); if (d.size < 0 || d.size > 16 << 20) throw new IOException(L.t("e_udf", d.name)); byte[] b = new byte[(int) d.size]; if (read(d, 0, b, 0, b.length) != b.length) throw new EOFException(d.name); Map<String, Node> m = new TreeMap<String, Node>(); try {
        for (int o = 0; o + 38 <= b.length && u16(b, o) == 257; ) { int flags = b[o + 18], nl = b[o + 19] & 255, iu = u16(b, o + 36); if ((flags & 12) == 0) { Node k = new Node(text(b, o + 38 + iu, nl), (flags & 2) != 0); k.icbBlock = i32(b, o + 24); k.icbPart = u16(b, o + 28); m.put(k.name.toUpperCase(Locale.ROOT), k); } o += 38 + iu + nl + 3 & ~3; } } catch (RuntimeException e) { throw broken(d.name, e); }
        return d.kids = m;
    }
    /** The outermost folder. */ Node top() { return root; }
    protected void ready(Node n) throws IOException { if (n.pos == null) load(n); }
    /** Finds a file by its Blu-ray name, also on camera discs (AVCHD), which use short names and may keep everything in a folder of their own. */
    Node find(String path) throws IOException { Node n = look(path); if (n != null || !path.startsWith("BDMV")) return n; String s = brief(path); for (String in : new String[]{"", "AVCHD/", "PRIVATE/AVCHD/"}) { n = look(in + s); if (n == null) n = look(in + path); if (n != null) return n; } return null; }
    private static String brief(String p) { return p.replace("index.bdmv", "INDEX.BDM").replace("MovieObject.bdmv", "MOVIEOBJ.BDM").replace(".m2ts", ".MTS").replace(".mpls", ".MPL").replace(".clpi", ".CPI").replace("sound.bdmv", "SOUND.BDM"); }
    /** The usual name for a short one, or for one in capitals. */
    static String full(String n) { String u = n.toUpperCase(Locale.ROOT); if (u.equals("INDEX.BDM") || u.equals("INDEX.BDMV")) return "index.bdmv"; if (u.equals("MOVIEOBJ.BDM") || u.equals("MOVIEOBJECT.BDMV")) return "MovieObject.bdmv"; if (u.equals("SOUND.BDM") || u.equals("SOUND.BDMV")) return "sound.bdmv"; if (u.equals("DVB.FONTINDEX")) return "dvb.fontindex"; if (u.matches("[0-9]{5}[.](MPLS|CLPI|BDJO|JAR|OTF)")) return u.toLowerCase(Locale.ROOT); if (u.endsWith(".MPL")) return n.substring(0, n.length() - 4) + ".mpls"; if (u.endsWith(".CPI")) return n.substring(0, n.length() - 4) + ".clpi"; return n; }
    private synchronized Node look(String path) throws IOException { Node n = top(); for (String s : path.split("/")) if (s.length() > 0) { if (!n.dir) return null; n = list(n).get(s.toUpperCase(Locale.ROOT)); if (n == null) return null; } ready(n); return n; }
    byte[] bytes(String path) throws IOException { Node n = find(path); if (n == null) throw new FileNotFoundException(L.t("e_missing", path)); if (n.size < 0 || n.size > MOST) throw new IOException(L.t("e_udf", path)); byte[] b = new byte[(int) n.size]; if (b.length > 0 && read(n, 0, b, 0, b.length) != b.length) throw new EOFException(path); return b; }
    public void close() throws IOException { disk.close(); }
}
