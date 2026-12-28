// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package bdjrt.awt.image; public interface ImageProducer { bdjrt.awt.Image image(); void startProduction(ImageConsumer c); void addConsumer(ImageConsumer c); boolean isConsumer(ImageConsumer c); void removeConsumer(ImageConsumer c); void requestTopDownLeftRightResend(ImageConsumer c); }
