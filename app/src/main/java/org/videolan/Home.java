package org.videolan;
/** Relative paths of a menu program start in its own mounted JAR, and so does "user.dir". Converted code calls these (see Converter). */
public final class Home {
    private Home() { }
    private static String dir() { BDJXletContext c = BDJXletContext.getCurrentContext(); return c == null ? null : c.getXletHome(); }
    public static String path(String p) { if (p == null || p.startsWith("/")) return p; String h = dir(); return h == null ? p : h.endsWith("/") ? h + p : h + "/" + p; }
    public static String property(String k) { if ("user.dir".equals(k)) { String h = dir(); if (h != null) return h.length() > 1 && h.endsWith("/") ? h.substring(0, h.length() - 1) : h; } return System.getProperty(k); }
    public static String property(String k, String or) { String v = property(k); return v == null ? or : v; }
}
