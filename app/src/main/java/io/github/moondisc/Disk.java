// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import java.io.*; import java.net.SocketTimeoutException; import java.nio.ByteBuffer; import java.nio.channels.FileChannel; import java.util.*;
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
        /** The file on the drive is no longer the one that was opened. */
        private static final class Changed extends IOException { Changed() { super(L.t("e_changed")); } }
        /** Makes connections to one drive, and decides how long to keep trying when the network fails. */
        static abstract class Connector {
            abstract Smb connect() throws IOException;
            /** The network has failed for more than a moment, or works again. */ void lost(boolean now) { }
            /** A line for the log. */ void note(String s) { }
            /** How long a connection may be silent: short at first, longer while new ones stay silent too, as with a sleeping disk. */ private volatile long quiet = SOON; private static final long SOON = 3000000000L;
            final void silent() { quiet = Math.min(Smb.QUIET, quiet * 2); }
            /** How long to go on trying, in ms. */ volatile long patience = 45000;
            private volatile boolean closed, troubled, once; private final Set<Smb> links = Collections.newSetFromMap(new WeakHashMap<Smb, Boolean>());
            final Smb open() throws IOException { if (closed) throw new IOException(L.t("e_disc_closed")); Smb s = connect(); synchronized (links) { links.add(s); } if (closed) s.close(); once = true; return s; }
            /** Ends all waiting at once. */
            final void shut() { closed = true; List<Smb> l; synchronized (links) { l = new ArrayList<Smb>(links); links.clear(); } for (Smb s : l) if (s != null) s.close(); }
            /** After try number go (from 0) failed: waits a little before the next one, or gives up. since: nanoTime of the first try. */
            final void again(IOException e, int go, long since) throws IOException {
                boolean refused = e instanceof Smb.Failure && ((Smb.Failure) e).login(); // a drive that has just started may refuse at first; more tries could lock the account
                if (closed || e instanceof Changed || refused && (!once || go > 1) || System.nanoTime() - since > patience * 1000000L) throw e;
                if (go > 0 && !troubled) { troubled = true; lost(true); }
                long end = System.nanoTime() + (refused ? 5000 : Math.min(3000, 200L << Math.min(go, 5))) * 1000000L; while (!closed && System.nanoTime() < end) try { Thread.sleep(50); } catch (InterruptedException x) { throw new InterruptedIOException(); }
            }
            final void fine() { quiet = SOON; if (troubled) { troubled = false; lost(false); } }
        }
        private static final class Piece { long no; Smb.Call call; Smb from; byte[] m; int start, len; long used; IOException bad; /** Read to its end: goes first when room is needed. Otherwise pieces fetched ahead go before they were used; on 3D discs, where two readers take turns, everything was fetched again and again. */ volatile boolean done; }
        /** Room for pieces, in bytes. */ private static final int ROOM = (int) Math.max(7 << 20, Math.min(16 << 20, Runtime.getRuntime().maxMemory() / 16)); /** Pieces to keep and to ask for ahead. Old drives give 64 KB at a time: then many small ones, or most of the time is spent waiting for the next. */ private final int keep, ahead; private final Connector to; private final String share, path; private volatile Smb link; private volatile Smb.Handle file; private final Object joining = new Object(); private final int size; private volatile long length = -1; private final Map<Long, Piece> pieces = new HashMap<Long, Piece>(); private final long[] recent = new long[8]; private int turn; private long clock; private volatile boolean closed; volatile long bytes, waits; private long lastTry;
        Remote(Connector c, String share, String path) throws IOException { to = c; this.share = share; this.path = path; connect(); size = Math.min(1 << 19, link.readSize()); keep = ROOM / size; ahead = (size < 1 << 18 || ROOM < 10 << 20 ? 2 << 20 : 4 << 20) / size; length = file.size; Arrays.fill(recent, -9); }
        private void connect() throws IOException { Smb s = to.open(); boolean ok = false; try { if (length >= 0) s.quiet = to.quiet; Smb.Handle f = s.open(s.tree(share), path, false); s.quiet = to.quiet; if (length >= 0 && f.size != length) throw new Changed(); synchronized (this) { if (closed) throw new IOException(L.t("e_disc_closed")); file = f; link = s; } ok = true; } finally { if (!ok) s.close(); } }
        /** Connects again when needed. Not while holding the lock on the pieces: that can take long, and closing must not wait for it. */
        private void renew() throws IOException { if (link.alive()) return; synchronized (joining) { if (!closed && !link.alive()) { link.close(); long t = System.nanoTime(); connect(); to.note("network: connected again in " + (System.nanoTime() - t) / 1000000 + " ms"); } } }
        private synchronized Piece piece(long no, boolean ahead) throws IOException {
            if (closed) throw new IOException(L.t("e_disc_closed")); Piece p = pieces.get(no); if (p != null && p.bad == null) { if (!ahead) p.used = ++clock; return p; } if (no * size >= length) return null;
            if (!link.alive()) { if (ahead) return null; throw new IOException(L.t("e_dropped")); } p = new Piece(); p.no = no; p.used = ++clock; p.from = link; p.call = link.read(file, no * size, (int) Math.min(size, length - no * size)); pieces.put(no, p);
            while (pieces.size() > keep) { Piece old = null; for (Piece x : pieces.values()) if (x != p && (old == null || (x.done != old.done ? x.done : x.used < old.used))) old = x; pieces.remove(old.no); } return p;
        }
        private Piece ready(long no) throws IOException {
            long since = System.nanoTime(); for (int go = 0; ; go++) { Piece p = null; try { renew(); p = piece(no, false); if (p == null) throw new EOFException(L.t("e_cut")); synchronized (p) { if (p.m == null) { if (!p.call.finished()) waits++; byte[] m = p.call.get(); int[] d = Smb.data(m); int want = (int) Math.min(size, length - no * size); if (d[1] < want) throw new Cut(); p.start = d[0]; p.len = d[1]; p.m = m; p.call = null; bytes += d[1]; to.fine(); } } return p; }
                catch (EOFException e) { throw e; } catch (IOException e) { if (p == null && e instanceof SocketTimeoutException) to.silent(); synchronized (this) { if (p != null) { p.bad = e; if (p.from == link && p.from.alive() && !(e instanceof Cut)) { if (e instanceof SocketTimeoutException) to.silent(); to.note("network: " + (e instanceof SocketTimeoutException ? "nothing for " + p.from.quiet / 1000000000 + " s" : e.toString()) + ", taking a new connection"); p.from.close(); } /* also after a refusal: the drive may have forgotten the session or the file */ } } if (closed || e instanceof Cut && go > 5) throw e; to.again(e, go, since); } }
        }
        public void peek(long at, byte[] b) throws IOException {
            Smb.Call c = null; synchronized (this) { if (!closed && at + b.length <= length && !pieces.containsKey(at / size) && link.alive()) c = link.read(file, at, b.length); }
            if (c != null) try { byte[] m = c.get(); int[] d = Smb.data(m); if (d[1] == b.length) { System.arraycopy(m, d[0], b, 0, d[1]); return; } } catch (IOException ignored) { } read(at, b, 0, b.length);
        }
        public void read(long at, byte[] b, int o, int n) throws IOException {
            if (at < 0 || at + n > length) throw new EOFException(L.t("e_cut")); while (n > 0) { long no = at / size; Piece p = ready(no); int in = (int) (at - no * size), c = Math.min(n, p.len - in); System.arraycopy(p.m, p.start + in, b, o, c); if (in + c == p.len) p.done = true; at += c; o += c; n -= c; follow(no); }
        }
        /** Reading on from an earlier piece: fetch the next ones. */
        private void follow(long no) { synchronized (this) { boolean run = false, known = false; for (int i = 0; i < recent.length; i++) if (recent[i] == no) known = true; else if (recent[i] == no - 1) { run = true; recent[i] = no; } if (known && !run) return; if (!run) { recent[turn++ % recent.length] = no; return; } try { for (int i = 1; i <= ahead && link.spare(); i++) piece(no + i, true); } catch (IOException ignored) { } } }
        public void close() { closed = true; Smb l = link; if (l != null) { l.close(file); l.close(); } synchronized (this) { pieces.clear(); } } String about() { return link.about(); }
    }
}
