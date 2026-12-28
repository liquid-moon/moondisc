// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt;
public class Window extends Container { protected Window() { setVisible(false); } public Component getFocusOwner() { Component f = BDToolkit.focus; return f != null && (f == this || isAncestorOf(f)) ? f : null; } public void addWindowListener(bdjrt.awt.event.WindowListener l) { } public void removeWindowListener(bdjrt.awt.event.WindowListener l) { } protected void processWindowEvent(bdjrt.awt.event.WindowEvent e) { } public void toFront() { } public void toBack() { } public void pack() { } public void dispose() { hide(); } public boolean isActive() { return true; } }
