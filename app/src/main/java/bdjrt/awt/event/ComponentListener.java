// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt.event; import bdjrt.awt.*; public interface ComponentListener extends java.util.EventListener { void componentResized(ComponentEvent e); void componentMoved(ComponentEvent e); void componentShown(ComponentEvent e); void componentHidden(ComponentEvent e); }
