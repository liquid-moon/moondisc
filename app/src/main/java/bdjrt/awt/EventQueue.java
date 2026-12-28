// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt;
import java.util.LinkedList; import bdjrt.awt.event.*;
public class EventQueue implements Runnable {
    private final LinkedList<AWTEvent> q = new LinkedList<AWTEvent>(); private Thread t; private final ThreadGroup group; private boolean stopped;
    public EventQueue() { this(Thread.currentThread().getThreadGroup()); } EventQueue(ThreadGroup g) { group = g; }
    synchronized Thread thread() { return t; }
    public void postEvent(AWTEvent e) { synchronized (this) { if (stopped) return; if (e instanceof PaintEvent) for (AWTEvent x : q) if (x instanceof PaintEvent && x.getSource() == e.getSource()) return; q.add(e); if (t == null) { t = group == null ? new Thread(this, "AWT-EventQueue") : new Thread(group, this, "AWT-EventQueue"); t.setDaemon(true); t.start(); } notifyAll(); } }
    public synchronized AWTEvent getNextEvent() throws InterruptedException { while (q.isEmpty()) wait(); return q.removeFirst(); } public synchronized AWTEvent peekEvent() { return q.peek(); }
    public void run() { while (true) { AWTEvent e; try { synchronized (this) { while (!stopped && q.isEmpty()) wait(); if (stopped) return; e = q.removeFirst(); } } catch (InterruptedException x) { if (stopped) return; continue; } try { dispatchEvent(e); } catch (ThreadDeath d) { throw d; } catch (Throwable x) { System.err.println("event " + e + " failed: " + org.videolan.Logger.dumpStack(x)); } } }
    protected void dispatchEvent(AWTEvent e) { if (e instanceof InvocationEvent) ((InvocationEvent) e).dispatch(); else if (e.getSource() instanceof Component) ((Component) e.getSource()).dispatchEvent(e); }
    void stop() { Thread x; synchronized (this) { stopped = true; q.clear(); x = t; notifyAll(); } if (x != null && x != Thread.currentThread()) { x.interrupt(); try { x.join(1000); } catch (InterruptedException e) { } } }
    public static boolean isDispatchThread() { return Thread.currentThread() == BDToolkit.currentQueue().thread(); } public static void invokeLater(Runnable r) { BDToolkit.currentQueue().postEvent(new InvocationEvent(r, r, null)); }
    public static void invokeAndWait(Runnable r) throws InterruptedException { Object l = new Object(); InvocationEvent e = new InvocationEvent(r, r, l); synchronized (l) { BDToolkit.currentQueue().postEvent(e); while (!e.done) l.wait(1000); } }
}
