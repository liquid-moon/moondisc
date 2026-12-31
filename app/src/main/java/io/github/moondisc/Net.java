// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import java.io.IOException; import java.util.*; import java.util.concurrent.*;
/** Browsing network drives: which are known, and what is in the folder being looked at. Lists on its own thread. */
final class Net {
    /** root: where browsing starts, "share" or "share\\folder"; empty for the list of shares. */
    static final class Server { final String host, root, user, pass; Server(String h, String r, String u, String p) { host = h; root = r; user = u; pass = p; } String label() { return root.length() == 0 ? host : host + "\\" + root; } }
    interface Back { void changed(); void save(List<Server> l); }
    private final Back back; private final List<Server> servers; private final ExecutorService work = Executors.newSingleThreadExecutor(new ThreadFactory() { public Thread newThread(Runnable r) { Thread t = new Thread(r, "net-list"); t.setDaemon(true); return t; } });
    private Server at; private String share, path = ""; private List<Smb.Entry> list = new ArrayList<Smb.Entry>(); private boolean busy; private String error; private int turn; private Smb link; private Server linked;
    Net(Back b, List<Server> l) { back = b; servers = new ArrayList<Server>(); for (Server s : l) { String h = clean(s.host); if (h.length() > 0 && find(h) == null) servers.add(h.equals(s.host) ? s : new Server(h, s.root, s.user, s.pass)); } }
    synchronized List<Server> servers() { return new ArrayList<Server>(servers); } synchronized Server at() { return at; } synchronized String share() { return share; } synchronized List<Smb.Entry> list() { return list; } synchronized boolean busy() { return busy; } synchronized String error() { return error; } /** The folder being looked at is itself a disc. */ synchronized boolean isDisc() { return isDisc && !busy; } synchronized String path() { return path; } private boolean isDisc;
    synchronized Server find(String host) { for (Server s : servers) if (s.host.equalsIgnoreCase(host)) return s; return null; }
    synchronized String title() { return at == null ? L.t("network_title") : share == null ? at.host : path.length() == 0 ? share : path.substring(path.lastIndexOf('\\') + 1); }
    synchronized String file(Smb.Entry e) { return path.length() == 0 ? e.name : path + "\\" + e.name; }
    static Smb connect(Server s) throws IOException { String h = s.host; int port = 445, i = h.lastIndexOf(':'); if (i > 0 && h.indexOf(':') == i) try { port = Integer.parseInt(h.substring(i + 1)); h = h.substring(0, i); } catch (NumberFormatException ignored) { } return new Smb(h, port, s.user, s.pass); }
    /** Accepts what people paste: \\\\host\\share, smb://host/share, host. */
    static String clean(String h) { h = java.text.Normalizer.normalize(h, java.text.Normalizer.Form.NFKC).replace('\\', '/').replace('。', '.').replaceAll("\\s", "").replaceFirst("(?i)^(smb|cifs|ftp|https?|file):", "").replaceFirst("^[^\\p{L}\\p{N}\\[]+", ""); int i = h.indexOf('/'); if (i >= 0) h = h.substring(0, i); i = h.lastIndexOf('@'); if (i >= 0) h = h.substring(i + 1); return h.replaceFirst("[.:]+$", ""); }
    /** The folder in the same text: nas\\Films\\New gives Films\\New. */
    static String root(String h) { h = h.trim().replace('\\', '/').replace('＼', '/').replace('／', '/').replace('：', ':').replaceFirst("(?i)^(smb|cifs|ftp|https?|file):", "").replaceFirst("^[\\s/:]+", ""); int i = h.indexOf('/'); if (i < 0) return ""; StringBuilder b = new StringBuilder(); for (String x : h.substring(i).split("/")) { x = x.trim(); if (x.length() > 0 && !x.equals(".") && !x.equals("..")) b.append(b.length() > 0 ? "\\" : "").append(x); } return b.toString(); }
    interface Found { void host(String h); void done(); }
    /** Looks for file sharing on this home network: every address next to ours, port 445. Stops when *stop is set. */
    static void search(final Found f, final boolean[] stop) { new Thread("net-search") { public void run() { ExecutorService p = Executors.newFixedThreadPool(48); try { Set<String> seen = new HashSet<String>(); for (java.net.NetworkInterface n : Collections.list(java.net.NetworkInterface.getNetworkInterfaces())) { if (!n.isUp() || n.isLoopback()) continue; for (java.net.InetAddress a : Collections.list(n.getInetAddresses())) { if (!(a instanceof java.net.Inet4Address) || !a.isSiteLocalAddress()) continue; final byte[] me = a.getAddress(); for (int i = 1; i < 255; i++) { if (i == (me[3] & 255)) continue; final byte[] b = me.clone(); b[3] = (byte) i; final java.net.InetAddress to = java.net.InetAddress.getByAddress(b); if (!seen.add(to.getHostAddress())) continue; p.execute(new Runnable() { public void run() { if (stop[0]) return; try { java.nio.channels.SocketChannel c = java.nio.channels.SocketChannel.open(); try { c.socket().connect(new java.net.InetSocketAddress(to, 445), 700); if (!stop[0]) f.host(to.getHostAddress()); } finally { c.close(); } } catch (IOException ignored) { } } }); } } } } catch (IOException ignored) { } p.shutdown(); try { p.awaitTermination(15, TimeUnit.SECONDS); } catch (InterruptedException ignored) { } if (!stop[0]) f.done(); } }.start(); }
    private void start(Server s) { at = s; int i = s.root.indexOf('\\'); share = s.root.length() == 0 ? null : i < 0 ? s.root : s.root.substring(0, i); path = i < 0 ? "" : s.root.substring(i + 1); }
    /** Whether this is the place the drive opens at; one step up from here is the list of drives. */
    synchronized boolean start() { return at != null && at.root.equals(share == null ? "" : path.length() == 0 ? share : share + "\\" + path); }
    void add(Server s) { synchronized (this) { Server old = find(s.host); if (old != null) servers.remove(old); servers.add(0, s); start(s); } back.save(servers()); load(); }
    void remove() { synchronized (this) { if (at == null) return; servers.remove(at); at = null; share = null; path = ""; error = null; busy = false; turn++; list = new ArrayList<Smb.Entry>(); } back.save(servers()); back.changed(); }
    void enter(Server s) { synchronized (this) { start(s); } load(); }
    void enter(Smb.Entry e) { synchronized (this) { if (share == null) share = e.name; else path = file(e); } load(); }
    /** False when already at the list of drives. */
    boolean up() { synchronized (this) { if (at == null) return false; if (share == null || start()) { at = null; share = null; path = ""; turn++; busy = false; error = null; list = new ArrayList<Smb.Entry>(); } else if (path.length() == 0) share = null; else { int i = path.lastIndexOf('\\'); path = i < 0 ? "" : path.substring(0, i); } if (at == null) { back.changed(); return true; } } load(); return true; }
    /** Lets go of the connection that lists folders. Many routers allow only a handful at once, for all devices together: a film must not need two of them. Waits a moment for it, so that the place is free when the disc is opened. */
    void rest() { final CountDownLatch gone = new CountDownLatch(1); work.execute(new Runnable() { public void run() { if (link != null) link.close(); link = null; gone.countDown(); } }); try { gone.await(500, TimeUnit.MILLISECONDS); } catch (InterruptedException ignored) { } }
    void load() {
        final int id; final Server s; final String sh, p; synchronized (this) { id = ++turn; s = at; sh = share; p = path; busy = true; error = null; list = new ArrayList<Smb.Entry>(); } back.changed();
        work.execute(new Runnable() { public void run() {
            synchronized (Net.this) { if (id != turn) return; } List<Smb.Entry> l = new ArrayList<Smb.Entry>(); String bad = null; boolean disc = false; for (int go = 0; go < 2; go++) try {
                bad = null; disc = false; l.clear(); if (link == null || !link.alive() || linked != s) { if (link != null) link.close(); link = null; link = connect(s); linked = s; }
                if (sh == null) for (String n : link.shares()) { Smb.Entry e = new Smb.Entry(); e.name = n; e.dir = true; l.add(e); } else { for (Smb.Entry e : link.list(link.tree(sh), p)) { if (e.dir && (e.name.equalsIgnoreCase("BDMV") || e.name.equalsIgnoreCase("VIDEO_TS") || e.name.equalsIgnoreCase("AVCHD"))) disc = true; if (e.dir || Raw.image(e.name, e.size)) l.add(e); } Collections.sort(l, new Comparator<Smb.Entry>() { public int compare(Smb.Entry a, Smb.Entry b) { return a.dir != b.dir ? a.dir ? -1 : 1 : a.name.compareToIgnoreCase(b.name); } }); } break;
            } catch (IOException e) { bad = e.getMessage() == null ? e.toString() : e.getMessage(); boolean again = go == 0 && link != null && !link.alive() && linked == s; if (!again) break; }
            synchronized (Net.this) { if (id != turn) return; list = l; isDisc = disc; error = bad; busy = false; } back.changed();
        } });
    }
}
