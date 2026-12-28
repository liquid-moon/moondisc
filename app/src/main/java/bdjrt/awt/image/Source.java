// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt.image;
import bdjrt.awt.Image;
/** Hands a finished picture to a consumer in one go. */
public abstract class Source implements ImageProducer {
    public void startProduction(ImageConsumer c) { if (c == null) return; Image i = image(); if (i == null) { c.imageComplete(ImageConsumer.IMAGEERROR); return; } int w = i.getWidth(null), h = i.getHeight(null); int[] p = new int[w * h]; try { new PixelGrabber(i, 0, 0, w, h, p, 0, w).grabPixels(); } catch (InterruptedException e) { c.imageComplete(ImageConsumer.IMAGEABORTED); return; }
        c.setDimensions(w, h); c.setProperties(new java.util.Hashtable<Object, Object>()); c.setColorModel(ColorModel.getRGBdefault()); c.setHints(ImageConsumer.TOPDOWNLEFTRIGHT | ImageConsumer.COMPLETESCANLINES | ImageConsumer.SINGLEPASS | ImageConsumer.SINGLEFRAME); c.setPixels(0, 0, w, h, ColorModel.getRGBdefault(), p, 0, w); c.imageComplete(ImageConsumer.STATICIMAGEDONE); }
    public void addConsumer(ImageConsumer c) { startProduction(c); } public boolean isConsumer(ImageConsumer c) { return false; } public void removeConsumer(ImageConsumer c) { } public void requestTopDownLeftRightResend(ImageConsumer c) { startProduction(c); } }
