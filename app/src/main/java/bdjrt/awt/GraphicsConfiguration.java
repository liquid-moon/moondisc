// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt;
import bdjrt.awt.image.*;
public class GraphicsConfiguration { static final GraphicsConfiguration DEFAULT = new GraphicsConfiguration(); public BufferedImage createCompatibleImage(int w, int h) { return new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB); } public BufferedImage createCompatibleImage(int w, int h, int t) { return createCompatibleImage(w, h); } public Rectangle getBounds() { return new Rectangle(0, 0, 1920, 1080); } public GraphicsDevice getDevice() { return GraphicsDevice.DEFAULT; } public ColorModel getColorModel() { return ColorModel.getRGBdefault(); } }
