// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt;
import java.util.*; import org.videolan.BDJXletContext;
/** Focus and event queues. Each menu program has its own queue, whose thread belongs to that program. */
public class BDToolkit {
    private static final Map<Component, BDJXletContext> owners = Collections.synchronizedMap(new WeakHashMap<Component, BDJXletContext>()); private static EventQueue common; static volatile Component focus;
    public static void addComponent(Component c) { BDJXletContext x = BDJXletContext.getCurrentContext(); if (x != null) owners.put(c, x); }
    static synchronized EventQueue currentQueue() { return queue(BDJXletContext.getCurrentContext()); }
    private static synchronized EventQueue queue(BDJXletContext x) { if (x == null || x.getThreadGroup() == null) { if (common == null) common = new EventQueue(null); return common; } EventQueue q = x.getEventQueue(); if (q == null) x.setEventQueue(q = new EventQueue(x.getThreadGroup())); return q; }
    public static EventQueue getEventQueue(Component c) { for (Component p = c; p != null; p = p.getParent()) { BDJXletContext x = owners.get(p); if (x != null) return x.isReleased() ? null : queue(x); } return queue(null); }
    static void setFocus(Component c) { Component old = focus; if (old == c) return; focus = c; if (old != null) post(old, bdjrt.awt.event.FocusEvent.FOCUS_LOST); if (c != null) post(c, bdjrt.awt.event.FocusEvent.FOCUS_GAINED); }
    private static void post(Component c, int id) { EventQueue q = getEventQueue(c); if (q != null) q.postEvent(new bdjrt.awt.event.FocusEvent(c, id)); }
    static void removed(Component c) { for (Component f = focus; f != null; f = f.getParent()) if (f == c) { focus = null; return; } }
    public static synchronized void shutdownDisc() { focus = null; owners.clear(); if (common != null) { BDJHelper.stopEventQueue(common); common = null; } }
}
