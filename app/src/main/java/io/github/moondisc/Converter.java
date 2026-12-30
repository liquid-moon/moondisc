// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;
import com.android.dx.cf.direct.*; import com.android.dx.command.dexer.DxContext; import com.android.dx.dex.DexOptions;
import com.android.dx.dex.cf.*; import com.android.dx.dex.file.ClassDefItem; import com.android.dx.dex.file.DexFile;
import java.io.*; import java.util.*; import java.util.concurrent.*; import java.util.zip.*;
import org.objectweb.asm.*; import org.objectweb.asm.commons.*; import org.videolan.Fence;
/** Turns a BD-J JAR into Android DEX. The disc's own files are only read. */
class Converter {
    /** Raise when the output or the rules in Fence change: programs converted before are kept over updates of the app, and would go on with the old rules. tests/converter.sh reminds of it. */
    static final int VERSION = 10;
    final Map<String, byte[]> classes = new LinkedHashMap<String, byte[]>(), files = new HashMap<String, byte[]>();
    double rewriteMs, dexMs;
    /** Menus are a few megabytes; a small JAR that unpacks to much more is a trap. */
    private static final long MOST = 256L << 20; private long unpacked;
    void add(InputStream jar) throws IOException {
        ZipInputStream z = new ZipInputStream(jar); byte[] buf = new byte[65536];
        for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
            if (e.isDirectory()) continue;
            ByteArrayOutputStream o = new ByteArrayOutputStream(); int n; while ((n = z.read(buf)) > 0) { if ((unpacked += n) > MOST) throw new IOException(L.t("e_data")); o.write(buf, 0, n); }
            Map<String, byte[]> to = e.getName().endsWith(".class") ? classes : files; if (!to.containsKey(e.getName())) to.put(e.getName(), o.toByteArray()); // like on a class path, the JAR named first wins
        }
    }
    /** Points names at the stand-ins, and names a disc has no business with at nothing. */
    private Remapper names() {
        return new Remapper() {
            public String map(String n) {
                if (n.startsWith("java/awt/") || n.startsWith("java/rmi/") || Fence.standIn(n) || n.startsWith("java/nio/channels/") && (n.contains("Socket") || n.contains("Datagram"))) return "bdjrt/" + n.substring(5);
                if (Fence.type(n)) return n;
                // Other names are classes of the disc, from this JAR or another one. When the app or the system has one of that name, it would be found first.
                if (!taken(n)) return n;
                return "blocked/" + n;
            }
            public Object mapValue(Object v) { if (v instanceof String && (((String) v).startsWith("java.awt.") || ((String) v).startsWith("java.rmi."))) return "bdjrt." + ((String) v).substring(5); return super.mapValue(v); }
        };
    }
    private static final String[] SYSTEM = {"android/", "androidx/", "dalvik/", "java/", "javax/", "sun/", "com/sun/", "libcore/", "com/android/", "org/apache/", "org/json/", "org/xml/", "org/w3c/", "org/xmlpull/", "kotlin/", "io/github/moondisc/", "org/videolan/", "org/objectweb/", "blocked/"};
    private final Map<String, Boolean> known = new HashMap<String, Boolean>();
    private synchronized boolean taken(String n) { for (String s : SYSTEM) if (n.startsWith(s)) return true; Boolean b = known.get(n); if (b == null) { try { Class.forName(n.replace('/', '.'), false, Converter.class.getClassLoader()); b = true; } catch (ClassNotFoundException e) { b = false; } catch (LinkageError e) { b = true; } known.put(n, b); } return b; }

    /** Sends calls that open files, find classes or leave the program through Fence. */
    private static final class Homing extends ClassVisitor {
        private static final String FENCE = "org/videolan/Fence", FILE = "java/io/File", OBJECTS = "java/io/ObjectInputStream";
        private static final Set<String> OPEN = new HashSet<String>(Arrays.asList("java/io/FileInputStream", "java/io/FileOutputStream", "java/io/FileReader", "java/io/FileWriter", "java/io/RandomAccessFile", "java/io/PrintStream", "java/io/PrintWriter", "java/util/zip/ZipFile", "java/util/jar/JarFile"));
        private static final Set<String> USE = new HashSet<String>(Arrays.asList("canExecute", "canRead", "canWrite", "createNewFile", "delete", "deleteOnExit", "exists", "getFreeSpace", "getTotalSpace", "getUsableSpace", "isDirectory", "isFile", "isHidden", "lastModified", "length", "list", "listFiles", "mkdir", "mkdirs", "renameTo", "setExecutable", "setLastModified", "setReadOnly", "setReadable", "setWritable", "toPath"));
        private static final Set<String> LOOK = new HashSet<String>(Arrays.asList("getMethod", "getDeclaredMethod", "getMethods", "getDeclaredMethods", "getConstructor", "getDeclaredConstructor", "getConstructors", "getDeclaredConstructors", "getField", "getDeclaredField", "getFields", "getDeclaredFields", "newInstance"));
        private static final Set<String> SYSTEM_FINE = new HashSet<String>(Arrays.asList("currentTimeMillis", "nanoTime", "arraycopy", "identityHashCode", "gc", "runFinalization", "getSecurityManager", "lineSeparator"));
        private static final Set<String> SYSTEM_OURS = new HashSet<String>(Arrays.asList("getProperty", "getProperties", "setProperty", "exit"));
        private String self;
        Homing(ClassVisitor v) { super(Opcodes.ASM5, v); }
        public void visit(int v, int a, String n, String s, String sup, String[] i) { self = n; if (OBJECTS.equals(sup)) sup = "bdjrt/io/ObjectInputStream"; super.visit((v & 0xFFFF) < 49 ? 49 : v, a, n, s, sup, i); /* class constants need 49 */ }
        public MethodVisitor visitMethod(int a, String n, String d, String g, String[] x) { return new MethodVisitor(Opcodes.ASM5, super.visitMethod(a, n, d, g, x)) {
            private int extra;
            public void visitTypeInsn(int op, String type) { super.visitTypeInsn(op, op == Opcodes.NEW && type.equals(OBJECTS) ? "bdjrt/io/ObjectInputStream" : type); }
            private void call(String name, String desc) { super.visitMethodInsn(Opcodes.INVOKESTATIC, FENCE, name, desc, false); }
            private void file() { call("file", "(Ljava/io/File;)Ljava/io/File;"); }
            private void swapped(Runnable r) { visitInsn(Opcodes.SWAP); r.run(); visitInsn(Opcodes.SWAP); }
            private final Runnable FILES = new Runnable() { public void run() { file(); } }, NAMES = new Runnable() { public void run() { call("open", "(Ljava/lang/String;)Ljava/lang/String;"); } };
            /** Only this one call fails, not the whole class: the call stays, behind one that always throws. */
            private void refuse(int op, String owner, String name, String desc) { call("refused", "()V"); super.visitMethodInsn(op, owner, name, desc, false); }
            public void visitLdcInsn(Object v) { if (v instanceof Handle) throw new IllegalArgumentException("method handle"); super.visitLdcInsn(v); }
            public void visitInvokeDynamicInsn(String n, String d, Handle h, Object... a) { throw new IllegalArgumentException("invokedynamic"); }
            public void visitMethodInsn(int op, String owner, String name, String desc, boolean itf) {
                String args = desc.substring(0, desc.indexOf(')') + 1); if (op == Opcodes.INVOKESPECIAL && owner.equals(OBJECTS)) owner = "bdjrt/io/ObjectInputStream";
                if (owner.equals("java/lang/System")) { if (SYSTEM_OURS.contains(name)) { call(name, desc); return; } if (!SYSTEM_FINE.contains(name)) { refuse(op, owner, name, desc); return; } }
                else if (name.equals("<init>")) {
                    if (owner.equals(FILE) && args.equals("(Ljava/lang/String;)")) super.visitMethodInsn(Opcodes.INVOKESTATIC, "org/videolan/Home", "path", "(Ljava/lang/String;)Ljava/lang/String;", false);
                    else if (owner.equals(FILE) && (args.equals("(Ljava/lang/String;Ljava/lang/String;)") || args.equals("(Ljava/io/File;Ljava/lang/String;)"))) { super.visitMethodInsn(Opcodes.INVOKESTATIC, "org/videolan/Home", "path", args + "Ljava/lang/String;", false); super.visitMethodInsn(op, owner, name, "(Ljava/lang/String;)V", itf); return; }
                    else if (OPEN.contains(owner)) {
                        if (args.equals("(Ljava/lang/String;)")) NAMES.run(); else if (args.equals("(Ljava/lang/String;Ljava/lang/String;)") || args.equals("(Ljava/lang/String;Z)")) swapped(NAMES);
                        else if (args.equals("(Ljava/io/File;)")) file(); else if (args.equals("(Ljava/io/File;Ljava/lang/String;)") || args.equals("(Ljava/io/File;Z)") || args.equals("(Ljava/io/File;I)")) swapped(FILES);
                        else if (args.startsWith("(Ljava/lang/String;") || args.startsWith("(Ljava/io/File;")) { refuse(op, owner, name, desc); return; }
                    } else if (owner.equals("org/dvb/dsmcc/DSMCCObject")) { if (args.equals("(Ljava/lang/String;)")) NAMES.run(); else if (args.equals("(Ljava/lang/String;Ljava/lang/String;)")) { refuse(op, owner, name, desc); return; } }
                }
                else if (op == Opcodes.INVOKESTATIC && name.equals("createTempFile") && desc.endsWith(")Ljava/io/File;") && (args.equals("(Ljava/lang/String;Ljava/lang/String;)") || args.equals("(Ljava/lang/String;Ljava/lang/String;Ljava/io/File;)"))) { call(name, desc); return; }
                else if (USE.contains(name) && op != Opcodes.INVOKESTATIC && (owner.equals(FILE) || owner.equals("org/dvb/dsmcc/DSMCCObject") || !owner.startsWith("java/") && !owner.startsWith("["))) {
                    // The object is on top, or below one argument. Two and longer arguments do not reveal anything of other files that one does not.
                    boolean exact = owner.equals(FILE) && op != Opcodes.INVOKESPECIAL; int n = Type.getArgumentTypes(desc).length;
                    if (args.equals("(Ljava/io/File;)")) file();
                    if (n == 0) { if (exact) file(); else if (op == Opcodes.INVOKESPECIAL) self(); else any(owner); }
                    else if (n == 1 && Type.getArgumentTypes(desc)[0].getSize() == 1) { visitInsn(Opcodes.SWAP); if (exact) file(); else if (op == Opcodes.INVOKESPECIAL) self(); else any(owner); visitInsn(Opcodes.SWAP); }
                    else if (exact) { refuse(op, owner, name, desc); return; }
                }
                else if (owner.equals("java/lang/Class")) {
                    if (name.equals("forName")) { if (args.equals("(Ljava/lang/String;)")) { super.visitLdcInsn(Type.getObjectType(self)); extra = 1; call(name, "(Ljava/lang/String;Ljava/lang/Class;)Ljava/lang/Class;"); } else call(name, desc); return; }
                    if (name.startsWith("getEnclosingM") || name.startsWith("getEnclosingCon") || name.startsWith("getRecord")) { refuse(op, owner, name, desc); return; }
                    if (LOOK.contains(name)) { call(name, "(Ljava/lang/Class;" + desc.substring(1)); return; }
                }
                else if (name.equals("loadClass") && args.equals("(Ljava/lang/String;)") && op == Opcodes.INVOKEVIRTUAL && owner.endsWith("ClassLoader") && owner.startsWith("java/")) { call("loadClass", "(Ljava/lang/ClassLoader;Ljava/lang/String;)Ljava/lang/Class;"); return; }
                else if (owner.equals("java/lang/ClassLoader") && op != Opcodes.INVOKESTATIC && (name.equals("findSystemClass") || name.equals("loadClass"))) { if (args.equals("(Ljava/lang/String;Z)")) visitInsn(Opcodes.POP); call("parentClass", "(Ljava/lang/ClassLoader;Ljava/lang/String;)Ljava/lang/Class;"); return; }
                else if (owner.equals("java/net/URL") && (name.equals("openStream") || name.equals("openConnection") || name.equals("getContent"))) { if (!args.equals("()")) { refuse(op, owner, name, desc); return; } call("url", "(Ljava/net/URL;)Ljava/net/URL;"); }
                else if (owner.equals("java/security/Security")) { if (name.endsWith("Provider") && !name.startsWith("get") || name.equals("insertProviderAt")) { call(name, desc); return; } if (!name.startsWith("get")) { refuse(op, owner, name, desc); return; } }
                else if (owner.startsWith("java/net/Inet")) { if (name.equals("getByName") || name.equals("getAllByName") || name.equals("getLocalHost")) { call(name, desc); return; } if (name.contains("HostName") && args.equals("()") || name.equals("isReachable") && args.equals("(I)")) { call(name, "(Ljava/net/InetAddress;" + desc.substring(1)); return; } if (name.contains("HostName") || name.equals("isReachable")) { refuse(op, owner, name, desc); return; } }
                if (args.equals("(J)") || args.equals("(JI)") || args.equals("()")) if (name.equals("wait") && op != Opcodes.INVOKESTATIC && desc.endsWith("V") || op == Opcodes.INVOKESTATIC && (name.equals("sleep") || name.equals("yield")) && owner.startsWith("java/lang/Thread")) call("alive", "()V");
                super.visitMethodInsn(op, owner, name, desc, itf);
            }
            private void any(String owner) { call("any", "(Ljava/lang/Object;)Ljava/lang/Object;"); super.visitTypeInsn(Opcodes.CHECKCAST, owner); }
            /** super.delete() and the like inside a class of the disc that extends File. */
            private void self() { visitInsn(Opcodes.DUP); extra = Math.max(extra, 1); call("any", "(Ljava/lang/Object;)Ljava/lang/Object;"); visitInsn(Opcodes.POP); }
            public void visitMaxs(int s, int l) { super.visitMaxs(s + extra + 1, l); }
        }; }
    }
    /** One piece of work for each class, on all processor cores; the results keep the order of the classes. */
    private interface Work<T> { T of(String name, byte[] code) throws Exception; }
    private <T> Map<String, T> each(Map<String, byte[]> in, final float from, final float to, final Work<T> w) throws IOException {
        ExecutorService pool = Executors.newFixedThreadPool(Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors()))); Map<String, Future<T>> f = new LinkedHashMap<String, Future<T>>(); Map<String, T> out = new LinkedHashMap<String, T>();
        try {
            for (final Map.Entry<String, byte[]> e : in.entrySet()) f.put(e.getKey(), pool.submit(new Callable<T>() { public T call() throws Exception { return w.of(e.getKey(), e.getValue()); } }));
            int n = 0; for (Map.Entry<String, Future<T>> e : f.entrySet()) { out.put(e.getKey(), e.getValue().get()); done(from + (to - from) * ++n / f.size()); }
        } catch (InterruptedException e) { throw new InterruptedIOException(); }
        catch (ExecutionException e) { Throwable t = e.getCause(); if (t instanceof RuntimeException) throw (RuntimeException) t; if (t instanceof Error) throw (Error) t; throw t instanceof IOException ? (IOException) t : new IOException(t); }
        finally { pool.shutdownNow(); }
        return out;
    }
    /** How much is done, 0 to 1. */ void done(float part) { }
    private Map<String, byte[]> rewritten;
    Map<String, byte[]> rewrite() throws IOException {
        if (rewritten != null) return rewritten; long t = System.nanoTime(); final Remapper names = names();
        Map<String, byte[]> done = each(classes, 0, .15f, new Work<byte[]>() { public byte[] of(String n, byte[] code) {
            ClassReader r = new ClassReader(code); ClassWriter w = new ClassWriter(0); r.accept(new RemappingClassAdapter(new Homing(w), names), ClassReader.EXPAND_FRAMES); return w.toByteArray(); } });
        Map<String, byte[]> out = new LinkedHashMap<String, byte[]>(); for (Map.Entry<String, byte[]> e : done.entrySet()) out.put(names.map(e.getKey().substring(0, e.getKey().length() - 6)) + ".class", e.getValue());
        rewriteMs = (System.nanoTime() - t) / 1e6; return rewritten = out;
    }
    /** Android would run any further .dex file in the JAR as it is, so code of that kind is never passed on. */
    static boolean data(String n) { String l = n.toLowerCase(Locale.ROOT); return !l.startsWith("meta-inf/") && !l.endsWith(".dex") && !l.startsWith("lib/"); }
    /** A JAR that Android can run: converted code plus the menu's own pictures and data. */
    void writeTo(OutputStream out) throws IOException {
        byte[] dex = toDex(); ZipOutputStream z = new ZipOutputStream(out); z.putNextEntry(new ZipEntry("classes.dex")); z.write(dex); z.closeEntry();
        for (Map.Entry<String, byte[]> e : files.entrySet()) if (data(e.getKey())) { z.putNextEntry(new ZipEntry(e.getKey())); z.write(e.getValue()); z.closeEntry(); }
        z.finish();
    }
    byte[] toDex() throws IOException {
        Map<String, byte[]> in = rewrite(); long t = System.nanoTime();
        final DexOptions o = new DexOptions(); o.minSdkVersion = 23; final DexFile d = new DexFile(o); final CfOptions cf = new CfOptions(); final DxContext c = new DxContext();
        for (ClassDefItem x : each(in, .3f, .95f, new Work<ClassDefItem>() { public ClassDefItem of(String n, byte[] code) {
            DirectClassFile f = new DirectClassFile(code, n, true); f.setAttributeFactory(StdAttributeFactory.THE_ONE); f.getMagic(); return CfTranslator.translate(c, f, code, cf, o, d); } }).values()) d.add(x);
        byte[] x = d.toDex(null, false); dexMs = (System.nanoTime() - t) / 1e6; return x;
    }
}
