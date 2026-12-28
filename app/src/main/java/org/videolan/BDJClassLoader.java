package org.videolan;
import java.io.*; import java.net.URL; import java.util.*; import javax.tv.xlet.Xlet; import org.videolan.bdjo.AppCache;
/** Loads a menu program from converted code. The conversion itself is the player app's job (Libbluray.Host.load). */
class BDJClassLoader extends ClassLoader {
    private ClassLoader code; private String xletClass; private List<File> jars;
    static BDJClassLoader newInstance(AppCache[] caches, String base, String ext, String main, BDJClassFilePatcher patcher) { return new BDJClassLoader(paths(base, ext), main); }
    private BDJClassLoader(List<File> jars, String main) { super(BDJClassLoader.class.getClassLoader()); this.jars = jars; xletClass = main; code = Libbluray.host.load(jars); }
    private static List<File> paths(String base, String ext) { List<File> l = new ArrayList<File>(); add(l, base); for (String s : ext.split(";")) if (s.length() > 0) add(l, s.charAt(0) == '/' ? s.substring(1) : base + "/" + s); return l; }
    private static void add(List<File> l, String p) { if (p.length() < 5) return; File f = new File(BDJLoader.getCachedFile(System.getProperty("bluray.vfs.root") + "/BDMV/JAR/" + p.substring(0, 5) + ".jar")); if (f.isFile() && !l.contains(f)) l.add(f); }
    protected Xlet loadXlet() throws ClassNotFoundException, IllegalAccessException, InstantiationException { return (Xlet) code.loadClass(xletClass).newInstance(); }
    protected void update(AppCache[] caches, String base, String ext, String main) { List<File> n = paths(base, ext); if (!jars.containsAll(n)) { jars = n; code = Libbluray.host.load(n); } xletClass = main; }
    protected Class findClass(String n) throws ClassNotFoundException { return code.loadClass(n); }
    public URL getResource(String n) { return code.getResource(n); } public InputStream getResourceAsStream(String n) { return code.getResourceAsStream(n); } public Enumeration<URL> getResources(String n) throws IOException { return code.getResources(n); }
}
