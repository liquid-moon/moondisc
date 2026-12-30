// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import java.io.*; import java.util.*;
/**
 * Android 7 stops with IncompatibleClassChangeError where a method of Object (hashCode, equals, toString, getClass, wait,
 * notify) is called on a variable whose type is an interface that does not declare it, as compilers since Java 18
 * translate it. A cast to Object, or a class as the type of the variable, avoids that.
 */
public class OldTest {
    private static final Set<String> OBJECT = new HashSet<String>(Arrays.asList("hashCode()I", "equals(Ljava/lang/Object;)Z", "toString()Ljava/lang/String;", "getClass()Ljava/lang/Class;", "notify()V", "notifyAll()V", "wait()V", "wait(J)V", "wait(JI)V"));
    private static int bad, seen;
    public static void main(String[] a) throws Exception { walk(new File(a[0])); System.out.println("failed: " + bad); if (seen < 500) throw new Exception("only " + seen + " classes"); System.exit(bad == 0 ? 0 : 1); }
    private static void walk(File d) throws Exception { for (File f : d.listFiles()) if (f.isDirectory()) walk(f); else if (f.getName().endsWith(".class")) look(f); }
    private static void look(File f) throws Exception {
        seen++; DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(f))); in.readLong(); int n = in.readUnsignedShort(); Object[] c = new Object[n];
        for (int i = 1; i < n; i++) { int t = in.readUnsignedByte(); switch (t) {
            case 1: c[i] = in.readUTF(); break; case 3: case 4: in.readInt(); break; case 5: case 6: in.readLong(); i++; break; case 7: case 8: case 16: case 19: case 20: c[i] = new int[]{t, in.readUnsignedShort()}; break;
            case 9: case 10: case 11: case 12: case 17: case 18: c[i] = new int[]{t, in.readUnsignedShort(), in.readUnsignedShort()}; break; case 15: in.readByte(); in.readShort(); break; default: throw new IOException("constant " + t); } }
        in.close();
        for (Object o : c) if (o instanceof int[] && ((int[]) o)[0] == 11) {
            int[] r = (int[]) o, w = (int[]) c[r[2]]; String type = (String) c[((int[]) c[r[1]])[1]], m = (String) c[w[1]] + c[w[2]]; if (!OBJECT.contains(m) || declared(type, (String) c[w[1]])) continue;
            bad++; System.out.println("FAIL " + f.getName() + " calls " + m + " on the interface " + type);
        }
    }
    private static boolean declared(String type, String name) { if (type.startsWith("android/")) return type.equals("android/text/Editable"); /* from CharSequence */ try { for (java.lang.reflect.Method m : Class.forName(type.replace('/', '.'), false, OldTest.class.getClassLoader()).getMethods()) if (m.getName().equals(name)) return true; } catch (Throwable e) { } return false; }
}
