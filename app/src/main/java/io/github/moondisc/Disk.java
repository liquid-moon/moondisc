// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import java.io.*; import java.nio.ByteBuffer; import java.nio.channels.FileChannel; import java.util.*;
/** Where the bytes of a disc image come from. */
interface Disk extends Closeable {
    /** Reads exactly n bytes. Several threads may read at once. */
    void read(long at, byte[] b, int o, int n) throws IOException;

    /** Reads a few bytes from a place where nothing more is wanted. */
    void peek(long at, byte[] b) throws IOException;

    /** A file on this device, possibly inside another one. */
    final class Local implements Disk { private final FileChannel ch; private final long base; private final Closeable owner; Local(FileChannel c, long base, Closeable owner) { ch = c; this.base = base; this.owner = owner; }
        public void read(long at, byte[] b, int o, int n) throws IOException { ByteBuffer t = ByteBuffer.wrap(b, o, n); while (t.hasRemaining()) { int r = ch.read(t, base + at + t.position() - o); if (r < 0) throw new EOFException(L.t("e_cut")); } } public void peek(long at, byte[] b) throws IOException { read(at, b, 0, b.length); } public void close() throws IOException { owner.close(); } }

    /** A file on a network drive. Keeps recent pieces and fetches the next ones before they are asked for. Connects again by itself. */
    final class Remote implements Disk {
        /** The drive sent less than was asked for; the connection itself is fine. */
        private static final class Cut extends IOException { Cut() { super(L.t("e_data")); } }
        interface Connector { Smb connect() throws IOException; }
        private static final class Piece { long no; Smb.Call call; Smb from; byte[] m; int start, len; long used; IOException bad; }
        private static final int AHEAD = 8, KEEP = (int) Math.max(14, Math.min(32, Runtime.getRuntime().maxMemory() / (16 << 19))); private final Connector to; private final String share, path; private Smb link; private Smb.Handle file; private final int size; private final long length; private final Map<Long, Piece> pieces = new HashMap<Long, Piece>(); private final long[] recent = new long[8]; private int turn; private long clock; private boolean closed; volatile long bytes, waits; private long lastTry;
        Remote(Connector c, String share, String path) throws IOException { to = c; this.share = share; this.path = path; connect(); size = Math.min(1 << 19, link.readSize()); length = file.size; Arrays.fill(recent, -9); }
        private void connect() throws IOException { Smb s = to.connect(); boolean ok = false; try { file = s.open(s.tree(share), path, false); link = s; ok = true; } finally { if (!ok) s.close(); } }
        private synchronized Piece piece(long no, boolean ahead) throws IOException {
            if (closed) throw new IOException(L.t("e_disc_closed")); Piece p = pieces.get(no); if (p != null && p.bad == null) { if (!ahead) p.used = ++clock; return p; } if (no * size >= length) return null;
            if (!link.alive()) { if (ahead) return null; link.close(); connect(); } p = new Piece(); p.no = no; p.used = ++clock; p.from = link; p.call = link.read(file, no * size, (int) Math.min(size, length - no * size)); pieces.put(no, p);
            while (pieces.size() > KEEP) { Piece old = null; for (Piece x : pieces.values()) if (x != p && (old == null || x.used < old.used)) old = x; pieces.remove(old.no); } return p;
        }
        private Piece ready(long no) throws IOException {
            for (int go = 0; ; go++) { Piece p = null; try { p = piece(no, false); if (p == null) throw new EOFException(L.t("e_cut")); synchronized (p) { if (p.m == null) { if (!p.call.finished()) waits++; byte[] m = p.call.get(); int[] d = Smb.data(m); int want = (int) Math.min(size, length - no * size); if (d[1] < want) throw new Cut(); p.start = d[0]; p.len = d[1]; p.m = m; p.call = null; bytes += d[1]; } } return p; }
                catch (EOFException e) { throw e; } catch (Smb.Failure e) { if (p != null) p.bad = e; if (e.login() || go > 1) throw e; } catch (IOException e) { synchronized (this) { if (p != null) { p.bad = e; if (p.from == link && !(e instanceof Cut)) p.from.close(); } if (closed || go > 5) throw e; } try { Thread.sleep(Math.min(2000, 200L << go)); } catch (InterruptedException x) { throw new InterruptedIOException(); } } }
        }
        public void peek(long at, byte[] b) throws IOException {
            Smb.Call c = null; synchronized (this) { if (!closed && at + b.length <= length && !pieces.containsKey(at / size) && link.alive()) c = link.read(file, at, b.length); }
            if (c != null) try { byte[] m = c.get(); int[] d = Smb.data(m); if (d[1] == b.length) { System.arraycopy(m, d[0], b, 0, d[1]); return; } } catch (IOException ignored) { } read(at, b, 0, b.length);
        }
        public void read(long at, byte[] b, int o, int n) throws IOException {
            if (at < 0 || at + n > length) throw new EOFException(L.t("e_cut")); while (n > 0) { long no = at / size; Piece p = ready(no); int in = (int) (at - no * size), c = Math.min(n, p.len - in); System.arraycopy(p.m, p.start + in, b, o, c); at += c; o += c; n -= c; follow(no); }
        }
        /** Reading on from an earlier piece: fetch the next ones. */
        private void follow(long no) { synchronized (this) { boolean run = false, known = false; for (int i = 0; i < recent.length; i++) if (recent[i] == no) known = true; else if (recent[i] == no - 1) { run = true; recent[i] = no; } if (known && !run) return; if (!run) { recent[turn++ % recent.length] = no; return; } try { for (int i = 1; i <= AHEAD; i++) piece(no + i, true); } catch (IOException ignored) { } } }
        public synchronized void close() { closed = true; pieces.clear(); if (link != null) { link.close(file); link.close(); } } String about() { return link.about(); }
    }
}
