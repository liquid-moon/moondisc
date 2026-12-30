// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package org.videolan;

import java.io.*;
import java.lang.reflect.*;
import java.net.*;
import java.util.*;

/**
 * What programs from a disc may do. They run inside the app, so they could otherwise use everything the app may use.
 * The converter lets them name only the classes a disc player offers, and sends every call that opens a file,
 * finds a class, uses reflection or asks for an address through here.
 */
public final class Fence {
    private Fence() { }
    /** Below something that is no folder, so nothing can ever be there. */ private static final File NOWHERE = new File("/dev/null/blocked");
    private static volatile String[] own = {}, code = {};
    private static volatile String temp = "/dev/null/blocked";

    /** Folders the programs may use; the first is for temporary files. */
    public static void allow(String[] folders) throws IOException { String[] s = new String[folders.length]; for (int i = 0; i < s.length; i++) s[i] = new File(folders[i]).getCanonicalPath(); own = s; if (s.length > 0) { temp = s[0]; new File(temp).mkdirs(); } }
    /** Folders with converted programs, which may be read as resources. */
    public static void readable(String[] folders) throws IOException { String[] s = new String[folders.length]; for (int i = 0; i < s.length; i++) s[i] = new File(folders[i]).getCanonicalPath(); code = s; }

    // ---- classes
    private static final String[] YES = {"java/lang/", "java/io/", "java/util/", "java/text/", "java/math/", "java/net/", "java/nio/", "java/security/", "java/beans/Property", "javax/media/", "javax/tv/", "javax/microedition/", "javax/crypto/", "javax/security/",
        "org/bluray/", "org/blurayx/", "org/havi/", "org/dvb/", "org/davic/", "com/aacsla/", "bdjrt/awt/", "bdjrt/lang/", "bdjrt/net/", "bdjrt/rmi/"};
/** Exceptions to it: whole packages (ending with /), beginnings of names (ending with *) and single classes. */
    private static final String[] NO = {"java/lang/Runtime", "java/lang/Process*", "java/lang/Compiler", "java/lang/invoke/", "java/lang/instrument/", "java/lang/management/", "java/lang/Module*", "java/lang/StackWalker",
        "java/util/prefs/", "java/util/logging/", "java/util/ServiceLoader*", "java/util/jar/Pack200*", "java/util/Scanner", "java/util/Formatter", "java/net/URLClassLoader", "java/net/NetworkInterface", "java/net/InetSocketAddress", "java/net/InterfaceAddress*", "java/net/Proxy*", "java/net/http/",
        "java/net/SocketImpl*", "java/net/DatagramSocketImpl*", "java/net/URLStreamHandler*", "java/net/ContentHandler*", "java/net/Authenticator*", "java/net/CookieHandler*", "java/net/ResponseCache*", "java/nio/file/", "java/nio/channels/spi/", "java/nio/channels/SocketChannel", "java/nio/channels/ServerSocketChannel", "java/nio/channels/DatagramChannel", "java/nio/channels/MulticastChannel", "java/nio/channels/NetworkChannel", "java/nio/channels/Asynchronous*", "java/security/KeyStore*", "java/security/Security$*", "java/security/Provider$*", "java/security/CodeSource", "java/net/SocketPermission", "java/util/spi/", "java/io/FileDescriptor"};
    /** Whether a class of the system may be named by a disc. Slashes in the name. */
    public static boolean type(String n) {
        while (n.startsWith("[")) n = n.substring(1);
        for (String s : NO) if (s.endsWith("/") ? n.startsWith(s) : s.endsWith("*") ? n.startsWith(s.substring(0, s.length() - 1)) : n.equals(s) || n.startsWith(s + "$")) return false;
        for (String s : YES) if (n.startsWith(s)) return true;
        return false;
    }
    private static boolean disc(Class c) { while (c.isArray()) c = c.getComponentType(); ClassLoader l = c.getClassLoader(); return l != null && l != Fence.class.getClassLoader() && l != Object.class.getClassLoader() && l != ClassLoader.getSystemClassLoader() && l != ClassLoader.getSystemClassLoader().getParent(); }
    private static boolean fine(Class c) { while (c.isArray()) c = c.getComponentType(); return c.isPrimitive() || disc(c) || type(c.getName().replace('.', '/')); }
    private static Class checked(Class c) throws ClassNotFoundException { if (!fine(c)) throw new ClassNotFoundException(c.getName()); return c; }
    /** Classes with a harmless stand-in in bdjrt. */
    public static boolean standIn(String n) { return n.equals("java/lang/Runtime") || n.equals("java/net/Socket") || n.equals("java/net/ServerSocket") || n.equals("java/net/DatagramSocket") || n.equals("java/net/MulticastSocket") || n.equals("java/net/SocketPermission") || n.equals("java/net/URLClassLoader"); }
    private static String real(String n) { return standIn(n.replace('.', '/')) ? "bdjrt." + n.substring(5) : n.startsWith("java.awt.") || n.startsWith("java.rmi.") ? "bdjrt." + n.substring(5) : n; }
    public static Class forName(String n, Class caller) throws ClassNotFoundException { return checked(Class.forName(real(n), true, caller.getClassLoader())); }
    public static Class forName(String n, boolean init, ClassLoader l) throws ClassNotFoundException { return checked(Class.forName(real(n), init, l)); }
    public static Class loadClass(ClassLoader l, String n) throws ClassNotFoundException { return checked(l.loadClass(real(n))); }
    /** For class loaders of the disc that pass on to the one before them. */
    public static Class parentClass(ClassLoader l, String n) throws ClassNotFoundException { ClassLoader p = l.getParent(); return checked(Class.forName(real(n), false, p == null ? Fence.class.getClassLoader() : p)); }

