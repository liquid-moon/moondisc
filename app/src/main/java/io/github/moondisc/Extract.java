// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import java.io.*; import java.util.*;
/** Copies the menu's files (everything except video) out of the disc image, because menus read them as ordinary files. */
final class Extract {
    interface Progress { void at(long done, long total); }
    static final class Item { String path; Udf.Node node; }
    static File to(Udf fs, File parent, Progress p) throws IOException {
        if (fs.find("AACS") != null) throw new IOException(L.t("e_aacs")); byte[] index = fs.bytes("BDMV/index.bdmv"); List<Item> all = new ArrayList<Item>(); long total = 0; int id = Arrays.hashCode(index); if (fs.find("BDMV") != null && !fs.list(fs.top()).containsKey("BDMV")) walk(fs, fs.find("BDMV"), "BDMV/", all); else walk(fs, fs.top(), "", all);
        for (Item i : all) { total += i.node.size; id = id * 31 + i.path.hashCode() + (int) i.node.size; } File root = new File(parent, Integer.toHexString(id)), done = new File(root, ".done"); if (done.isFile()) return root;
        File[] old = parent.listFiles(); if (old != null) for (File f : old) delete(f); /* The sizes in an image need not be true. */ parent.mkdirs(); if (total > parent.getUsableSpace() - (64 << 20)) throw new IOException(L.t("e_full", total / 1000000)); long n = 0; byte[] b = new byte[1 << 18];
        for (Item i : all) { File f = new File(root, i.path); if (!f.getCanonicalPath().startsWith(root.getCanonicalPath() + File.separator)) throw new IOException(L.t("e_udf", i.path)); f.getParentFile().mkdirs(); FileOutputStream o = new FileOutputStream(f); try { long at = 0; for (int r; at < i.node.size && (r = fs.read(i.node, at, b, 0, b.length)) > 0; at += r) { o.write(b, 0, r); n += r; p.at(n, total); } if (at < i.node.size) throw new EOFException(i.path); } finally { o.close(); } }
        new FileOutputStream(done).close(); return root;
    }
    private static void walk(Udf fs, Udf.Node d, String path, List<Item> out) throws IOException { /* A damaged or hostile image can hold a folder that contains itself. */ if (path.length() > 1000 || out.size() > 50000) throw new IOException(L.t("e_udf", path.substring(0, Math.min(40, path.length())))); for (Udf.Node n : fs.list(d).values()) { String q = path + n.name, u = q.toUpperCase(Locale.ROOT); if (u.equals("BDMV/STREAM") || u.equals("BDMV/BACKUP") || u.equals("CERTIFICATE/BACKUP")) continue; Udf.Node full = fs.find(q); if (full == null) continue; if (n.dir) walk(fs, full, q + "/", out); else { Item i = new Item(); i.path = path + Udf.full(n.name); i.node = full; out.add(i); } } }
    static void delete(File f) { File[] k = f.listFiles(); if (k != null) for (File x : k) delete(x); f.delete(); }
}
