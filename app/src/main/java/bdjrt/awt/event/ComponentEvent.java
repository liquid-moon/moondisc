// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt.event; import bdjrt.awt.*; public class ComponentEvent extends AWTEvent { public static final int COMPONENT_FIRST = 100, COMPONENT_MOVED = 100, COMPONENT_RESIZED = 101, COMPONENT_SHOWN = 102, COMPONENT_HIDDEN = 103, COMPONENT_LAST = 103; public ComponentEvent(Component s, int id) { super(s, id); } public Component getComponent() { return source instanceof Component ? (Component) source : null; } }