    // ---- reflection
    /** Calls into these go through this class, so reflection must not lead around it. */
    private static final Set<String> KEPT = new HashSet<String>(java.util.Arrays.asList("java.lang.Class", "java.lang.ClassLoader", "java.io.ObjectInputStream", "java.lang.System", "java.lang.Thread", "java.lang.reflect.Method", "java.lang.reflect.Field", "java.lang.reflect.Constructor", "java.lang.reflect.AccessibleObject", "java.lang.reflect.Proxy", "java.io.File", "java.security.Security", "java.io.FileInputStream", "java.io.FileOutputStream", "java.io.FileReader", "java.io.FileWriter", "java.io.RandomAccessFile", "java.io.PrintStream", "java.io.PrintWriter", "java.util.zip.ZipFile", "java.util.jar.JarFile", "java.net.URL", "java.net.URLConnection", "java.net.InetAddress", "java.net.Inet4Address", "java.net.Inet6Address", "org.dvb.dsmcc.DSMCCObject"));
    private static boolean member(Member m) { Class c = m.getDeclaringClass(); return disc(c) || fine(c) && !KEPT.contains(c.getName()) && Modifier.isPublic(m.getModifiers()) && Modifier.isPublic(c.getModifiers()); }
    private static NoSuchMethodException none(Class c, String n) { return new NoSuchMethodException(c.getName() + "." + n); }
    public static Method getMethod(Class c, String n, Class[] p) throws NoSuchMethodException { Method m = c.getMethod(n, p); if (!member(m)) { m = offered(c, n, p); if (m == null) throw none(c, n); } return m; }
    /** The same method as a public interface or class declares it. */
    private static Method offered(Class c, String n, Class[] p) { for (Class k = c; k != null; k = k.getSuperclass()) { List<Class> l = new ArrayList<Class>(java.util.Arrays.asList(k.getInterfaces())); l.add(k); for (Class i : l) try { Method m = i.getMethod(n, p); if (member(m)) return m; } catch (NoSuchMethodException e) { } } return null; }
    public static Method getDeclaredMethod(Class c, String n, Class[] p) throws NoSuchMethodException { Method m = c.getDeclaredMethod(n, p); if (!member(m)) throw none(c, n); return m; }
    public static Method[] getMethods(Class c) { return methods(c.getMethods()); }
    public static Method[] getDeclaredMethods(Class c) { return methods(c.getDeclaredMethods()); }
    private static Method[] methods(Method[] a) { List<Method> l = new ArrayList<Method>(); for (Method m : a) if (member(m)) l.add(m); return l.toArray(new Method[0]); }
    public static Constructor getConstructor(Class c, Class[] p) throws NoSuchMethodException { Constructor m = c.getConstructor(p); if (!member(m)) throw none(c, "<init>"); return m; }
    public static Constructor getDeclaredConstructor(Class c, Class[] p) throws NoSuchMethodException { Constructor m = c.getDeclaredConstructor(p); if (!member(m)) throw none(c, "<init>"); return m; }
    public static Constructor[] getConstructors(Class c) { return constructors(c.getConstructors()); }
    public static Constructor[] getDeclaredConstructors(Class c) { return constructors(c.getDeclaredConstructors()); }
    private static Constructor[] constructors(Constructor[] a) { List<Constructor> l = new ArrayList<Constructor>(); for (Constructor m : a) if (member(m)) l.add(m); return l.toArray(new Constructor[0]); }
    public static Field getField(Class c, String n) throws NoSuchFieldException { Field f = c.getField(n); if (!member(f)) throw new NoSuchFieldException(n); return f; }
    public static Field getDeclaredField(Class c, String n) throws NoSuchFieldException { Field f = c.getDeclaredField(n); if (!member(f)) throw new NoSuchFieldException(n); return f; }
    public static Field[] getFields(Class c) { return fields(c.getFields()); }
    public static Field[] getDeclaredFields(Class c) { return fields(c.getDeclaredFields()); }
    private static Field[] fields(Field[] a) { List<Field> l = new ArrayList<Field>(); for (Field f : a) if (member(f)) l.add(f); return l.toArray(new Field[0]); }
    public static Object newInstance(Class c) throws InstantiationException, IllegalAccessException {
        if (!disc(c)) { if (!fine(c) || KEPT.contains(c.getName())) throw new IllegalAccessException(c.getName()); return c.newInstance(); }
        try { Constructor k = c.getDeclaredConstructor(new Class[0]); k.setAccessible(true); return k.newInstance(new Object[0]); } // called from here, a class that is not public would otherwise be out of reach
        catch (NoSuchMethodException e) { throw new InstantiationException(c.getName()); }
        catch (InvocationTargetException e) { Throwable t = e.getTargetException(); if (t instanceof RuntimeException) throw (RuntimeException) t; if (t instanceof Error) throw (Error) t; throw new UndeclaredThrowableException(t); }
    }

