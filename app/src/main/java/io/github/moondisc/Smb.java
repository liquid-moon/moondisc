// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import java.io.*; import java.net.*; import java.nio.ByteBuffer; import java.nio.channels.SocketChannel; import java.security.*; import java.util.*; import java.util.concurrent.*; import javax.crypto.Cipher; import javax.crypto.Mac; import javax.crypto.spec.*;
/** A connection to a network drive (SMB 2.0 to 3.0.2): sign in, list, read. Read only. Requests may overlap, so reading ahead does not wait for one answer after another. */
final class Smb implements Closeable {
    static final class Entry { String name; boolean dir; long size; }
    static final class Handle { byte[] id; long size; int tree; }
    static final class Failure extends IOException { final int status; Failure(int s, String m) { super(m); status = s; } boolean login() { return status == 0xC000006D || status == 0xC000006E || status == 0xC0000022 || status == 0xC0000071 || status == 0xC0000072 || status == 0xC0000234 || status == 0xC0000224; } }
    /** One request under way. */
    static final class Call { private byte[] answer; private IOException bad; private final CountDownLatch done = new CountDownLatch(1); private boolean signed, sealed; boolean finished() { return done.getCount() == 0; }
        byte[] get() throws IOException { try { if (!done.await(20, TimeUnit.SECONDS)) throw new SocketTimeoutException(L.t("e_silent")); } catch (InterruptedException e) { throw new InterruptedIOException(); } if (bad != null) throw new IOException(bad.getMessage(), bad); return answer; } }
    private static final int NEGOTIATE = 0, SETUP = 1, TREE = 3, CREATE = 5, CLOSE = 6, READ = 8, IOCTL = 11, QUERY = 14;
    private final SocketChannel channel; private final ByteBuffer in = ByteBuffer.allocateDirect(1 << 17); private final BlockingQueue<byte[]> out = new LinkedBlockingQueue<byte[]>(); private final Map<Long, Call> open = new HashMap<Long, Call>(); private final String host; private volatile boolean dead; private volatile IOException why;
    private long nextId, session; private int credits = 1, dialect, maxRead = 65536; private boolean big, sign, encrypt; private byte[] signKey, inKey, outKey; private long nonce = new SecureRandom().nextLong();

    Smb(String host, int port, String user, String pass) throws IOException {
        this.host = host; InetAddress a; try { a = InetAddress.getByName(host); } catch (UnknownHostException e) { throw new IOException(L.t("e_unknown_host", host)); }
        channel = SocketChannel.open(); try { channel.socket().setTcpNoDelay(true); channel.socket().setReceiveBufferSize(1 << 20); channel.socket().connect(new InetSocketAddress(a, port), 6000); } catch (IOException e) { channel.close(); throw new IOException(L.t("e_no_connect", host), e); } in.flip(); // The channel itself reads and writes at the same time; its streams on Android do not: one waits for the other.
        thread("smb-send", new Runnable() { public void run() { try { while (!dead) { byte[] m = out.take(); if (m.length == 0) return; byte[] p = new byte[m.length + 4]; p[1] = (byte) (m.length >> 16); p[2] = (byte) (m.length >> 8); p[3] = (byte) m.length; System.arraycopy(m, 0, p, 4, m.length); ByteBuffer o = ByteBuffer.wrap(p); while (o.hasRemaining()) channel.write(o); } } catch (IOException e) { fail(e); } catch (InterruptedException e) { } } });
        thread("smb-receive", new Runnable() { public void run() { try { receive(); } catch (IOException e) { fail(e); } catch (RuntimeException e) { fail(new IOException(e.toString())); } catch (OutOfMemoryError e) { fail(new IOException(e.toString())); } catch (GeneralSecurityException e) { fail(new IOException(e.toString())); } } });
        boolean ok = false; try { start(user, pass); ok = true; } catch (GeneralSecurityException e) { throw new IOException(e); } catch (RuntimeException e) { throw new IOException(L.t("e_data"), e); /* nonsense from the other side */ } finally { if (!ok) close(); }
    }
    private static void thread(String n, Runnable r) { Thread t = new Thread(r, n); t.setDaemon(true); t.setPriority(Thread.NORM_PRIORITY + 1); t.start(); }
    boolean alive() { return !dead; } int readSize() { return Math.min(maxRead, big ? 1 << 20 : 65536); } String about() { return "SMB " + (dialect >> 8) + "." + (dialect >> 4 & 15) + ((dialect & 15) != 0 ? "." + (dialect & 15) : "") + (encrypt ? " encrypted" : sign ? " signed" : ""); }
    public void close() { fail(new IOException(L.t("e_closed"))); }
    private void fail(IOException e) { List<Call> l; synchronized (open) { if (dead) return; dead = true; why = e; l = new ArrayList<Call>(open.values()); open.clear(); open.notifyAll(); } out.add(new byte[0]); try { channel.close(); } catch (IOException ignored) { } for (Call c : l) { c.bad = new IOException(L.t("e_dropped"), e); c.done.countDown(); } }

