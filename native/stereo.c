// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
/* Both eyes of a 3D Blu-ray (MVC), decoded by edge264; five JNI calls. */
#include <jni.h>
#include <stdlib.h>
#include <string.h>
#include "edge264.h"
#ifdef ANDROID_LIBC
extern int *__errno(void); int *__errno_location(void) { return __errno(); }
void *aligned_alloc(size_t a, size_t n) { void *p; return posix_memalign(&p, a < sizeof p ? sizeof p : a, n) ? 0 : p; } /* the system has it only from Android 9 on */
#if defined(__arm__) || defined(__i386__)
extern int old_clock(int, long *) __asm__("clock_gettime"); int __clock_gettime64(int a, long long *b) { long t[2]; int r = old_clock(a, t); b[0] = t[0]; ((long *)b)[2] = t[1]; ((long *)b)[3] = 0; return r; }
#endif
#endif
typedef struct { Edge264Decoder *d; Edge264Settings s; uint8_t *b; size_t cap, n, at; int ended; jlong pts[256]; unsigned turn; } S;
#define J(r, n) JNIEXPORT r JNICALL Java_io_github_moondisc_Stereo_##n
J(jlong, open)(JNIEnv *e, jclass z, jint threads) { S *s = calloc(1, sizeof *s); if (!s) return 0; s->s.n_threads = threads; s->s.min_reorder_depth = -1; if (edge264_open(&s->d, &s->s)) { free(s); return 0; } return (intptr_t)s; }
J(void, close)(JNIEnv *e, jclass z, jlong h) { S *s = (S *)(intptr_t)h; if (!s) return; edge264_close(&s->d); free(s->b); free(s); }
/* After a jump: a fresh decoder, nothing from before. */
J(void, flush)(JNIEnv *e, jclass z, jlong h) { S *s = (S *)(intptr_t)h; edge264_close(&s->d); edge264_open(&s->d, &s->s); s->n = s->at = 0; s->ended = 0; }
/* Feeds what is waiting. 1 = pictures must be taken first, then call again without data. */
static int feed(S *s) {
    while (s->at < s->n) { size_t p = s->at, l = edge264_find_start_code(s->b + p, s->n - p, 0), x = l; if (l > s->n - p) x = l = s->n - p; while (x > 0 && s->b[p + x - 1] == 0) x--; if (x > 0) { int r = edge264_decode_nal(s->d, s->b + p, x, 0, (void *)(uintptr_t)(s->turn % 256 + 1)); if (r == EDGE264_FULL || r == EDGE264_DRAINFORMAT || r == EDGE264_WOULDBLOCK) return 1; if (r == EDGE264_NOMEM || r == EDGE264_BADPARAM) { s->at = s->n; return -r; } } s->at = p + l + 3; }
    if (s->n) { edge264_end_access_unit(s->d); s->n = s->at = 0; } return 0;
}
/* One picture time: the first eye's data followed by the second's. len 0 = no more; -1 = go on with what is waiting. */
J(jint, send)(JNIEnv *e, jclass z, jlong h, jobject buf, jint len, jlong pts) {
    S *s = (S *)(intptr_t)h; if (len == 0) { edge264_end_stream(s->d); s->ended = 1; return 0; } if (len > 0) { if (s->cap < (size_t)len + 64) { free(s->b); s->cap = len * 3 / 2 + 64; if (!(s->b = malloc(s->cap))) { s->cap = 0; return -8; } } memcpy(s->b, (*e)->GetDirectBufferAddress(e, buf), len); memset(s->b + len, 0, 64); s->n = len; s->turn++; s->pts[s->turn % 256] = pts; size_t p = edge264_find_start_code(s->b, len, 0); s->at = p + 3; } return feed(s);
}
/* A damaged film can leave one eye without a picture: that one stays black. */
static uint8_t *plane(uint8_t *o, const uint8_t *s, int stride, int w, int h, int none) { if (!s) { memset(o, none, (size_t)w * h); return o + (size_t)w * h; } for (int y = 0; y < h; y++, s += stride, o += w) memcpy(o, s, w); return o; }
/* 1 = a picture was put in out: Y, U, V of the first eye, then of the second; 0 = more input needed; -1 = the end. info: time stamp, width, height, 1 when both eyes are there */
J(jint, take)(JNIEnv *e, jclass z, jlong h, jobject out, jlongArray inf) {
    S *s = (S *)(intptr_t)h; Edge264Frame f; int r = edge264_get_frame(s->d, &f); if (r) return s->ended && r == EDGE264_NOFRAME ? -1 : 0; int w = f.fmt.width & ~1, q = f.fmt.height & ~1, two = f.fmt.is_mvc && f.samples_mvc[0]; if ((*e)->GetDirectBufferCapacity(e, out) < (jlong)w * q * 3) return 0;
    uint8_t *o = (*e)->GetDirectBufferAddress(e, out); for (int v = 0; v <= two; v++) { const uint8_t **p = v ? f.samples_mvc : f.samples; o = plane(o, p[0], f.fmt.stride_luma, w, q, 16); o = plane(o, p[1], f.fmt.stride_chroma, w / 2, q / 2, 128); o = plane(o, p[2], f.fmt.stride_chroma, w / 2, q / 2, 128); } uintptr_t i = (uintptr_t)f.frame_ref; jlong x[4] = {i ? s->pts[i - 1] : -1, w, q, two}; (*e)->SetLongArrayRegion(e, inf, 0, 4, x); return 1;
}