    /** In front of calls that are not for discs. */
    public static void refused() { throw new SecurityException("not for discs"); }

    // ---- files
    private static boolean within(File f, String[] roots) { try { String p = f.getCanonicalPath(); for (String r : roots) if (p.equals(r) || p.startsWith(r + File.separator)) return true; } catch (IOException e) { } return false; }
    /** The plain file that is really meant. A class of the disc that extends File may give wrong answers about itself; making a child of it reads its path directly. */
    private static File plain(File f) { return f.getClass() == File.class ? f : new File(f, "x").getParentFile(); }
    /** The file itself when it lies in a folder of the disc's, otherwise one that does not exist. */
    public static File file(File f) { if (f == null) return null; f = plain(f); return f != null && within(f, own) ? f : NOWHERE; }
    public static Object any(Object o) { if (o instanceof File && file((File) o) == NOWHERE) throw new SecurityException("not a file of this disc"); return o; }
    /** For the names given to streams that open files. */
    public static String open(String p) { if (p == null) return null; p = Home.path(p); return within(new File(p), own) ? p : NOWHERE.getPath(); }
    public static File createTempFile(String a, String b) throws IOException { File d = new File(temp); d.mkdirs(); return File.createTempFile(a, b, d); }
    public static File createTempFile(String a, String b, File d) throws IOException { return d == null ? createTempFile(a, b) : File.createTempFile(a, b, file(d)); }

