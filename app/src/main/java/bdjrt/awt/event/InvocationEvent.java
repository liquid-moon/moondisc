// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt.event; import bdjrt.awt.*; public class InvocationEvent extends AWTEvent { private final Runnable r; private final Object lock; public volatile boolean done; public InvocationEvent(Object s, Runnable r) { this(s, r, null); } public InvocationEvent(Object s, Runnable r, Object l) { super(s, 1200); this.r = r; lock = l; } public void dispatch() { try { r.run(); } finally { done = true; if (lock != null) synchronized (lock) { lock.notifyAll(); } } } }
