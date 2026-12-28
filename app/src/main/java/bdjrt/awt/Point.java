// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt;
public class Point implements java.io.Serializable { public Object clone() { return new Point(this); } public int x, y; public Point() { } public Point(int x, int y) { this.x = x; this.y = y; } public Point(Point p) { this(p.x, p.y); } public double getX() { return x; } public double getY() { return y; } public Point getLocation() { return new Point(x, y); } public void setLocation(int x, int y) { this.x = x; this.y = y; } public void move(int x, int y) { setLocation(x, y); } public void translate(int a, int b) { x += a; y += b; }
    public boolean equals(Object o) { return o instanceof Point && ((Point) o).x == x && ((Point) o).y == y; } public int hashCode() { return x * 31 + y; } public String toString() { return getClass().getName() + "[x=" + x + ",y=" + y + "]"; } }