    // ---- messages
    private Call send(int cmd, int tree, byte[] body, int payload) throws IOException {
        int charge = big ? Math.max(1, (payload + 65535) / 65536) : dialect >= 0x210 ? 1 : 0, cost = Math.max(1, charge); Call c = new Call(); byte[] m = new byte[64 + body.length];
        synchronized (open) {
            long end = System.nanoTime() + 20000000000L; while (!dead && credits < cost) { if (System.nanoTime() > end) throw new SocketTimeoutException(L.t("e_silent")); try { open.wait(500); } catch (InterruptedException e) { throw new InterruptedIOException(); } } if (dead) throw new IOException(L.t("e_dropped"), why); credits -= cost; long id = nextId; nextId += cost;
            m[0] = (byte) 0xFE; m[1] = 'S'; m[2] = 'M'; m[3] = 'B'; le(m, 4, 64, 2); le(m, 6, charge, 2); le(m, 12, cmd, 2); le(m, 14, Math.max(1, Math.min(256, 256 - credits)), 2); le(m, 24, id, 8); le(m, 36, tree, 4); le(m, 40, session, 8); System.arraycopy(body, 0, m, 64, body.length); open.put(id, c);
            try { if (encrypt && session != 0 && cmd != SETUP) { c.sealed = true; m = seal(m); } else if (signKey != null && (sign || cmd != READ)) { c.signed = true; m[16] |= 8; System.arraycopy(signature(m, 0, m.length), 0, m, 48, 16); } } catch (GeneralSecurityException e) { throw new IOException(e); } out.add(m);
        }
        return c;
    }
    private void receive() throws IOException, GeneralSecurityException {
        byte[] h = new byte[4]; while (true) {
            full(h, 4); int n = (h[1] & 255) << 16 | (h[2] & 255) << 8 | h[3] & 255; if (h[0] != 0) continue; if (n > (1 << 20) + (1 << 17)) throw new IOException(L.t("e_data")); byte[] m = new byte[n]; full(m, n); boolean sealed = n > 52 && (m[0] & 255) == 0xFD; if (sealed) m = unseal(m); if (m.length < 64 || (m[0] & 255) != 0xFE) throw new IOException((m.length > 0 ? m[0] & 255 : 0) == 0xFF ? L.t("e_smb1") : L.t("e_answer"));
            for (int at = 0; ; ) {
                int next = (int) le(m, at + 20, 4), end = next == 0 ? m.length : at + next; byte[] one = at == 0 && next == 0 ? m : Arrays.copyOfRange(m, at, end); long id = le(one, 24, 8); int status = (int) le(one, 8, 4); Call c; synchronized (open) { credits += (int) le(one, 14, 2); open.notifyAll(); if (status == 0x103) c = null; else c = open.remove(id); }
                if (c != null) { if (c.sealed && !sealed) throw forged(c); /* An answer without signature is only believed when it says that the session is over. */ if (c.signed && !sealed && (one[16] & 8) == 0 && status != 0xC0000203 && status != 0xC000035C) throw forged(c); if (c.signed && !sealed && (one[16] & 8) != 0) { byte[] was = Arrays.copyOfRange(one, 48, 64); Arrays.fill(one, 48, 64, (byte) 0); if (!MessageDigest.isEqual(was, signature(one, 0, one.length))) throw forged(c); } c.answer = one; c.done.countDown(); } if (next == 0) break; at += next;
            }
        }
    }
    /** The one who asked learns the reason; the connection ends for everybody. */
    private IOException forged(Call c) { c.bad = new IOException(L.t("e_signature")); c.done.countDown(); return c.bad; }
    private void full(byte[] b, int n) throws IOException { for (int o = 0; o < n; ) { if (!in.hasRemaining()) { in.clear(); int r = channel.read(in); in.flip(); if (r < 0) throw new EOFException(L.t("e_dropped")); continue; } int c = Math.min(n - o, in.remaining()); in.get(b, o, c); o += c; } }
    private static int status(byte[] m) { return (int) le(m, 8, 4); }
    private byte[] ask(int cmd, int tree, byte[] body, int payload, String what) throws IOException { byte[] m = send(cmd, tree, body, payload).get(); int s = status(m); if (s != 0 && s != 0x80000005) throw failure(s, what); if (m.length < 64 + (cmd == CREATE ? 80 : cmd == IOCTL ? 48 : cmd == TREE ? 16 : 8)) throw new IOException(L.t("e_data")); return m; }
    private static Failure failure(int s, String what) {
        String t; switch (s) { case 0xC000006D: t = L.t("e_login"); break; case 0xC0000022: t = L.t("e_denied"); break; case 0xC000006E: t = L.t("e_restricted"); break; case 0xC0000071: case 0xC0000224: t = L.t("e_expired"); break; case 0xC0000072: t = L.t("e_disabled"); break; case 0xC0000234: t = L.t("e_locked"); break; case 0xC00000CC: t = L.t("e_no_share"); break; case 0xC0000034: case 0xC000003A: t = L.t("e_no_file"); break; case 0xC0000043: t = L.t("e_in_use"); break; default: t = L.t("e_status", String.format(Locale.US, "%08X", s)); } return new Failure(s, what + t);
    }

