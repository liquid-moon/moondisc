// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.io;
import java.io.*;
import org.videolan.BDJXletContext;
import org.videolan.Fence;
/** What disc programs read saved objects with: only objects of classes that they may use come out of it. */
public class ObjectInputStream extends java.io.ObjectInputStream {
    public ObjectInputStream(InputStream in) throws IOException { super(in); }
    protected ObjectInputStream() throws IOException { }
    protected Class<?> resolveClass(ObjectStreamClass d) throws IOException, ClassNotFoundException {
        String n = d.getName(); if (n.length() == 0 || Character.isLowerCase(n.charAt(0)) && n.indexOf('.') < 0 && PRIMITIVE.contains(" " + n + " ")) return super.resolveClass(d);
        ClassLoader l = getClass().getClassLoader(); if (l == ObjectInputStream.class.getClassLoader()) l = BDJXletContext.getCurrentClassLoader(); return Fence.forName(n, false, l == null ? ObjectInputStream.class.getClassLoader() : l);
    }
    protected Class<?> resolveProxyClass(String[] n) throws ClassNotFoundException { throw new ClassNotFoundException("proxy"); }
    private static final String PRIMITIVE = " boolean byte char short int long float double void ";
}
