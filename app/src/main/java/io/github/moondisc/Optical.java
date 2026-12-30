// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;

import java.io.*;
import java.util.*;

/**
 * An optical drive on USB. Android does not mount discs, but every drive understands the same few commands:
 * is there a disc, how large is it, read these sectors. Sent over the ordinary USB storage protocol.
 * Only plain reading is used. What a drive refuses to hand out, because the disc is protected, stays unread.
 */
final class Optical implements Disk {
    /** The two directions of the cable. Both return the number of bytes, or a negative number when it fails. */
    interface Pipe extends Closeable { int send(byte[] b, int n, int ms); int receive(byte[] b, int o, int n, int ms); /** Clears a direction that was refused. */ void clear(boolean in); /** Starts the protocol anew. */ void reset(); }
    /** An answer from the drive that is not a success. */
    static final class Refused extends IOException { final int key, code, more; Refused(int k, int c, int m, String s) { super(s); key = k; code = c; more = m; } }

    /** It answers, but does not read discs. */
    static final class Other extends IOException { Other() { super(L.t("usb_not_optical")); } }

    private static final int S = 2048, BLOCK = 32, KEEP = 384;
    private final Pipe pipe; private int tag; private final long sectors; final String name; private volatile boolean closed;
    private final LinkedHashMap<Long, byte[]> cache = new LinkedHashMap<Long, byte[]>(16, .75f, true);

    Optical(Pipe p) throws IOException {
        pipe = p;
        byte[] q = new byte[36];
        command(new byte[]{0x12, 0, 0, 0, 36, 0}, q, 36, 5000);
        if ((q[0] & 31) != 5) throw new Other();
        name = (new String(q, 8, 8, "US-ASCII").trim() + " " + new String(q, 16, 16, "US-ASCII").trim()).trim();
        ready();
        byte[] c = new byte[8];
        again(new byte[]{0x25, 0, 0, 0, 0, 0, 0, 0, 0, 0}, c, 8);
        long last = be(c, 0), size = be(c, 4);
        if (size != S || last == 0) throw new IOException(L.t("usb_no_disc"));
        sectors = last + 1;
    }
    private static long be(byte[] b, int o) { return (b[o] & 255L) << 24 | (b[o + 1] & 255L) << 16 | (b[o + 2] & 255L) << 8 | b[o + 3] & 255L; }

    /** Waits while the disc spins up, which can take half a minute. */
    private void ready() throws IOException {
        long end = System.nanoTime() + 45000000000L;
        while (true) try { command(new byte[6], null, 0, 10000); return; } catch (Refused r) {
            if (r.key == 2 && r.code == 0x3A) throw new IOException(L.t("usb_no_disc"));
            if (r.key != 2 && r.key != 6 || System.nanoTime() > end) throw r;
            rest(400);
        }
    }
    private static void rest(long ms) throws IOException { try { Thread.sleep(ms); } catch (InterruptedException e) { throw new InterruptedIOException(); } }

    /** A command that may be repeated when the drive was not quite ready or the cable had a hiccup. */
    private void again(byte[] c, byte[] into, int n) throws IOException {
        for (int go = 0; ; go++) try { command(c, into, n, 30000); return; } catch (Refused r) {
            if (r.key == 5 && r.code == 0x6F) throw new IOException(L.t("e_locked_disc"));
            if (r.key == 5 || go > 4) throw r;
            if (r.key == 2 || r.key == 6) ready(); else rest(200);
        } catch (InterruptedIOException e) { throw e; } catch (IOException e) { if (closed || go > 2) throw e; pipe.reset(); rest(300); }
    }

    private synchronized void command(byte[] c, byte[] into, int n, int ms) throws IOException {
        if (closed) throw new IOException(L.t("e_disc_closed"));
        int status = transfer(c, into, n, ms);
        if (status == 0) return;
        if (status != 1) throw new IOException(L.t("usb_broken"));
        byte[] s = new byte[18];
        if (transfer(new byte[]{3, 0, 0, 0, 18, 0}, s, 18, 5000) != 0) throw new IOException(L.t("usb_broken"));
        int key = s[2] & 15, code = s[12] & 255, more = s[13] & 255;
        throw new Refused(key, code, more, L.t("usb_error", String.format(Locale.US, "%X/%02X/%02X", key, code, more)));
    }
    /** One round of the storage protocol: command, data, result. */
    private int transfer(byte[] c, byte[] into, int n, int ms) throws IOException {
        byte[] w = new byte[31]; int id = ++tag;
        w[0] = 'U'; w[1] = 'S'; w[2] = 'B'; w[3] = 'C';
        for (int i = 0; i < 4; i++) { w[4 + i] = (byte) (id >> i * 8); w[8 + i] = (byte) (n >> i * 8); }
        w[12] = (byte) 0x80; w[14] = (byte) c.length;
        System.arraycopy(c, 0, w, 15, c.length);
        if (pipe.send(w, 31, 5000) != 31) { pipe.clear(false); throw new IOException(L.t("usb_broken")); }
        int got = 0;
        while (got < n) { int k = Math.min(16384, n - got), r = pipe.receive(into, got, k, ms); if (r < 0) { pipe.clear(true); break; } got += r; if (r < k) break; }
        byte[] a = new byte[13];
        int r = pipe.receive(a, 0, 13, ms);
        if (r < 0) { pipe.clear(true); r = pipe.receive(a, 0, 13, ms); }
        if (r != 13 || a[0] != 'U' || a[1] != 'S' || a[2] != 'B' || a[3] != 'S') throw new IOException(L.t("usb_broken"));
        for (int i = 0; i < 4; i++) if (a[4 + i] != (byte) (id >> i * 8)) throw new IOException(L.t("usb_broken"));
        return a[12] == 0 && got < n && c[0] != 0x12 && c[0] != 3 ? 2 : a[12] & 255;
    }

    /** Reading goes in pieces of 64 KB; the last ones are kept, as moving the laser takes long. */
    private byte[] block(long no) throws IOException {
        synchronized (cache) { byte[] b = cache.get(no); if (b != null) return b; }
        long first = no * BLOCK; int n = (int) Math.min(BLOCK, sectors - first);
        if (n <= 0) throw new EOFException(L.t("e_cut"));
        byte[] b = new byte[n * S];
        again(new byte[]{0x28, 0, (byte) (first >> 24), (byte) (first >> 16), (byte) (first >> 8), (byte) first, 0, 0, (byte) n, 0}, b, b.length);
        synchronized (cache) { cache.put(no, b); if (cache.size() > KEEP) { Iterator<byte[]> i = cache.values().iterator(); i.next(); i.remove(); } }
        return b;
    }
    public void read(long at, byte[] b, int o, int n) throws IOException {
        while (n > 0) { long no = at / (BLOCK * S); int in = (int) (at % (BLOCK * S)); byte[] x = block(no); int k = Math.min(n, x.length - in); if (k <= 0) throw new EOFException(L.t("e_cut")); System.arraycopy(x, in, b, o, k); at += k; o += k; n -= k; }
    }
    public void peek(long at, byte[] b) throws IOException { read(at, b, 0, b.length); }
    long size() { return sectors * S; }
    public void close() throws IOException { closed = true; synchronized (this) { pipe.close(); } }
}
