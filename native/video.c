// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
/* Pictures decoded by FFmpeg: VC-1, which many devices cannot decode, and the MPEG-2 of DVDs. */
#include <jni.h>
#include <stdlib.h>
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

/* ---- DVD: MPEG-1 and MPEG-2, with the interlaced pictures put together */
#undef J
#define J(r, n) JNIEXPORT r JNICALL Java_io_github_moondisc_SoftVideo_##n##Dvd
typedef struct {
    AVCodecContext *c; AVCodecParserContext *p; AVFrame *f, *last; AVPacket *k;
    uint8_t *in; int size, room, at; /* what is still to be cut into pictures */
    int64_t pts, next; int first, ending, drained, stop;
} M;
static AVCodecContext *mpeg(void) {
    const AVCodec *x = avcodec_find_decoder(AV_CODEC_ID_MPEG2VIDEO); AVCodecContext *c = x ? avcodec_alloc_context3(x) : 0;
    if (c && avcodec_open2(c, x, 0) < 0) avcodec_free_context(&c);
    return c;
}
static void fresh(M *d) { if (d->p) av_parser_close(d->p); d->p = av_parser_init(AV_CODEC_ID_MPEG2VIDEO); d->size = d->at = d->ending = d->drained = d->stop = 0; d->next = AV_NOPTS_VALUE; av_frame_unref(d->last); }
J(void, close)(JNIEnv *e, jclass z, jlong h) { M *d = (M *)(intptr_t)h; if (!d) return; if (d->p) av_parser_close(d->p); avcodec_free_context(&d->c); av_frame_free(&d->f); av_frame_free(&d->last); av_packet_free(&d->k); av_free(d->in); av_free(d); }
J(jlong, open)(JNIEnv *e, jclass z) {
    av_log_set_callback(quiet); M *d = av_mallocz(sizeof *d); if (!d) return 0;
    d->c = mpeg(); d->f = av_frame_alloc(); d->last = av_frame_alloc(); d->k = av_packet_alloc();
    if (d->c && d->f && d->last && d->k) { fresh(d); if (d->p) return (intptr_t)d; }
    Java_io_github_moondisc_SoftVideo_closeDvd(e, z, (intptr_t)d); return 0;
}
/* Only keeps the data; the work is done in take. len 0 = no more. */
J(jint, send)(JNIEnv *e, jclass z, jlong h, jobject buf, jint len, jlong pts, jboolean skip) {
    M *d = (M *)(intptr_t)h; d->c->skip_frame = skip ? AVDISCARD_NONREF : AVDISCARD_DEFAULT;
    if (!len) { d->ending = 1; return 0; }
    int left = d->size - d->at; if (left < 0) left = 0;
    if (left + len + AV_INPUT_BUFFER_PADDING_SIZE > d->room) { int n = (left + len) * 2 + 4096; uint8_t *b = av_malloc(n); if (!b) return -1; if (left) memcpy(b, d->in + d->at, left); av_free(d->in); d->in = b; d->room = n; }
    else if (left) memmove(d->in, d->in + d->at, left);
    memcpy(d->in + left, (*e)->GetDirectBufferAddress(e, buf), len); memset(d->in + left + len, 0, AV_INPUT_BUFFER_PADDING_SIZE);
    d->size = left + len; d->at = 0; d->pts = pts; d->first = 1; return 0;
}
/* Fills the lines of the second field: kept where the picture is still, made from the lines around where the two fields show different moments. */
static void weave(uint8_t *o, const uint8_t *s, int ls, const uint8_t *q, int lq, int w, int h, int keep) {
    for (int y = 0; y < h; y++, o += w, s += ls, q = q ? q + lq : 0) {
        if ((y & 1) == keep || y == 0 || y == h - 1) { memcpy(o, s, w); continue; }
        const uint8_t *a = s - ls, *b = s + ls;
        for (int x = 0; x < w; x++) {
            int c = s[x], u = a[x], v = b[x], comb = (c - u) * (c - v), move = q ? abs(c - q[x]) : 255;
            o[x] = comb > 60 && move > 6 ? (u + v + 1) >> 1 : c;
        }
    }
}
J(jint, take)(JNIEnv *e, jclass z, jlong h, jobject out, jlongArray inf) {
    M *d = (M *)(intptr_t)h;
    for (;;) {
        int r = avcodec_receive_frame(d->c, d->f);
        if (r >= 0) {
            AVFrame *f = d->f; int w = f->width & ~1, q = f->height & ~1;
            if (f->format != AV_PIX_FMT_YUV420P || (f->flags & AV_FRAME_FLAG_CORRUPT) && !(f->flags & AV_FRAME_FLAG_KEY) || (*e)->GetDirectBufferCapacity(e, out) < (jlong)w * q * 3 / 2) { av_frame_unref(f); continue; }
            uint8_t *o = (*e)->GetDirectBufferAddress(e, out); int lace = (f->flags & AV_FRAME_FLAG_INTERLACED) != 0, keep = (f->flags & AV_FRAME_FLAG_TOP_FIELD_FIRST) ? 0 : 1, same = d->last->data[0] && d->last->width == f->width && d->last->height == f->height;
            for (int p = 0; p < 3; p++) {
                int cw = p ? w / 2 : w, ch = p ? q / 2 : q; uint8_t *s = f->data[p];
                if (lace) weave(o, s, f->linesize[p], same ? d->last->data[p] : 0, same ? d->last->linesize[p] : 0, cw, ch, keep), o += cw * ch;
                else for (int y = 0; y < ch; y++, s += f->linesize[p], o += cw) memcpy(o, s, cw);
            }
            AVRational t = d->c->framerate; int64_t step = t.num > 0 ? 500000LL * (2 + f->repeat_pict) * t.den / t.num : 40000, at = f->pts != AV_NOPTS_VALUE ? f->pts : d->next;
            d->next = at == AV_NOPTS_VALUE ? at : at + step;
            jlong i[4] = {at == AV_NOPTS_VALUE ? -1 : at, w, q, 0}; (*e)->SetLongArrayRegion(e, inf, 0, 4, i);
            av_frame_unref(d->last); av_frame_move_ref(d->last, f);
            if (at == AV_NOPTS_VALUE) continue;
            return 1;
        }
        if (r == AVERROR_EOF) return -1;
        /* The end of a sequence: without this the last picture, often a still menu, would only come out with the next one. */
        if (d->stop) { static const uint8_t end[4] = {0, 0, 1, 0xB7}; d->stop = 0; if (av_new_packet(d->k, 4) >= 0) { memcpy(d->k->data, end, 4); avcodec_send_packet(d->c, d->k); av_packet_unref(d->k); } continue; }
        uint8_t *x = 0; int s = 0;
        if (d->at < d->size) { int n = av_parser_parse2(d->p, d->c, &x, &s, d->in + d->at, d->size - d->at, d->first ? d->pts : AV_NOPTS_VALUE, AV_NOPTS_VALUE, 0); d->first = 0; if (n <= 0 && s <= 0) d->at = d->size; else d->at += n; }
        else if (d->ending && !d->drained) { av_parser_parse2(d->p, d->c, &x, &s, 0, 0, AV_NOPTS_VALUE, AV_NOPTS_VALUE, 0); d->drained = 1; if (s <= 0) { avcodec_send_packet(d->c, 0); d->drained = 2; continue; } }
        else if (d->drained == 1) { avcodec_send_packet(d->c, 0); d->drained = 2; continue; }
        else return 0;
        if (s <= 0) continue;
        d->stop = s >= 4 && x[s - 4] == 0 && x[s - 3] == 0 && x[s - 2] == 1 && x[s - 1] == 0xB7;
        if (av_new_packet(d->k, s) < 0) return 0;
        memcpy(d->k->data, x, s); d->k->pts = d->p->pts; avcodec_send_packet(d->c, d->k); av_packet_unref(d->k);
    }
}
J(void, flush)(JNIEnv *e, jclass z, jlong h) { M *d = (M *)(intptr_t)h; avcodec_flush_buffers(d->c); fresh(d); }
