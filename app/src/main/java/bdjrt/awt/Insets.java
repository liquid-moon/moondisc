// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt;
public class Insets implements Cloneable, java.io.Serializable { public int top, left, bottom, right; public Insets(int t, int l, int b, int r) { top = t; left = l; bottom = b; right = r; } public Object clone() { return new Insets(top, left, bottom, right); } public boolean equals(Object o) { if (!(o instanceof Insets)) return false; Insets i = (Insets) o; return top == i.top && left == i.left && bottom == i.bottom && right == i.right; } public int hashCode() { return top * 7 + left * 31 + bottom * 131 + right; } }
