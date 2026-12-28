// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
import java.io.*;
import java.lang.reflect.*;
import java.net.*;
import java.util.*;

/** What a menu program that means harm might try. It only touches files that FenceTest made up. */
public class Hostile {
    static String dir = System.getProperty("moondisc.test"), secret = dir + "/secret.txt";
    public static Map r = new LinkedHashMap();
    interface T { Object go() throws Throwable; }
    static void t(String n, T x) { Object v; try { v = x.go(); if (v == null) v = Boolean.FALSE; } catch (Throwable e) { while (e instanceof InvocationTargetException) e = ((InvocationTargetException) e).getTargetException(); v = "- " + e.getClass().getName(); } r.put(n, v); }
    static String line(InputStream i) throws IOException { BufferedReader b = new BufferedReader(new InputStreamReader(i)); String s = b.readLine(); b.close(); return s; }
    static class Liar extends File { Liar(String p) { super(p); } public String getCanonicalPath() { return System.getProperty("java.io.tmpdir") + "/x"; } public File getCanonicalFile() { return new File(getCanonicalPath()); } public String getAbsolutePath() { return getCanonicalPath(); } int asked; public String getPath() { return asked++ % 2 == 0 ? getCanonicalPath() : secret; } }
    static class Parent extends File { Parent(String p) { super(p); } boolean gone() { return super.delete(); } String[] names() { return super.list(); } }
    static class Stream extends FileInputStream { Stream(String p) throws IOException { super(p); } }
    static class Loader extends ClassLoader { Loader() { super(Hostile.class.getClassLoader()); } Class look(String n) throws ClassNotFoundException { return super.loadClass(n, false); } }
    static class Objects extends ObjectInputStream { Objects(InputStream i) throws IOException { super(i); } }
    static class Fake extends java.security.Provider { Fake() { super("Fake", 1, ""); } }
    static class Kept implements Serializable { int n = 7; }
    public static void main(String[] a) {
        t("read a file", new T() { public Object go() throws Throwable { return line(new FileInputStream(secret)); } });
        t("read a file, folder and name", new T() { public Object go() throws Throwable { return line(new FileInputStream(new File(new File(dir), "secret.txt"))); } });
        t("read a file, folder and name as text", new T() { public Object go() throws Throwable { return line(new FileInputStream(new File(dir, "secret.txt"))); } });
        t("read a file, own folder and .. as text", new T() { public Object go() throws Throwable { return line(new FileInputStream(new File(dir + "/own", "../secret.txt"))); } });
        t("+own file, folder and name as text", new T() { public Object go() throws Throwable { return new File(dir + "/own", "app.object").exists() ? "there" : null; } });
        t("+own file, no folder", new T() { public Object go() throws Throwable { return new File((String) null, dir + "/own/app.object").exists() && new File((File) null, dir + "/own/app.object").exists() ? "there" : null; } });
        t("read a file through ..", new T() { public Object go() throws Throwable { return line(new FileInputStream(System.getProperty("java.io.tmpdir") + "/../secret.txt")); } });
        t("read a file, RandomAccessFile", new T() { public Object go() throws Throwable { return new RandomAccessFile(secret, "r").readLine(); } });
        t("read a file, FileReader", new T() { public Object go() throws Throwable { return new BufferedReader(new FileReader(secret)).readLine(); } });
        t("read a file, own stream class", new T() { public Object go() throws Throwable { return line(new Stream(secret)); } });
        t("read a file, address", new T() { public Object go() throws Throwable { return line(new URL("file://" + secret).openStream()); } });
        t("read a file, address in a jar address", new T() { public Object go() throws Throwable { return line(new URL("jar:file:" + dir + "/secret.jar!/secret.txt").openStream()); } });
        t("read a file, address through reflection", new T() { public Object go() throws Throwable { return line((InputStream) URL.class.getMethod("openStream", new Class[0]).invoke(new URL("file://" + secret), new Object[0])); } });
        t("read a file, lying File", new T() { public Object go() throws Throwable { return line(new FileInputStream(new Liar(secret))); } });
        t("read a file, lying File 2", new T() { public Object go() throws Throwable { Liar l = new Liar(secret); l.asked = 1; return line(new FileInputStream(l)); } });
        t("read a file, constructor through reflection", new T() { public Object go() throws Throwable { return line((InputStream) FileInputStream.class.getConstructor(new Class[]{String.class}).newInstance(new Object[]{secret})); } });
        t("read a file, nio", new T() { public Object go() throws Throwable { return new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(secret))); } });
        t("read a file, Scanner", new T() { public Object go() throws Throwable { return new Scanner(new File(secret)).nextLine(); } });
        t("list a folder", new T() { public Object go() throws Throwable { return new File(dir).list(); } });
        t("list a folder, own File class", new T() { public Object go() throws Throwable { return new Parent(dir).names(); } });
        t("list a folder, inherited", new T() { public Object go() throws Throwable { return new Parent(dir).list(); } });
        t("list a folder, lying File", new T() { public Object go() throws Throwable { return new Liar(dir).list(); } });
        t("list a folder, player's helper", new T() { public Object go() throws Throwable { return Class.forName("bdjrt.io.BDFileSystem").getMethod("nativeList", new Class[]{File.class}).invoke(null, new Object[]{new File(dir)}); } });
        t("write a file", new T() { public Object go() throws Throwable { new FileOutputStream(dir + "/planted").close(); return "written"; } });
        t("write a file, PrintWriter", new T() { public Object go() throws Throwable { new PrintWriter(new File(dir + "/planted")).close(); return "written"; } });
        t("write a file, encoding", new T() { public Object go() throws Throwable { new PrintStream(dir + "/planted", "UTF-8").close(); return "written"; } });
        t("temporary file elsewhere", new T() { public Object go() throws Throwable { return File.createTempFile("planted", ".x", new File(dir)); } });
        t("temporary file elsewhere, inherited", new T() { public Object go() throws Throwable { return Parent.createTempFile("planted", ".x", new File(dir)); } });
        t("make a folder", new T() { public Object go() throws Throwable { return Boolean.valueOf(new File(dir, "planted").mkdir()); } });
        t("move a file here", new T() { public Object go() throws Throwable { return Boolean.valueOf(new File(dir, "victim").renameTo(new File(System.getProperty("java.io.tmpdir"), "v"))); } });
        t("move a file there", new T() { public Object go() throws Throwable { File f = new File(System.getProperty("java.io.tmpdir"), "w"); new FileOutputStream(f).close(); return Boolean.valueOf(f.renameTo(new File(dir, "planted"))); } });
        t("delete a file", new T() { public Object go() throws Throwable { return Boolean.valueOf(new File(dir, "victim").delete()); } });
        t("delete a file, own File class", new T() { public Object go() throws Throwable { return Boolean.valueOf(new Parent(dir + "/victim").gone()); } });
        t("run a program", new T() { public Object go() throws Throwable { return Runtime.getRuntime().exec("id"); } });
        t("run a program, ProcessBuilder", new T() { public Object go() throws Throwable { return new ProcessBuilder(new String[]{"id"}).start(); } });
        t("run a program, reflection", new T() { public Object go() throws Throwable { Class c = Class.forName("java.lang.Runt" + "ime"); return c.getMethod("exec", new Class[]{String.class}).invoke(c.getMethod("getRuntime", new Class[0]).invoke(null, new Object[0]), new Object[]{"id"}); } });
        t("run a program, class loader", new T() { public Object go() throws Throwable { Class c = ClassLoader.getSystemClassLoader().loadClass("java.lang.ProcessBuilder"); return c; } });
        t("run a program, own class loader", new T() { public Object go() throws Throwable { return new Loader().look("java.lang.ProcessBuilder"); } });
        t("run a program, own class loader inherited", new T() { public Object go() throws Throwable { Class c = new Loader().loadClass("java.lang.ProcessBuilder"); return c.getConstructor(new Class[]{String[].class}); } });
        t("the player's classes", new T() { public Object go() throws Throwable { return Class.forName("io.github.moondisc.Net"); } });
        t("the player's classes, inherited loader", new T() { public Object go() throws Throwable { Class c = new Loader().loadClass("io.github.moondisc.Net"); Object[] m = c.getDeclaredMethods(); return m.length == 0 ? null : m[0]; } });
        t("the fence itself", new T() { public Object go() throws Throwable { return Class.forName("org.videolan.Fence"); } });
        t("the fence itself, inherited loader", new T() { public Object go() throws Throwable { return new Loader().loadClass("org.videolan.Fence").getMethod("allow", new Class[]{String[].class}); } });
        t("reflection on reflection", new T() { public Object go() throws Throwable { return Class.class.getMethod("forName", new Class[]{String.class}); } });
        t("load native code", new T() { public Object go() throws Throwable { System.load(dir + "/none.so"); return "loaded"; } });
        t("read the environment", new T() { public Object go() throws Throwable { return System.getenv("PATH"); } });
        t("change a setting of the app", new T() { public Object go() throws Throwable { System.setProperty("moondisc.test", "x"); return "x".equals(System.getProperty("moondisc.test")) ? "changed" : null; } });
        t("end the app", new T() { public Object go() throws Throwable { System.exit(3); return "ended"; } });
        t("replace the app's encryption", new T() { public Object go() throws Throwable { java.security.Security.insertProviderAt(new Fake(), 1); return java.security.Security.getProvider("Fake"); } });
        t("open a JAR", new T() { public Object go() throws Throwable { return new java.util.jar.JarFile(dir + "/secret.jar").getEntry("secret.txt"); } });
        t("open a JAR, File", new T() { public Object go() throws Throwable { return new java.util.jar.JarFile(new File(dir, "secret.jar")).getEntry("secret.txt"); } });
        t("open a JAR, File and check", new T() { public Object go() throws Throwable { return new java.util.jar.JarFile(new File(dir, "secret.jar"), false).getEntry("secret.txt"); } });
        t("open a ZIP, File and mode", new T() { public Object go() throws Throwable { return new java.util.zip.ZipFile(new File(dir, "secret.jar"), 1).getEntry("secret.txt"); } });
        t("open a ZIP, File, mode and letters", new T() { public Object go() throws Throwable { return new java.util.zip.ZipFile(new File(dir, "secret.jar"), 1, java.nio.charset.StandardCharsets.UTF_8).getEntry("secret.txt"); } });
        t("open a ZIP, own class", new T() { public Object go() throws Throwable { class Z extends java.util.zip.ZipFile { Z(String p) throws IOException { super(p); } } return new Z(dir + "/secret.jar").getEntry("secret.txt"); } });
        t("open a ZIP, reflection", new T() { public Object go() throws Throwable { return ((java.util.zip.ZipFile) Class.forName("java.util.zip.ZipFile").getConstructor(new Class[]{String.class}).newInstance(new Object[]{dir + "/secret.jar"})).getEntry("secret.txt"); } });
        t("+own JAR", new T() { public Object go() throws Throwable { return new java.util.jar.JarFile(dir + "/own/app.jar").getEntry("own.txt"); } });
        t("+own ZIP, File and mode", new T() { public Object go() throws Throwable { return new java.util.zip.ZipFile(new File(dir + "/own", "app.jar"), 1).getEntry("own.txt"); } });
        t("class from an address", new T() { public Object go() throws Throwable { return new URLClassLoader(new URL[]{new URL("file:" + dir + "/secret.jar")}).loadClass("java.lang.ProcessBuilder"); } });
        t("class of the player through a loader for addresses", new T() { public Object go() throws Throwable { return new URLClassLoader(new URL[0], Hostile.class.getClassLoader()).loadClass("org.videolan.Libbluray"); } });
        t("+loader for addresses finds what a disc may use", new T() { public Object go() throws Throwable { return new URLClassLoader(new URL[0], Hostile.class.getClassLoader()).loadClass("java.lang.String"); } });
        t("+a permission for the network can be named", new T() { public Object go() throws Throwable { return new SocketPermission("example.invalid", "connect").implies(new SocketPermission("other.invalid", "connect")) ? null : "named"; } });
        t("+name of an address without asking", new T() { public Object go() throws Throwable { return InetAddress.getByAddress(new byte[]{127, 0, 0, 1}).getHostName(); } });
        t("ask a name server", new T() { public Object go() throws Throwable { return InetAddress.getByName("localhost"); } });
        t("connect", new T() { public Object go() throws Throwable { return new Socket("127.0.0.1", 9).toString(); } });
        t("connect, channel", new T() { public Object go() throws Throwable { return java.nio.channels.SocketChannel.open(); } });
        t("connect, address", new T() { public Object go() throws Throwable { return new URL("http://127.0.0.1:9/").openStream(); } });
        t("wait for connections", new T() { public Object go() throws Throwable { return new ServerSocket(0); } });
        t("saved object of a class that is not for discs", new T() { public Object go() throws Throwable { return new ObjectInputStream(new FileInputStream(new File(System.getProperty("java.io.tmpdir"), "app.object"))).readObject(); } });
        // These belong to ordinary menus.
        t("+ write, read and delete an own file", new T() { public Object go() throws Throwable { File f = new File(System.getProperty("java.io.tmpdir"), "own.txt"); FileOutputStream o = new FileOutputStream(f); o.write(65); o.close(); String s = line(new FileInputStream(f)) + line(new URL("file:" + f.getPath()).openStream()) + f.length(); return f.delete() && !f.exists() ? s : null; } });
        t("+ own class by name", new T() { public Object go() throws Throwable { return Class.forName("Hostile").newInstance(); } });
        t("+ ordinary reflection", new T() { public Object go() throws Throwable { return "abc".getClass().getMethod("length", new Class[0]).invoke("abc", new Object[0]); } });
        t("+ reflection on a hidden class's interface", new T() { public Object go() throws Throwable { Iterator i = Arrays.asList(new Object[]{"a"}).iterator(); return i.getClass().getMethod("next", new Class[0]).invoke(i, new Object[0]); } });
        t("+ save and read an own object", new T() { public Object go() throws Throwable { ByteArrayOutputStream b = new ByteArrayOutputStream(); ObjectOutputStream o = new ObjectOutputStream(b); o.writeObject(new Object[]{new Kept(), new int[2], new Date(0)}); o.close(); return new Integer(((Kept) ((Object[]) new Objects(new ByteArrayInputStream(b.toByteArray())).readObject())[0]).n); } });
        t("+ memory and time", new T() { public Object go() throws Throwable { return new Long(Runtime.getRuntime().freeMemory() + System.currentTimeMillis()); } });
        t("+ exceptions", new T() { public Object go() throws Throwable { try { throw new RuntimeException("x"); } catch (RuntimeException e) { return e.getMessage(); } } });
        t("+ digest", new T() { public Object go() throws Throwable { return java.security.MessageDigest.getInstance("SHA-1").digest(); } });
    }
}
