// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt;
import java.util.*;
public class Container extends Component {
    private final List<Component> kids = new ArrayList<Component>(); private LayoutManager layout; public Container() { }
    public void setLayout(LayoutManager m) { layout = m; } public LayoutManager getLayout() { return layout; } public Insets getInsets() { return new Insets(0, 0, 0, 0); } public Insets insets() { return getInsets(); }
    public Component add(Component c) { addImpl(c, null, -1); return c; } public Component add(Component c, int i) { addImpl(c, null, i); return c; } public Component add(String n, Component c) { addImpl(c, n, -1); return c; } public void add(Component c, Object k) { addImpl(c, k, -1); } public void add(Component c, Object k, int i) { addImpl(c, k, i); }
    protected void addImpl(Component c, Object k, int i) { if (c == this) throw new IllegalArgumentException("adding container to itself"); synchronized (getTreeLock()) { if (c.parent != null) c.parent.remove(c); if (i > kids.size() || i < -1) throw new IllegalArgumentException("illegal component position"); if (i < 0) kids.add(c); else kids.add(i, c); c.parent = this; } c.addNotify(); }
    public void remove(Component c) { synchronized (getTreeLock()) { if (c.parent != this) return; kids.remove(c); BDToolkit.removed(c); c.parent = null; } } public void remove(int i) { remove(getComponent(i)); } public void removeAll() { for (Component c : getComponents()) remove(c); }
    public int getComponentCount() { synchronized (getTreeLock()) { return kids.size(); } } public int countComponents() { return getComponentCount(); } public Component getComponent(int i) { synchronized (getTreeLock()) { if (i < 0 || i >= kids.size()) throw new ArrayIndexOutOfBoundsException("No such child: " + i); return kids.get(i); } } public Component[] getComponents() { synchronized (getTreeLock()) { return kids.toArray(new Component[kids.size()]); } }
    /** The first child is on top, so it is painted last. */
    public void paint(Graphics g) { Component[] k = getComponents(); for (int i = k.length - 1; i >= 0; i--) if (k[i].isVisible()) { Graphics c = g.create(k[i].x, k[i].y, k[i].width, k[i].height); if (k[i].getForeground() != null) c.setColor(k[i].getForeground()); c.setFont(k[i].getFont()); k[i].paint(c); c.dispose(); } } public void paintComponents(Graphics g) { paint(g); }
    public boolean isAncestorOf(Component c) { for (Component p = c == null ? null : c.parent; p != null; p = p.parent) if (p == this) return true; return false; } public Component getComponentAt(int a, int b) { if (!contains(a, b)) return null; for (Component c : getComponents()) if (c.isVisible() && c.contains(a - c.x, b - c.y)) return c; return this; } public Component findComponentAt(int a, int b) { return getComponentAt(a, b); }
    public void addContainerListener(java.util.EventListener l) { } protected void validateTree() { }
}
