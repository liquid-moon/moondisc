// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import java.io.*;
import java.lang.ref.SoftReference;
import java.util.*;

/** A disc copied into a folder, on this device or on a network drive: the folder that holds BDMV or VIDEO_TS. */
abstract class Folder extends Udf {
    static final class Entry { final String name; final boolean dir; final long size; Entry(String n, boolean d, long s) { name = n; dir = d; size = s; } }
    private static final int SMALL = 4 << 20, OPEN = 6;
    private static final class Item extends Node { final String path; SoftReference<byte[]> all; Item(String n, boolean d, String path, long size) { super(n, d); this.path = path; this.size = size; } }

    private final Item top = new Item("", true, "", 0);
    private final Map<Node, Map<String, Node>> known = new IdentityHashMap<Node, Map<String, Node>>();
    private final LinkedHashMap<String, Disk> open = new LinkedHashMap<String, Disk>(8, .75f, true);

    Folder(String name) { super(name); }
    abstract List<Entry> entries(String path) throws IOException;
    abstract Disk file(String path) throws IOException;
    /** A small file in one go. */
    abstract byte[] whole(String path, int size) throws IOException;

    @Override Node top() { return top; }
    @Override protected void ready(Node n) { }
    @Override synchronized Map<String, Node> list(Node d) throws IOException {
        Map<String, Node> m = known.get(d);
        if (m != null) return m;
        m = new TreeMap<String, Node>();
        String at = ((Item) d).path;
        for (Entry e : entries(at)) m.put(e.name.toUpperCase(Locale.ROOT), new Item(e.name, e.dir, at.length() == 0 ? e.name : at + "/" + e.name, e.size));
        known.put(d, m);
        return m;
    }
    private Disk disk(String path) throws IOException {
        synchronized (open) {
            Disk d = open.get(path);
            if (d != null) return d;
            open.put(path, d = file(path));
            if (open.size() > OPEN) { Iterator<Disk> i = open.values().iterator(); Disk old = i.next(); i.remove(); old.close(); }
            return d;
        }
    }
    @Override int read(Node f, long at, byte[] b, int o, int n) throws IOException {
        if (at >= f.size) return -1;
        n = (int) Math.min(n, f.size - at);
        Item i = (Item) f;
        if (f.size <= SMALL) {
            byte[] a; synchronized (i) { a = i.all == null ? null : i.all.get(); if (a == null) i.all = new SoftReference<byte[]>(a = whole(i.path, (int) f.size)); }
            System.arraycopy(a, (int) at, b, o, n);
        } else disk(i.path).read(at, b, o, n);
        return n;
    }
    @Override void peek(Node f, long at, byte[] b) throws IOException { if (f.size <= SMALL || at + b.length > f.size) read(f, at, b, 0, b.length); else disk(((Item) f).path).peek(at, b); }
    @Override public void close() throws IOException { synchronized (open) { for (Disk d : open.values()) d.close(); open.clear(); } }

    static final class Local extends Folder {
        private final File dir;
        Local(File d) { super(d.getName()); dir = d; }
        List<Entry> entries(String p) throws IOException { File[] f = new File(dir, p).listFiles(); if (f == null) throw new FileNotFoundException(p); List<Entry> l = new ArrayList<Entry>(); for (File x : f) l.add(new Entry(x.getName(), x.isDirectory(), x.length())); return l; }
        Disk file(String p) throws IOException { FileInputStream i = new FileInputStream(new File(dir, p)); return new Disk.Local(i.getChannel(), 0, i); }
        byte[] whole(String p, int size) throws IOException { byte[] b = new byte[size]; DataInputStream i = new DataInputStream(new FileInputStream(new File(dir, p))); try { i.readFully(b); } finally { i.close(); } return b; }
    }