    // ---- signing in
    private void start(String user, String pass) throws IOException, GeneralSecurityException {
        ByteArrayOutputStream b = new ByteArrayOutputStream(); int[] d = {0x202, 0x210, 0x300, 0x302}; put(b, 36, 2); put(b, d.length, 2); put(b, 1, 2); put(b, 0, 2); put(b, 0x44, 4); byte[] guid = new byte[16]; new SecureRandom().nextBytes(guid); b.write(guid); put(b, 0, 8); for (int x : d) put(b, x, 2);
        byte[] m; try { m = ask(NEGOTIATE, 0, b.toByteArray(), 0, ""); } catch (Failure e) { throw new IOException(L.t("e_no_smb2", e.getMessage())); } catch (IOException e) { if (why instanceof EOFException || why != null && String.valueOf(why.getMessage()).contains("reset")) throw new IOException(L.t("e_maybe_smb1")); throw why != null && why.getMessage() != null && why.getMessage().contains("SMB1") ? why : e; }
        int mode = (int) le(m, 66, 2); dialect = (int) le(m, 68, 2); int caps = (int) le(m, 88, 4); big = dialect >= 0x210 && (caps & 4) != 0; maxRead = (int) Math.max(65536, Math.min(1 << 23, le(m, 96, 4))); boolean must = (mode & 2) != 0, canSeal = dialect >= 0x300 && (caps & 0x40) != 0;
        String dom = ""; int i = user.indexOf('\\'); if (i > 0) { dom = user.substring(0, i); user = user.substring(i + 1); } if (user.length() == 0) { user = "guest"; pass = ""; }
        ByteArrayOutputStream n = new ByteArrayOutputStream(); int flags = 0xE0088215 | 0x800000; flags &= ~0x40000000; n.write("NTLMSSP\0".getBytes("US-ASCII")); put(n, 1, 4); put(n, flags, 4); put(n, 0, 8); put(n, 0, 8);
        m = send(SETUP, 0, setup(n.toByteArray()), 0).get(); if (status(m) != 0xC0000016) throw failure(status(m), ""); session = le(m, 40, 8); int so = (int) le(m, 68, 2), sl = (int) le(m, 70, 2); byte[] c = Arrays.copyOfRange(m, so, so + sl); int nt = find(c); c = Arrays.copyOfRange(c, nt, c.length);
        byte[] challenge = Arrays.copyOfRange(c, 24, 32), target = Arrays.copyOfRange(c, (int) le(c, 44, 4), (int) (le(c, 44, 4) + le(c, 40, 2))); long time = (System.currentTimeMillis() + 11644473600000L) * 10000; boolean stamp = false; for (int o = 0; o + 4 <= target.length; ) { int t = (int) le(target, o, 2), l = (int) le(target, o + 2, 2); if (t == 0) break; if (t == 7) { time = le(target, o + 4, 8); stamp = true; } o += 4 + l; }
        byte[] key = hmac("HmacMD5", md4(pass.getBytes("UTF-16LE")), (user.toUpperCase(Locale.ROOT) + dom).getBytes("UTF-16LE")), mine = new byte[8]; new SecureRandom().nextBytes(mine); ByteArrayOutputStream t = new ByteArrayOutputStream(); t.write(new byte[]{1, 1, 0, 0, 0, 0, 0, 0}); put(t, time, 8); t.write(mine); put(t, 0, 4); t.write(target); put(t, 0, 4); byte[] blob = t.toByteArray(), proof = hmac("HmacMD5", key, join(challenge, blob)), ntr = join(proof, blob), lm = stamp ? new byte[24] : join(hmac("HmacMD5", key, join(challenge, mine)), mine), base = hmac("HmacMD5", key, proof);
        byte[][] f = {lm, ntr, dom.getBytes("UTF-16LE"), user.getBytes("UTF-16LE"), "MOONDISC".getBytes("UTF-16LE"), new byte[0]}; n = new ByteArrayOutputStream(); n.write("NTLMSSP\0".getBytes("US-ASCII")); put(n, 3, 4); int off = 64; for (byte[] x : f) { put(n, x.length, 2); put(n, x.length, 2); put(n, off, 4); off += x.length; } put(n, flags, 4); for (byte[] x : f) n.write(x);
        m = send(SETUP, 0, setup(n.toByteArray()), 0).get(); if (status(m) != 0) throw failure(status(m), ""); int sf = (int) le(m, 66, 2); boolean guest = (sf & 3) != 0;
        if (guest) { if (must) throw new IOException(L.t("e_no_guest")); /* Somebody who gave a password must not end up at a server that never checked it. */ if (pass.length() > 0) throw failure(0xC000006D, ""); return; } if (dialect >= 0x300) { signKey = kdf(base, "SMB2AESCMAC\0", "SmbSign\0"); outKey = kdf(base, "SMB2AESCCM\0", "ServerIn \0"); inKey = kdf(base, "SMB2AESCCM\0", "ServerOut\0"); } else signKey = base; sign = must; if ((sf & 4) != 0) { if (!canSeal) throw new IOException(L.t("e_cipher")); encrypt = true; } sealable = canSeal;
    }
    private boolean sealable;
    private static byte[] setup(byte[] token) { ByteArrayOutputStream b = new ByteArrayOutputStream(); put(b, 25, 2); b.write(0); b.write(1); put(b, 0, 4); put(b, 0, 4); put(b, 88, 2); put(b, token.length, 2); put(b, 0, 8); b.write(token, 0, token.length); return b.toByteArray(); }
    private static int find(byte[] c) throws IOException { for (int i = 0; i + 8 <= c.length; i++) if (c[i] == 'N' && c[i + 1] == 'T' && c[i + 2] == 'L' && c[i + 3] == 'M' && c[i + 4] == 'S' && c[i + 5] == 'S' && c[i + 6] == 'P' && c[i + 7] == 0) return i; throw new IOException(L.t("e_no_ntlm")); }

