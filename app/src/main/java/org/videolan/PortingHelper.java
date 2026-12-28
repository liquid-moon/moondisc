package org.videolan;
/** Android cannot kill threads: ask them to finish and let them go. */
public class PortingHelper {
    public static void stopThread(Thread t) { t.interrupt(); }
    public static void stopThreadGroup(ThreadGroup g) { g.interrupt(); }
    public static String dumpStack(Thread t) { StringBuilder b = new StringBuilder(); for (StackTraceElement e : t.getStackTrace()) b.append("\n\t").append(e); return b.toString(); }
}
