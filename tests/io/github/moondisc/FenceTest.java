// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.videolan.Fence;

/** Runs tests/disc/Hostile.java the way a menu program from a disc runs. args: folder with its class files */
public class FenceTest {
    static class Private implements Serializable { }
    public static void main(String[] a) throws Exception {
        PrintStream out = System.out; // the Java part of the player puts its log in this place
        final File dir = Files.createTempDirectory("fence").toFile().getCanonicalFile(), own = new File(dir, "own"); own.mkdir();
        Files.write(new File(dir, "secret.txt").toPath(), "secret".getBytes()); Files.write(new File(dir, "victim").toPath(), "x".getBytes());
        ZipOutputStream j = new ZipOutputStream(new FileOutputStream(new File(dir, "secret.jar"))); j.putNextEntry(new ZipEntry("secret.txt")); j.write("secret".getBytes()); j.close();
        j = new ZipOutputStream(new FileOutputStream(new File(own, "app.jar"))); j.putNextEntry(new ZipEntry("own.txt")); j.write(1); j.close();
        ObjectOutputStream so = new ObjectOutputStream(new FileOutputStream(new File(own, "app.object"))); so.writeObject(new Private()); so.close();
        System.setProperty("moondisc.test", dir.getPath()); Fence.allow(new String[]{own.getPath()});

        ByteArrayOutputStream b = new ByteArrayOutputStream(); ZipOutputStream z = new ZipOutputStream(b);
        for (File f : new File(a[0]).listFiles()) { z.putNextEntry(new ZipEntry(f.getName())); z.write(Files.readAllBytes(f.toPath())); z.closeEntry(); }
        for (String n : new String[]{"classes2.dex", "sub/CLASSES.DEX", "lib/x.so", "picture.png"}) { z.putNextEntry(new ZipEntry(n)); z.write(1); z.closeEntry(); } z.close();
        Converter c = new Converter(); c.add(new ByteArrayInputStream(b.toByteArray())); final Map<String, byte[]> m = c.rewrite();
        ByteArrayOutputStream o = new ByteArrayOutputStream(); c.writeTo(o); List<String> names = new ArrayList<String>(); ZipInputStream i = new ZipInputStream(new ByteArrayInputStream(o.toByteArray())); for (ZipEntry e; (e = i.getNextEntry()) != null; ) names.add(e.getName());
        int bad = 0; boolean ok = names.toString().equals("[classes.dex, picture.png]"); if (!ok) bad++; out.println((ok ? "ok   " : "FAIL ") + "converted JAR holds " + names);

        ClassLoader l = new ClassLoader(FenceTest.class.getClassLoader()) { protected Class<?> findClass(String n) throws ClassNotFoundException { byte[] x = m.get(n.replace('.', '/') + ".class"); if (x == null) throw new ClassNotFoundException(n); return defineClass(n, x, 0, x.length); } };
        Class<?> k = l.loadClass("Hostile"); k.getMethod("main", String[].class).invoke(null, (Object) new String[0]);
        for (Map.Entry<?, ?> e : ((Map<?, ?>) k.getField("r").get(null)).entrySet()) {
            String n = (String) e.getKey(); Object v = e.getValue(); boolean stopped = Boolean.FALSE.equals(v) || String.valueOf(v).startsWith("- "); ok = n.startsWith("+") != stopped; if (!ok) bad++;
            out.println((ok ? "ok   " : "FAIL ") + n + " -> " + (Boolean.FALSE.equals(v) ? "nothing" : v));
        }
        List<String> left = new ArrayList<String>(Arrays.asList(dir.list())); Collections.sort(left); ok = left.toString().equals("[own, secret.jar, secret.txt, victim]"); if (!ok) bad++; out.println((ok ? "ok   " : "FAIL ") + "afterwards " + left);
        // Addresses never ask for a host.
        for (String u : new String[]{"file://leak.invalid/x", "file:/x"}) { long t = System.nanoTime(); new java.net.URL(null, u, Fence.files()).hashCode(); new java.net.URL(null, u, Fence.nothing()).hashCode(); if (System.nanoTime() - t > 500000000L) { bad++; out.println("FAIL " + u + " was looked up"); } }
        out.println("failed: " + bad); System.exit(bad > 0 ? 1 : 0);
    }
}