    // ---- files
    int tree(String share) throws IOException {
        byte[] p = ("\\\\" + host + "\\" + share).getBytes("UTF-16LE"); ByteArrayOutputStream b = new ByteArrayOutputStream(); put(b, 9, 2); put(b, 0, 2); put(b, 72, 2); put(b, p.length, 2); b.write(p, 0, p.length); byte[] m = ask(TREE, 0, b.toByteArray(), 0, "\"" + share + "\": "); if ((le(m, 68, 4) & 0x8000) != 0 && !encrypt) { if (!sealable) throw new IOException(L.t("e_share_cipher")); encrypt = true; } return (int) le(m, 36, 4);
    }
    Handle open(int tree, String path, boolean dir) throws IOException {
        byte[] p = path.replace('/', '\\').getBytes("UTF-16LE"); ByteArrayOutputStream b = new ByteArrayOutputStream(); put(b, 57, 2); put(b, 0, 2); put(b, 2, 4); put(b, 0, 8); put(b, 0, 8); put(b, path.equals("srvsvc") ? 0x12019F : dir ? 0x100081 : 0x120089, 4); put(b, 0, 4); put(b, 7, 4); put(b, 1, 4); put(b, dir ? 1 : path.equals("srvsvc") ? 0 : 0x40, 4); put(b, 120, 2); put(b, p.length, 2); put(b, 0, 8); b.write(p, 0, p.length); if (p.length == 0) put(b, 0, 2);
        byte[] m = ask(CREATE, tree, b.toByteArray(), 0, ""); Handle h = new Handle(); h.tree = tree; h.size = le(m, 64 + 48, 8); h.id = Arrays.copyOfRange(m, 64 + 64, 64 + 80); if (h.size < 0) throw new IOException(L.t("e_data")); return h;
    }
    void close(Handle h) { ByteArrayOutputStream b = new ByteArrayOutputStream(); put(b, 24, 2); put(b, 0, 2); put(b, 0, 4); b.write(h.id, 0, 16); try { send(CLOSE, h.tree, b.toByteArray(), 0); } catch (IOException ignored) { } }
    Call read(Handle h, long at, int n) throws IOException { ByteArrayOutputStream b = new ByteArrayOutputStream(); put(b, 49, 2); put(b, 0x50, 1); put(b, 0, 1); put(b, n, 4); put(b, at, 8); b.write(h.id, 0, 16); put(b, 0, 4); put(b, 0, 4); put(b, 0, 4); put(b, 0, 2); put(b, 0, 2); b.write(0); return send(READ, h.tree, b.toByteArray(), n); }
    /** Bytes of a finished read: {start, length} in its answer; length 0 = end of the file. */
    static int[] data(byte[] m) throws IOException { int s = status(m); if (s == 0xC0000011) return new int[]{0, 0}; if (s != 0 && s != 0x80000005) throw failure(s, ""); int o = m.length < 72 ? 0 : m[66] & 255, n = m.length < 72 ? -1 : (int) le(m, 68, 4); if (n < 0 || n > m.length - o) throw new IOException(L.t("e_data")); return new int[]{o, n}; }
    List<Entry> list(int tree, String path) throws IOException {
        Handle h = open(tree, path, true); List<Entry> l = new ArrayList<Entry>(); try { for (int first = 1; ; first = 0) {
            ByteArrayOutputStream b = new ByteArrayOutputStream(); put(b, 33, 2); put(b, 1, 1); put(b, first, 1); put(b, 0, 4); b.write(h.id, 0, 16); put(b, 96, 2); put(b, 2, 2); put(b, 65536, 4); put(b, '*', 2); byte[] m = send(QUERY, tree, b.toByteArray(), 65536).get(); int s = status(m); if (s == 0x80000006 || s == 0xC000000F) break; if (s != 0) throw failure(s, "");
            int o = (int) le(m, 66, 2), end = o + (int) le(m, 68, 4); while (o + 64 <= end) { int next = (int) le(m, o, 4); Entry e = new Entry(); e.size = le(m, o + 40, 8); int a = (int) le(m, o + 56, 4), n = (int) le(m, o + 60, 4); e.dir = (a & 16) != 0; e.name = new String(m, o + 64, n, "UTF-16LE"); if (!e.name.startsWith(".") && (a & 6) == 0) l.add(e); if (next <= 0) break; o += next; } if (l.size() > 200000) throw new IOException(L.t("e_data"));
        } } catch (RuntimeException e) { throw new IOException(L.t("e_data"), e); } finally { close(h); } return l;
    }
    /** Names of the shared folders. */
    List<String> shares() throws IOException {
        int t = tree("IPC$"); Handle h = open(t, "srvsvc", false); try {
            ByteArrayOutputStream b = new ByteArrayOutputStream(); rpc(b, 11, 72, 1); put(b, 4280, 2); put(b, 4280, 2); put(b, 0, 4); put(b, 1, 4); put(b, 0, 2); put(b, 1, 2); hex(b, "c84f324b7016d30112785a47bf6ee188"); put(b, 3, 4); hex(b, "045d888aeb1cc9119fe808002b104860"); put(b, 2, 4); pipe(h, b.toByteArray());
            ByteArrayOutputStream s = new ByteArrayOutputStream(); String n = "\\\\" + host + "\0"; put(s, 0x20000, 4); put(s, n.length(), 4); put(s, 0, 4); put(s, n.length(), 4); s.write(n.getBytes("UTF-16LE")); if (n.length() % 2 != 0) put(s, 0, 2); put(s, 1, 4); put(s, 1, 4); put(s, 0x20004, 4); put(s, 0, 4); put(s, 0, 4); put(s, -1, 4); put(s, 0x20008, 4); put(s, 0, 4);
            b = new ByteArrayOutputStream(); rpc(b, 0, 24 + s.size(), 2); put(b, s.size(), 4); put(b, 0, 2); put(b, 15, 2); b.write(s.toByteArray()); byte[] r = pipe(h, b.toByteArray()); int c = (int) le(r, 12, 4), o = 24; if (c < 0 || c > r.length / 12) throw new IOException(L.t("e_no_list")); List<String> l = new ArrayList<String>(); int[] type = new int[c]; boolean[] named = new boolean[c], noted = new boolean[c]; for (int i = 0; i < c; i++, o += 12) { named[i] = le(r, o, 4) != 0; type[i] = (int) le(r, o + 4, 4); noted[i] = le(r, o + 8, 4) != 0; }
            for (int i = 0; i < c; i++) for (int k = 0; k < 2; k++) if (k == 0 ? named[i] : noted[i]) { int len = (int) le(r, o + 8, 4); if (k == 0 && (type[i] & 0xFFFFFFF) == 0 && type[i] >= 0) { String x = new String(r, o + 12, Math.max(0, len - 1) * 2, "UTF-16LE"); if (!x.endsWith("$")) l.add(x); } o += 12 + len * 2 + 3 & ~3; } Collections.sort(l, String.CASE_INSENSITIVE_ORDER); return l;
        } catch (RuntimeException e) { throw new IOException(L.t("e_no_list")); } finally { close(h); }
    }
    private static void rpc(ByteArrayOutputStream b, int type, int len, int call) { b.write(5); b.write(0); b.write(type); b.write(3); put(b, 0x10, 4); put(b, len, 2); put(b, 0, 2); put(b, call, 4); }
    /** Sends to the pipe and collects the whole answer without its headers. */
    private byte[] pipe(Handle h, byte[] q) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream(); put(b, 57, 2); put(b, 0, 2); put(b, 0x11C017, 4); b.write(h.id, 0, 16); put(b, 120, 4); put(b, q.length, 4); put(b, 0, 4); put(b, 0, 4); put(b, 0, 4); put(b, 65536, 4); put(b, 1, 4); put(b, 0, 4); b.write(q); byte[] m = ask(IOCTL, h.tree, b.toByteArray(), 65536, ""); int o = (int) le(m, 64 + 32, 4), n = (int) le(m, 64 + 36, 4);
        ByteArrayOutputStream got = new ByteArrayOutputStream(), all = new ByteArrayOutputStream(); got.write(m, o, n); int at = 0; while (true) { byte[] g = got.toByteArray(); while (g.length - at < 16 || g.length - at < le(g, at + 8, 2)) { byte[] r = read(h, 0, 65536).get(); int[] d = data(r); if (d[1] == 0) throw new IOException(L.t("e_no_list")); got.write(r, d[0], d[1]); g = got.toByteArray(); } int f = (int) le(g, at + 8, 2); if (f < 24 || at > 1 << 24 || g[at + 2] == 3) throw new IOException(L.t("e_no_list")); if (g[at + 2] == 2) all.write(g, at + 24, f - 24); boolean last = (g[at + 3] & 2) != 0; at += f; if (last) return all.toByteArray(); }
    }

    // ---- keys and small helpers
    private byte[] signature(byte[] m, int o, int n) throws GeneralSecurityException { if (dialect < 0x300) { Mac h = Mac.getInstance("HmacSHA256"); h.init(new SecretKeySpec(signKey, "HmacSHA256")); h.update(m, o, n); return Arrays.copyOf(h.doFinal(), 16); } return cmac(signKey, Arrays.copyOfRange(m, o, o + n)); }
    static byte[] cmac(byte[] k, byte[] m) throws GeneralSecurityException {
        Cipher e = Cipher.getInstance("AES/ECB/NoPadding"); e.init(1, new SecretKeySpec(k, "AES")); byte[] a = twice(e.doFinal(new byte[16])); int n = Math.max(1, (m.length + 15) / 16) * 16; byte[] p = Arrays.copyOf(m, n); if (m.length != n) { p[m.length] = (byte) 0x80; a = twice(a); } for (int i = 0; i < 16; i++) p[n - 16 + i] ^= a[i]; Cipher c = Cipher.getInstance("AES/CBC/NoPadding"); c.init(1, new SecretKeySpec(k, "AES"), new IvParameterSpec(new byte[16])); p = c.doFinal(p); return Arrays.copyOfRange(p, n - 16, n);
    }
    private static byte[] twice(byte[] b) { byte[] r = new byte[16]; for (int i = 0; i < 16; i++) r[i] = (byte) (b[i] << 1 | (i < 15 ? (b[i + 1] & 255) >> 7 : 0)); if (b[0] < 0) r[15] ^= (byte) 0x87; return r; }
    private static byte[] kdf(byte[] k, String label, String context) throws GeneralSecurityException, IOException { ByteArrayOutputStream b = new ByteArrayOutputStream(); b.write(new byte[]{0, 0, 0, 1}); b.write(label.getBytes("US-ASCII")); b.write(0); b.write(context.getBytes("US-ASCII")); b.write(new byte[]{0, 0, 0, (byte) 128}); return Arrays.copyOf(hmac("HmacSHA256", k, b.toByteArray()), 16); }
    /** AES-CCM as SMB 3.0 uses it: 11 byte nonce, 16 byte tag. */
    static byte[] ccm(byte[] k, byte[] non, byte[] aad, byte[] d, int o, int n, byte[] tag, boolean enc) throws GeneralSecurityException {
        SecretKeySpec key = new SecretKeySpec(k, "AES"); byte[] ctr = new byte[16]; ctr[0] = 3; System.arraycopy(non, 0, ctr, 1, 11); Cipher c = Cipher.getInstance("AES/CTR/NoPadding"); c.init(1, key, new IvParameterSpec(ctr)); byte[] in = new byte[16 + n]; System.arraycopy(d, o, in, 16, n); byte[] r = c.doFinal(in), plain = enc ? in : r;
        int a = (2 + aad.length + 15) / 16 * 16, p = (n + 15) / 16 * 16; byte[] x = new byte[16 + a + p]; x[0] = 0x7B; System.arraycopy(non, 0, x, 1, 11); x[12] = (byte) (n >> 24); x[13] = (byte) (n >> 16); x[14] = (byte) (n >> 8); x[15] = (byte) n; x[16] = (byte) (aad.length >> 8); x[17] = (byte) aad.length; System.arraycopy(aad, 0, x, 18, aad.length); System.arraycopy(plain, 16, x, 16 + a, n); Cipher m = Cipher.getInstance("AES/CBC/NoPadding"); m.init(1, key, new IvParameterSpec(new byte[16])); x = m.doFinal(x); for (int i = 0; i < 16; i++) tag[i] = (byte) (x[x.length - 16 + i] ^ r[i]); return Arrays.copyOfRange(r, 16, 16 + n);
    }
    private byte[] seal(byte[] m) throws GeneralSecurityException { byte[] t = new byte[52 + m.length]; t[0] = (byte) 0xFD; t[1] = 'S'; t[2] = 'M'; t[3] = 'B'; le(t, 20, nonce++, 8); le(t, 36, m.length, 4); le(t, 42, 1, 2); le(t, 44, session, 8); byte[] tag = new byte[16], e = ccm(outKey, Arrays.copyOfRange(t, 20, 31), Arrays.copyOfRange(t, 20, 52), m, 0, m.length, tag, true); System.arraycopy(tag, 0, t, 4, 16); System.arraycopy(e, 0, t, 52, e.length); return t; }
    private byte[] unseal(byte[] t) throws GeneralSecurityException, IOException { byte[] tag = new byte[16], p = ccm(inKey, Arrays.copyOfRange(t, 20, 31), Arrays.copyOfRange(t, 20, 52), t, 52, t.length - 52, tag, false); if (!MessageDigest.isEqual(tag, Arrays.copyOfRange(t, 4, 20))) throw new IOException(L.t("e_data")); return p; }
    private static byte[] hmac(String a, byte[] k, byte[] d) throws GeneralSecurityException { Mac m = Mac.getInstance(a); m.init(new SecretKeySpec(k, a)); return m.doFinal(d); }
    private static byte[] join(byte[] a, byte[] b) { byte[] r = Arrays.copyOf(a, a.length + b.length); System.arraycopy(b, 0, r, a.length, b.length); return r; }
    private static void put(ByteArrayOutputStream b, long v, int n) { for (int i = 0; i < n; i++) b.write((int) (v >> 8 * i)); } private static void le(byte[] b, int o, long v, int n) { for (int i = 0; i < n; i++) b[o + i] = (byte) (v >> 8 * i); } private static long le(byte[] b, int o, int n) { long v = 0; for (int i = n - 1; i >= 0; i--) v = v << 8 | b[o + i] & 255; return v; }
    private static void hex(ByteArrayOutputStream b, String s) { for (int i = 0; i < s.length(); i += 2) b.write(Integer.parseInt(s.substring(i, i + 2), 16)); }
    /** Needed for passwords; Android no longer offers it. */
    static byte[] md4(byte[] in) {
        int n = (in.length + 8) / 64 + 1; byte[] p = Arrays.copyOf(in, n * 64); p[in.length] = (byte) 0x80; le(p, n * 64 - 8, in.length * 8L, 8); int a = 0x67452301, b = 0xEFCDAB89, c = 0x98BADCFE, d = 0x10325476; int[] x = new int[16]; int[][] s = {{3, 7, 11, 19}, {3, 5, 9, 13}, {3, 9, 11, 15}}; int[] third = {0, 8, 4, 12, 2, 10, 6, 14, 1, 9, 5, 13, 3, 11, 7, 15};
        for (int q = 0; q < n; q++) { for (int i = 0; i < 16; i++) x[i] = (int) le(p, q * 64 + i * 4, 4); int aa = a, bb = b, cc = c, dd = d; for (int i = 0; i < 48; i++) { int r = i / 16, j = i % 16, f = r == 0 ? b & c | ~b & d : r == 1 ? b & c | b & d | c & d : b ^ c ^ d, k = r == 0 ? j : r == 1 ? j % 4 * 4 + j / 4 : third[j], t = Integer.rotateLeft(a + f + x[k] + (r == 0 ? 0 : r == 1 ? 0x5A827999 : 0x6ED9EBA1), s[r][j % 4]); a = d; d = c; c = b; b = t; } a += aa; b += bb; c += cc; d += dd; } byte[] o = new byte[16]; le(o, 0, a, 4); le(o, 4, b, 4); le(o, 8, c, 4); le(o, 12, d, 4); return o;
    }
}
