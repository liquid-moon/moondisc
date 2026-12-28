// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import java.lang.reflect.*; import java.util.*; import org.objectweb.asm.*; import org.objectweb.asm.Type;
/** Lists what a menu uses that this app does not provide yet, before anything runs. */
final class Linker {
    static Set<String> missing(Map<String, byte[]> code, final ClassLoader loader) {
        final Set<String> own = new HashSet<String>(), out = new TreeSet<String>(); for (String n : code.keySet()) own.add(n.substring(0, n.length() - 6));
        final Map<String, Boolean> seen = new HashMap<String, Boolean>();
        for (byte[] b : code.values()) new ClassReader(b).accept(new ClassVisitor(Opcodes.ASM5) {
            public void visit(int v, int a, String n, String s, String sup, String[] i) { type(sup); if (i != null) for (String x : i) type(x); }
            private void type(String n) { if (n != null && n.charAt(0) != '[' && !own.contains(n)) try { Class.forName(n.replace('/', '.'), false, loader); } catch (Throwable e) { out.add(pretty(n)); } }
            private void member(String o, String n, String d, boolean field) {
                if (o.charAt(0) == '[' || own.contains(o)) return; String k = o + "." + n + d; if (seen.put(k, true) != null) return; Class<?> c; try { c = Class.forName(o.replace('/', '.'), false, loader); } catch (Throwable e) { out.add(pretty(o)); return; }
                if (!has(c, n, d, field)) out.add(pretty(o) + "." + n);
            }
            public MethodVisitor visitMethod(int a, String n, String d, String s, String[] e) { return new MethodVisitor(Opcodes.ASM5) {
                public void visitMethodInsn(int op, String o, String m, String ds, boolean i) { member(o, m, ds, false); } public void visitFieldInsn(int op, String o, String m, String ds) { member(o, m, ds, true); } public void visitTypeInsn(int op, String t) { type(t); } }; }
        }, ClassReader.SKIP_FRAMES | ClassReader.SKIP_DEBUG);
        return out;
    }
    private static String pretty(String n) { n = n.replace('/', '.'); return n.startsWith("bdjrt.") ? "java." + n.substring(6) : n; }
    private static boolean has(Class<?> c, String n, String d, boolean field) {
        if (c == null) return false; if (field) { for (Field f : c.getDeclaredFields()) if (f.getName().equals(n)) return true; } else if (n.equals("<init>")) { for (Constructor<?> x : c.getDeclaredConstructors()) if (Type.getConstructorDescriptor(x).equals(d)) return true; return false; } else for (Method m : c.getDeclaredMethods()) if (m.getName().equals(n) && Type.getMethodDescriptor(m).equals(d)) return true;
        for (Class<?> i : c.getInterfaces()) if (has(i, n, d, field)) return true; return has(c.isInterface() ? Object.class : c.getSuperclass(), n, d, field);
    }
}