    // ---- addresses
    /** Asking for a name would look it up in the network. */
    public static String getHostName(InetAddress a) { return a.getHostAddress(); }
    public static String getCanonicalHostName(InetAddress a) { return a.getHostAddress(); }
    public static boolean isReachable(InetAddress a, int ms) { return false; }
    public static URL url(URL u) throws IOException {
        String p = u.getProtocol(), f = u.getFile();
        if ("jar".equals(p)) { int i = f.indexOf("!/"); if (i > 0 && f.startsWith("file:")) { File x = new File(URLDecoder.decode(f.substring(5, i).replace("+", "%2B"), "UTF-8")); if (within(x, own) || within(x, code)) return u; } }
        else if ("file".equals(p) && (u.getHost() == null || u.getHost().length() == 0)) { if (within(new File(URLDecoder.decode(u.getPath().replace("+", "%2B"), "UTF-8")), own)) return u; }
        throw new ConnectException("no network");
    }
    /** Addresses of files, for the whole app: they open only the files above and never look up a host. */
    public static URLStreamHandler files() { return new URLStreamHandler() {
        protected InetAddress getHostAddress(URL u) { return null; }
        protected URLConnection openConnection(URL u) throws IOException { url(u); final File f = new File(URLDecoder.decode(u.getPath().replace("+", "%2B"), "UTF-8")); return new URLConnection(u) {
            public void connect() throws IOException { if (!f.isFile()) throw new FileNotFoundException(f.getPath()); }
            public InputStream getInputStream() throws IOException { return new FileInputStream(f); } public int getContentLength() { return (int) f.length(); } public long getLastModified() { return f.lastModified(); }
        }; } }; }
    /** Addresses that need a network. */
    public static URLStreamHandler nothing() { return new URLStreamHandler() { protected InetAddress getHostAddress(URL u) { return null; } protected URLConnection openConnection(URL u) throws IOException { throw new ConnectException("no network"); } }; }
    /** Programs that check signatures bring their own providers. The app's own encryption must not run on them. */
    public static int addProvider(java.security.Provider p) { return -1; }
    public static int insertProviderAt(java.security.Provider p, int at) { return -1; }
    public static void removeProvider(String n) { }
    public static InetAddress getByName(String h) throws UnknownHostException { throw new UnknownHostException(h); }
    public static InetAddress[] getAllByName(String h) throws UnknownHostException { throw new UnknownHostException(h); }
    public static InetAddress getLocalHost() throws UnknownHostException { throw new UnknownHostException(); }

    // ---- the system
    public static String getProperty(String k) { return "java.io.tmpdir".equals(k) ? temp : Home.property(k); }
    public static String getProperty(String k, String or) { String v = getProperty(k); return v == null ? or : v; }
    public static Properties getProperties() { Properties p = new Properties(); for (Enumeration e = System.getProperties().propertyNames(); e.hasMoreElements(); ) { String k = (String) e.nextElement(), v = getProperty(k); if (v != null) p.setProperty(k, v); } return p; }
    /** Settings of the whole app are not the disc's to change. */
    public static String setProperty(String k, String v) { return System.getProperty(k); }
    /**
     * Before a program from a disc waits or sleeps. Android cannot stop threads, and some programs wait in a loop for
     * something that never comes once the disc is closed: here they end. One that catches even this is slowed down.
     */
    public static void alive() {
        for (ThreadGroup g = Thread.currentThread().getThreadGroup(); g != null; g = g.getParent()) if (g instanceof BDJThreadGroup && ((BDJThreadGroup) g).ended) {
            int n = ((BDJThreadGroup) g).kills++; if (n > 20) try { Thread.sleep(Math.min(60000, n * 10L)); } catch (InterruptedException e) { } throw new ThreadDeath();
        }
    }
    public static void exit(int n) { throw new SecurityException("exit"); }
}
