// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.net;
import java.net.URL; import org.videolan.Fence;
/** Stand-in for java.net.URLClassLoader: code from elsewhere would not have gone through the converter, so nothing is found at the addresses. */
public class URLClassLoader extends ClassLoader {
    private URL[] urls;
    public URLClassLoader(URL[] u) { this(u, null); }
    public URLClassLoader(URL[] u, ClassLoader parent) { super(parent == null ? Fence.class.getClassLoader() : parent); urls = u.clone(); }
    public static URLClassLoader newInstance(URL[] u) { return new URLClassLoader(u); }
    public static URLClassLoader newInstance(URL[] u, ClassLoader parent) { return new URLClassLoader(u, parent); }
    public Class loadClass(String n) throws ClassNotFoundException { return loadClass(n, false); }
    protected Class loadClass(String n, boolean resolve) throws ClassNotFoundException { Class c = findLoadedClass(n); if (c != null) return c; try { return Fence.loadClass(getParent(), n); } catch (ClassNotFoundException e) { return findClass(n); } }
    protected Class findClass(String n) throws ClassNotFoundException { throw new ClassNotFoundException(n); }
    protected void addURL(URL u) { URL[] n = java.util.Arrays.copyOf(urls, urls.length + 1); n[urls.length] = u; urls = n; }
    public URL[] getURLs() { return urls.clone(); }
    public void close() { }
}
