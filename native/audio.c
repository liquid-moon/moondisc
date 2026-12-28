// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
/* Blu-ray and DVD audio decoding: FFmpeg's decoders behind four JNI calls. */
#include <jni.h>
#include <string.h>
#include "libavcodec/avcodec.h"
#include "libavutil/channel_layout.h"
#include "libavutil/mem.h"
#ifdef ANDROID_LIBC
extern int *__errno(void); int *__errno_location(void) { return __errno(); }
int bcmp(const void *a, const void *b, size_t n) { return memcmp(a, b, n); }
#if defined(__arm__) || defined(__i386__) /* only used for clocks and dates, which decoding does not need; the 32-bit system library has them under other names */
int __clock_gettime64(int a, void *b) { return -1; } int __gettimeofday_time64(void *a, void *b) { return -1; } void *__gmtime64_r(void *a, void *b) { return 0; } void *__localtime64_r(void *a, void *b) { return 0; } long long __mktime64(void *a) { return -1; } int __nanosleep_time64(void *a, void *b) { return -1; }
#endif
#endif
typedef struct { AVCodecContext *c; AVCodecParserContext *p; AVFrame *f; AVPacket *k; int stereo; jshort pcm[1 << 18]; } D;
static void quiet(void *a, int l, const char *f, va_list v) { }
#define J(r, n) JNIEXPORT r JNICALL Java_io_github_moondisc_AudioDecoder_##n
J(void, close)(JNIEnv *e, jclass z, jlong h) { D *d = (D *)(intptr_t)h; if (!d) return; av_parser_close(d->p); avcodec_free_context(&d->c); av_frame_free(&d->f); av_packet_free(&d->k); av_free(d); }
J(jlong, open)(JNIEnv *e, jclass z, jint type, jboolean stereo) {
    int id = type == 0x80 ? AV_CODEC_ID_PCM_BLURAY : type == 0x81 ? AV_CODEC_ID_AC3 : type == 0x83 ? AV_CODEC_ID_TRUEHD : type == 0x84 ? AV_CODEC_ID_EAC3 : type == 0x82 || type == 0x85 || type == 0x86 ? AV_CODEC_ID_DTS : type == 0xA0 ? AV_CODEC_ID_PCM_DVD : type == 3 ? AV_CODEC_ID_MP2 : 0; const AVCodec *x = avcodec_find_decoder(id); D *d;
    av_log_set_callback(quiet); if (!x || !(d = av_mallocz(sizeof *d))) return 0; d->stereo = stereo; d->c = avcodec_alloc_context3(x); d->f = av_frame_alloc(); d->k = av_packet_alloc(); if (id != AV_CODEC_ID_PCM_BLURAY && id != AV_CODEC_ID_PCM_DVD) d->p = av_parser_init(id);
    if (!d->c || !d->f || !d->k || avcodec_open2(d->c, x, 0) < 0) { Java_io_github_moondisc_AudioDecoder_close(e, z, (intptr_t)d); return 0; } return (intptr_t)d;
}
static inline int sat(float v) { v *= 32768.f; return v > 32767.f ? 32767 : v < -32768.f ? -32768 : (int)v; }
static float at(AVFrame *f, int ch, int i, int nc) {
    switch (f->format) { case AV_SAMPLE_FMT_FLTP: return ((float *)f->extended_data[ch])[i]; case AV_SAMPLE_FMT_S32P: return ((int32_t *)f->extended_data[ch])[i] * (1 / 2147483648.f); case AV_SAMPLE_FMT_S16P: return ((int16_t *)f->extended_data[ch])[i] * (1 / 32768.f);
        case AV_SAMPLE_FMT_FLT: return ((float *)f->data[0])[i * nc + ch]; case AV_SAMPLE_FMT_S32: return ((int32_t *)f->data[0])[i * nc + ch] * (1 / 2147483648.f); case AV_SAMPLE_FMT_S16: return ((int16_t *)f->data[0])[i * nc + ch] * (1 / 32768.f); } return 0;
}
/* Decodes one packet; appends samples at o; returns the new count of shorts. */
static int one(D *d, int64_t pts, jshort *o, int n, int max, jlong *info) {
    d->k->pts = pts; int r = avcodec_send_packet(d->c, d->k); if (r < 0) return n;
    while (avcodec_receive_frame(d->c, d->f) >= 0) {
        AVFrame *f = d->f; int nc = f->ch_layout.nb_channels, out = d->stereo && nc > 2 ? 2 : nc; if (nc < 1 || nc > 8 || n + f->nb_samples * out > max || info[1] && (info[1] != out || info[2] != f->sample_rate)) { av_frame_unref(f); continue; }
        if (!info[1]) { info[1] = out; info[2] = f->sample_rate; info[3] = f->ch_layout.order == AV_CHANNEL_ORDER_NATIVE ? f->ch_layout.u.mask : 0; info[4] = nc; info[0] = f->pts == AV_NOPTS_VALUE ? -1 : f->pts - (jlong)(n / out) * 90000 / f->sample_rate; }
        if (out == nc) for (int i = 0; i < f->nb_samples; i++) for (int c = 0; c < nc; c++) o[n++] = sat(at(f, c, i, nc));
        else { float l[8], q[8]; for (int c = 0; c < nc; c++) { int k = av_channel_layout_channel_from_index(&f->ch_layout, c); l[c] = q[c] = 0; switch (k) { case AV_CHAN_FRONT_LEFT: l[c] = .65f; break; case AV_CHAN_FRONT_RIGHT: q[c] = .65f; break; case AV_CHAN_FRONT_CENTER: l[c] = q[c] = .46f; break; case AV_CHAN_LOW_FREQUENCY: l[c] = q[c] = .2f; break; case AV_CHAN_SIDE_LEFT: case AV_CHAN_BACK_LEFT: case AV_CHAN_FRONT_LEFT_OF_CENTER: l[c] = .46f; break; case AV_CHAN_SIDE_RIGHT: case AV_CHAN_BACK_RIGHT: case AV_CHAN_FRONT_RIGHT_OF_CENTER: q[c] = .46f; break; case AV_CHAN_BACK_CENTER: l[c] = q[c] = .33f; break; default: break; } }
            for (int i = 0; i < f->nb_samples; i++) { float a = 0, b = 0; for (int c = 0; c < nc; c++) { float s = at(f, c, i, nc); a += s * l[c]; b += s * q[c]; } o[n++] = sat(a); o[n++] = sat(b); } }
        av_frame_unref(f);
    } return n;
}
/* info: time stamp of the first sample (90 kHz, -1 unknown), channels, sample rate, channel mask, channels on the disc */
J(jint, decode)(JNIEnv *e, jclass z, jlong h, jbyteArray in, jint from, jint len, jlong pts, jshortArray out, jlongArray inf) {
    D *d = (D *)(intptr_t)h; jlong info[5] = {-1, 0, 0, 0, 0}; if (!d || len <= 0) return 0; uint8_t *b = av_malloc(len + AV_INPUT_BUFFER_PADDING_SIZE); if (!b) return 0; (*e)->GetByteArrayRegion(e, in, from, len, (jbyte *)b); memset(b + len, 0, AV_INPUT_BUFFER_PADDING_SIZE);
    int max = (*e)->GetArrayLength(e, out), n = 0; jshort *o = d->pcm; if (max > 1 << 18) max = 1 << 18;
    if (!d->p) { d->k->data = b; d->k->size = len; n = one(d, pts < 0 ? AV_NOPTS_VALUE : pts, o, n, max, info); }
    else for (int q = 0, idle = 0; q < len && idle < 4; ) { uint8_t *x; int s, r = av_parser_parse2(d->p, d->c, &x, &s, b + q, len - q, q ? AV_NOPTS_VALUE : pts < 0 ? AV_NOPTS_VALUE : pts, AV_NOPTS_VALUE, 0); if (r > 0) { q += r; idle = 0; } else idle++; if (s > 0) { uint8_t *w = av_malloc(s + AV_INPUT_BUFFER_PADDING_SIZE); if (!w) break; memcpy(w, x, s); memset(w + s, 0, AV_INPUT_BUFFER_PADDING_SIZE); d->k->data = w; d->k->size = s; n = one(d, d->p->pts, o, n, max, info); av_free(w); } }
    d->k->data = 0; d->k->size = 0; if (n) (*e)->SetShortArrayRegion(e, out, 0, n, o); (*e)->SetLongArrayRegion(e, inf, 0, 5, info); av_free(b); return n;
}
