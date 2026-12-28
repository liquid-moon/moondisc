// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import com.android.dx.cf.direct.*; import com.android.dx.command.dexer.DxContext; import com.android.dx.dex.DexOptions;
import com.android.dx.dex.cf.*; import com.android.dx.dex.file.DexFile;
import java.io.*; import java.util.*; import java.util.zip.*;
import org.objectweb.asm.*; import org.objectweb.asm.commons.*;
/** Turns a BD-J JAR into Android DEX. The disc's own files are only read. */
final class Converter {
    /** Raise when output changes, so old caches are rebuilt. */
    static final int VERSION = 5;
    final Map<String, byte[]> classes = new LinkedHashMap<String, byte[]>(), files = new HashMap<String, byte[]>();
    double rewriteMs, dexMs;
    void add(InputStream jar) throws IOException {
        ZipInputStream z = new ZipInputStream(jar); byte[] buf = new byte[65536];
        for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
            if (e.isDirectory()) continue;
            ByteArrayOutputStream o = new ByteArrayOutputStream(); int n; while ((n = z.read(buf)) > 0) o.write(buf, 0, n);
            Map<String, byte[]> to = e.getName().endsWith(".class") ? classes : files; if (!to.containsKey(e.getName())) to.put(e.getName(), o.toByteArray()); // like on a class path, the JAR named first wins
        }
    }
    /** java.awt does not exist on Android and cannot be defined by an app: point every reference at bdjrt.awt. */
    private static final Remapper NAMES = new Remapper() {
        public String map(String n) { return n.startsWith("java/nio/channels/") && (n.contains("Socket") || n.contains("Datagram")) || n.startsWith("java/awt/") || n.startsWith("java/rmi/") ? "bdjrt/" + n.substring(5) : n; }
        public Object mapValue(Object v) {
            if (v instanceof String && (((String) v).startsWith("java.awt.") || ((String) v).startsWith("java.rmi."))) return "bdjrt." + ((String) v).substring(5);
            return super.mapValue(v);
        }
    };
    /** Files named without a full path belong to the program's own folder, not to the app's. */
    private static final class Homing extends ClassVisitor { Homing(ClassVisitor v) { super(Opcodes.ASM5, v); }
        private static final Set<String> OPEN = new HashSet<String>(Arrays.asList("java/io/File", "java/io/FileInputStream", "java/io/FileOutputStream", "java/io/FileReader", "java/io/FileWriter", "java/io/RandomAccessFile"));
        public MethodVisitor visitMethod(int a, String n, String d, String g, String[] x) { return new MethodVisitor(Opcodes.ASM5, super.visitMethod(a, n, d, g, x)) {
            private void path() { super.visitMethodInsn(Opcodes.INVOKESTATIC, "org/videolan/Home", "path", "(Ljava/lang/String;)Ljava/lang/String;", false); }
            public void visitMethodInsn(int op, String owner, String name, String desc, boolean itf) {
                if (op == Opcodes.INVOKESTATIC && owner.equals("java/lang/System") && name.equals("getProperty")) { super.visitMethodInsn(op, "org/videolan/Home", "property", desc, false); return; }
                if (op == Opcodes.INVOKESPECIAL && name.equals("<init>") && OPEN.contains(owner)) { if (desc.equals("(Ljava/lang/String;)V")) path(); else if (desc.equals("(Ljava/lang/String;Ljava/lang/String;)V") || desc.equals("(Ljava/lang/String;Z)V")) { visitInsn(Opcodes.SWAP); path(); visitInsn(Opcodes.SWAP); } }
                super.visitMethodInsn(op, owner, name, desc, itf); } }; } }
    Map<String, byte[]> rewrite() {
        long t = System.nanoTime(); Map<String, byte[]> out = new LinkedHashMap<String, byte[]>();
        for (Map.Entry<String, byte[]> e : classes.entrySet()) {
            ClassReader r = new ClassReader(e.getValue()); ClassWriter w = new ClassWriter(0);
            r.accept(new Homing(new RemappingClassAdapter(w, NAMES)), ClassReader.EXPAND_FRAMES); out.put(e.getKey(), w.toByteArray());
        }
        rewriteMs = (System.nanoTime() - t) / 1e6; return out;
    }
    /** A JAR that Android can run: converted code plus the menu's own pictures and data. */
    void writeTo(OutputStream out) throws IOException {
        byte[] dex = toDex(); ZipOutputStream z = new ZipOutputStream(out); z.putNextEntry(new ZipEntry("classes.dex")); z.write(dex); z.closeEntry();
        for (Map.Entry<String, byte[]> e : files.entrySet()) if (!e.getKey().startsWith("META-INF/") && !e.getKey().equals("classes.dex")) { z.putNextEntry(new ZipEntry(e.getKey())); z.write(e.getValue()); z.closeEntry(); }
        z.finish();
    }
    byte[] toDex() throws IOException {
        Map<String, byte[]> in = rewrite(); long t = System.nanoTime();
        DexOptions o = new DexOptions(); o.minSdkVersion = 23; DexFile d = new DexFile(o); CfOptions cf = new CfOptions(); DxContext c = new DxContext();
        for (Map.Entry<String, byte[]> e : in.entrySet()) {
            DirectClassFile f = new DirectClassFile(e.getValue(), e.getKey(), true); f.setAttributeFactory(StdAttributeFactory.THE_ONE); f.getMagic();
            d.add(CfTranslator.translate(c, f, e.getValue(), cf, o, d));
        }
        byte[] x = d.toDex(null, false); dexMs = (System.nanoTime() - t) / 1e6; return x;
    }
}