    /** A folder chosen in the system's own window. Its files have no paths, only names given by whoever keeps them. */
    static final class Tree extends Folder {
        private final ContentResolver at; private final Uri tree; private final Map<String, String> ids = new HashMap<String, String>();
        Tree(ContentResolver at, Uri tree) { super(name(at, tree)); this.at = at; this.tree = tree; }
        private static String name(ContentResolver at, Uri tree) {
            try { Cursor c = at.query(DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree)), new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null);
                if (c != null) try { if (c.moveToFirst() && c.getString(0) != null) return c.getString(0); } finally { c.close(); } } catch (RuntimeException ignored) { }
            return "";
        }
        private synchronized String id(String p) throws IOException { if (p.length() == 0) return DocumentsContract.getTreeDocumentId(tree); String s = ids.get(p); if (s == null) throw new FileNotFoundException(p); return s; }
        synchronized List<Entry> entries(String p) throws IOException {
            List<Entry> l = new ArrayList<Entry>(); Cursor c; boolean bluray = false, dvd = false; Map<String, String> found = new HashMap<String, String>();
            try { c = at.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, id(p)), new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_SIZE}, null, null, null); } catch (RuntimeException e) { throw new IOException(L.t("cannot_open"), e); }
            if (c == null) throw new IOException(L.t("cannot_open"));
            try { while (c.moveToNext()) { String n = c.getString(1); if (n == null) continue; l.add(new Entry(n, DocumentsContract.Document.MIME_TYPE_DIR.equals(c.getString(2)), c.getLong(3))); found.put(n, c.getString(0)); bluray |= n.equalsIgnoreCase("index.bdmv"); dvd |= n.equalsIgnoreCase("VIDEO_TS.IFO"); } } finally { c.close(); }
            if (p.length() == 0 && (bluray || dvd)) { /* the folder inside was chosen, not the one around it */ String n = bluray ? "BDMV" : "VIDEO_TS"; ids.put(n, id("")); return Collections.singletonList(new Entry(n, true, 0)); }
            for (Map.Entry<String, String> e : found.entrySet()) ids.put(p.length() == 0 ? e.getKey() : p + "/" + e.getKey(), e.getValue());
            return l;
        }
        private ParcelFileDescriptor get(String p) throws IOException { try { ParcelFileDescriptor f = at.openFileDescriptor(DocumentsContract.buildDocumentUriUsingTree(tree, id(p)), "r"); if (f != null) return f; } catch (RuntimeException e) { throw new IOException(L.t("cannot_open"), e); } throw new IOException(L.t("cannot_open")); }
        Disk file(String p) throws IOException { ParcelFileDescriptor f = get(p); return new Disk.Local(new FileInputStream(f.getFileDescriptor()).getChannel(), 0, f); }
        byte[] whole(String p, int size) throws IOException { byte[] b = new byte[size]; DataInputStream i = new DataInputStream(new ParcelFileDescriptor.AutoCloseInputStream(get(p))); try { i.readFully(b); } finally { i.close(); } return b; }
    }

    /** One connection for the lists and small files, and one for each large file in use. */
    static final class Remote extends Folder {
        private final Disk.Remote.Connector to; private final String share, dir; private Smb link;
        Remote(Disk.Remote.Connector to, String share, String dir) { super(dir.substring(dir.lastIndexOf('\\') + 1)); this.to = to; this.share = share; this.dir = dir; }
        private String at(String p) { p = p.replace('/', '\\'); return dir.length() == 0 ? p : p.length() == 0 ? dir : dir + "\\" + p; }
        private synchronized Smb link() throws IOException { if (link == null || !link.alive()) { if (link != null) link.close(); link = to.open(); } return link; }
        /** Small things are asked for again as a whole. */
        private abstract class Try<T> { abstract T go() throws IOException; T run() throws IOException { long since = System.nanoTime(); for (int n = 0; ; n++) try { T t = go(); to.fine(); return t; } catch (EOFException e) { throw e; } catch (IOException e) { synchronized (Remote.this) { if (link != null) link.close(); } to.again(e, n, since); } } }
        List<Entry> entries(final String p) throws IOException { return new Try<List<Entry>>() { List<Entry> go() throws IOException { return entries0(p); } }.run(); }
        byte[] whole(final String p, final int size) throws IOException { return new Try<byte[]>() { byte[] go() throws IOException { return whole0(p, size); } }.run(); }
        private synchronized List<Entry> entries0(String p) throws IOException { List<Entry> l = new ArrayList<Entry>(); for (Smb.Entry e : link().list(link().tree(share), at(p))) l.add(new Entry(e.name, e.dir, e.size)); return l; }
        Disk file(String p) throws IOException { return new Disk.Remote(to, share, at(p)); }
        private synchronized byte[] whole0(String p, int size) throws IOException {
            byte[] b = new byte[size]; Smb s = link(); Smb.Handle h = s.open(s.tree(share), at(p), false);
            try { for (int done = 0; done < size; ) { byte[] m = s.read(h, done, Math.min(s.readSize(), size - done)).get(); int[] d = Smb.data(m); if (d[1] <= 0) throw new EOFException(L.t("e_cut")); System.arraycopy(m, d[0], b, done, d[1]); done += d[1]; } } finally { s.close(h); }
            return b;
        }
        @Override public void close() throws IOException { super.close(); synchronized (this) { if (link != null) link.close(); link = null; } }
    }
}
