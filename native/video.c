// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
/* Pictures the device has no decoder for (VC-1), decoded by FFmpeg; four JNI calls. */
#include <jni.h>
#include <string.h>
#include "libavcodec/avcodec.h"
#include "libavutil/mem.h"
#ifdef ANDROID_LIBC
extern int *__errno(void); int *__errno_location(void) { return __errno(); }
int bcmp(const void *a, const void *b, size_t n) { return memcmp(a, b, n); }
#if defined(__arm__) || defined(__i386__)
int __clock_gettime64(int a, void *b) { return -1; } int __gettimeofday_time64(void *a, void *b) { return -1; } void *__gmtime64_r(void *a, void *b) { return 0; } void *__localtime64_r(void *a, void *b) { return 0; } long long __mktime64(void *a) { return -1; } int __nanosleep_time64(void *a, void *b) { return -1; }
#endif
#endif
typedef struct { AVCodecContext *c; AVFrame *f; AVPacket *k; } V;
static void quiet(void *a, int l, const char *f, va_list v) { }
#define J(r, n) JNIEXPORT r JNICALL Java_io_github_moondisc_SoftVideo_##n
J(void, close)(JNIEnv *e, jclass z, jlong h) { V *d = (V *)(intptr_t)h; if (!d) return; avcodec_free_context(&d->c); av_frame_free(&d->f); av_packet_free(&d->k); av_free(d); }
/* head: sequence header and entry point from the stream */
J(jlong, open)(JNIEnv *e, jclass z, jbyteArray head, jint w, jint h, jint fast) {
    av_log_set_callback(quiet); const AVCodec *x = avcodec_find_decoder(AV_CODEC_ID_VC1); V *d; if (!x || !(d = av_mallocz(sizeof *d))) return 0; int n = (*e)->GetArrayLength(e, head); d->c = avcodec_alloc_context3(x); d->f = av_frame_alloc(); d->k = av_packet_alloc(); if (!d->c || !d->f || !d->k) goto bad;
    d->c->extradata = av_mallocz(n + AV_INPUT_BUFFER_PADDING_SIZE); if (!d->c->extradata) goto bad; (*e)->GetByteArrayRegion(e, head, 0, n, (jbyte *)d->c->extradata); d->c->extradata_size = n; d->c->codec_tag = MKTAG('W', 'V', 'C', '1'); d->c->width = d->c->coded_width = w; d->c->height = d->c->coded_height = h; d->c->flags2 |= AV_CODEC_FLAG2_FAST * !!fast; if (fast) d->c->skip_loop_filter = AVDISCARD_NONREF;
    if (avcodec_open2(d->c, x, 0) >= 0) return (intptr_t)d; bad: Java_io_github_moondisc_SoftVideo_close(e, z, (intptr_t)d); return 0;
}
/* One picture in; len 0 = no more. skip: leave out pictures nothing depends on. */
J(jint, send)(JNIEnv *e, jclass z, jlong h, jobject buf, jint len, jlong pts, jboolean skip) {
    V *d = (V *)(intptr_t)h; if (!len) return avcodec_send_packet(d->c, 0); d->c->skip_frame = skip ? AVDISCARD_NONREF : AVDISCARD_DEFAULT; if (av_new_packet(d->k, len) < 0) return -1; memcpy(d->k->data, (*e)->GetDirectBufferAddress(e, buf), len); d->k->pts = pts; int r = avcodec_send_packet(d->c, d->k); av_packet_unref(d->k); return r;
}
/* 1 = a picture was put in out (Y, U, V without gaps); 0 = more input needed; -1 = the end. info: time stamp, width, height */
J(jint, take)(JNIEnv *e, jclass z, jlong h, jobject out, jlongArray inf) {
    V *d = (V *)(intptr_t)h; int r = avcodec_receive_frame(d->c, d->f); if (r == AVERROR_EOF) return -1; if (r < 0) return 0; AVFrame *f = d->f; int w = f->width & ~1, q = f->height & ~1; if (f->format != AV_PIX_FMT_YUV420P || (*e)->GetDirectBufferCapacity(e, out) < (jlong)w * q * 3 / 2) { av_frame_unref(f); return 0; }
    uint8_t *o = (*e)->GetDirectBufferAddress(e, out); for (int p = 0; p < 3; p++) { int cw = p ? w / 2 : w, ch = p ? q / 2 : q; uint8_t *s = f->data[p]; for (int y = 0; y < ch; y++, s += f->linesize[p], o += cw) memcpy(o, s, cw); } jlong i[3] = {f->pts == AV_NOPTS_VALUE ? -1 : f->pts, w, q}; (*e)->SetLongArrayRegion(e, inf, 0, 3, i); av_frame_unref(f); return 1;
}
J(void, flush)(JNIEnv *e, jclass z, jlong h) { avcodec_flush_buffers(((V *)(intptr_t)h)->c); }
