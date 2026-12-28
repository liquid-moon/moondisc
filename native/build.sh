#!/bin/bash
# SPDX-License-Identifier: LGPL-2.1-or-later
# Builds libmoonaudio.so, libmoonvideo.so and libmoonstereo.so for every processor type.
#   pip install ziglang==0.17.1      (the C compiler)
#   JAVA_HOME=/path/to/jdk native/build.sh [work folder] [arm64 arm32 x86_64 x86 host]
# "host" builds the libraries for this Linux PC, which the tests in tests/ can use.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd); work=${1:-$here/build}; shift || true; list=${*:-arm64 arm32 x86_64 x86}
mkdir -p "$work"; work=$(cd "$work" && pwd); cd "$work"
FFMPEG=bfc1195a2bc9b3d88cd4d1fddfb23193a6ef08ee     # tag n7.1.6
EDGE264=9a9c72eabdd942f5a58df7f5230c3e4b89f21644
jni=${JAVA_HOME:?set JAVA_HOME to a JDK}/include
fetch() { [ "$(cat "$1/.ready" 2>/dev/null)" = "$3" ] && return; rm -rf "$1"; mkdir -p "$1"; git -C "$1" init -q; git -C "$1" fetch -q --depth 1 "$2" "$3"; git -C "$1" -c advice.detachedHead=false checkout -q FETCH_HEAD; echo "$3" > "$1/.ready"; }
fetch ffmpeg https://github.com/FFmpeg/FFmpeg $FFMPEG
fetch edge264 https://github.com/tvlabs/edge264 $EDGE264
[ -f ffmpeg/.patched ] || { git -C ffmpeg apply "$here/ffmpeg-fixes.patch"; touch ffmpeg/.patched; }   # repairs of later versions that 7.1.6 lacks
[ -f edge264/.patched ] || { git -C edge264 apply "$here/edge264-wait.patch"; touch edge264/.patched; }   # no endless waiting on damaged films
for t in cc ar ranlib; do printf '#!/bin/sh\nexec python3 -m ziglang %s "$@"\n' $t > z$t; chmod +x z$t; done
: > empty.zig; : > empty.c

# ffmpeg <folder> <arch> <target> <flags...>
ffmpeg() {
    local d=$1 arch=$2 target=$3; shift 3; mkdir -p "$d"
    ( cd "$d"; ../ffmpeg/configure --cc="$work/zcc -target $target" --ld="$work/zcc -target $target" --ar="$work/zar" --ranlib="$work/zranlib" --arch=$arch --target-os=linux --enable-cross-compile \
        --disable-everything --disable-programs --disable-doc --disable-avdevice --disable-avformat --disable-avfilter --disable-swscale --disable-swresample --disable-network --disable-pthreads \
        --disable-autodetect --disable-debug --enable-pic --disable-linux-perf --disable-iconv "$@" > configure.log 2>&1 || { tail -20 configure.log; exit 1; }
      make -j"$(nproc)" libavcodec/libavcodec.a libavutil/libavutil.a > make.log 2>&1 || { grep -i error make.log | head; exit 1; } )
}
# link <output> <target> <objects and archives...>
link() {
    local out=$1 target=$2; shift 2
    ./zcc -target $target -shared -nostdlib -s -Wl,-soname,"$(basename "$out")" -Wl,-z,max-page-size=16384 -Wl,--gc-sections -Wl,--version-script="$here/exports.map" -Wl,-Bsymbolic -Wl,--no-as-needed \
        "$@" -Wl,--allow-shlib-undefined -Wl,-z,undefs -o "$out"
}
for a in $list; do
    v=; stereo=; extra=; af=; vf=; so=
    case $a in
        arm64)  abi=arm64-v8a;   arch=aarch64; t=aarch64-linux-musl; af=--disable-asm ;;
        arm32)  abi=armeabi-v7a; arch=arm;     t="arm-linux-musleabi -mcpu=generic+v7a+vfp3d16"; v="arm-linux-musleabi -mcpu=generic+v7a+neon+vfp3"; af=--disable-asm; vf="--enable-neon --enable-armv6 --enable-armv6t2 --enable-vfp --disable-thumb" ;;
        x86_64) abi=x86_64;      arch=x86_64;  t=x86_64-linux-musl; stereo="$t -mcpu=x86_64_v2"; af=--disable-x86asm; vf="--disable-x86asm --disable-inline-asm" ;;
        x86)    abi=x86;         arch=x86_32;  t="x86-linux-musl -mcpu=i686+sse2+ssse3"; stereo="x86-linux-musl -mcpu=i686+sse2+ssse3+sse4_1"; af="--disable-x86asm --disable-inline-asm"; vf=$af ;;
        host)   abi=host;        arch=x86_64;  t=x86_64-linux-musl; stereo="$t -mcpu=x86_64_v2"; af=--disable-x86asm; vf="--disable-x86asm --disable-inline-asm"; so=.6 ;;
        *) echo "unknown: $a"; exit 1 ;;
    esac
    v=${v:-$t}; stereo=${stereo:-$v}; out=$work/out/$abi; o=$work/obj/$a; mkdir -p "$out" "$o"; echo "== $a"
    c="-fPIC -fno-sanitize=all -I$jni -I$jni/linux"; [ $a = host ] || c="$c -DANDROID_LIBC"
    # Android's libc and libm are only named here; the phone brings its own.
    for l in c m; do ./zcc -target $t -shared -nostdlib -Wl,-soname,lib$l.so$so empty.c -o "$o/lib$l.so"; done
    help=
    case $a in
        arm32|arm64) python3 -m ziglang build-lib empty.zig -static -fcompiler-rt -OReleaseFast -fPIC -target ${t%% *} -femit-bin="$o/libhelp.a"; help=$o/libhelp.a ;;
        x86) ./zcc -target $t -O2 -fPIC -fno-sanitize=all -c "$here/div64.c" -o "$o/div64.o"; help=$o/div64.o ;;
    esac
    ffmpeg audio_$a $arch "$t" --enable-small --disable-runtime-cpudetect --enable-decoder=ac3,eac3,truehd,mlp,dca,pcm_bluray,pcm_dvd,mp2float --enable-parser=ac3,mlp,dca,mpegaudio $af
    ./zcc -target $t -O2 $c -Iaudio_$a -Iffmpeg -c "$here/audio.c" -o "$o/audio.o"
    link "$out/libmoonaudio.so" "$t" "$o/audio.o" audio_$a/libavcodec/libavcodec.a audio_$a/libavutil/libavutil.a $help "$o/libc.so" "$o/libm.so"
    ffmpeg video_$a $arch "$v" --optflags=-O3 --enable-decoder=vc1,mpeg2video --enable-parser=vc1,mpegvideo $vf
    ./zcc -target $v -O2 $c -Ivideo_$a -Iffmpeg -c "$here/video.c" -o "$o/video.o"
    link "$out/libmoonvideo.so" "$v" "$o/video.o" video_$a/libavcodec/libavcodec.a video_$a/libavutil/libavutil.a $help "$o/libc.so" "$o/libm.so"
    ./zcc -target $stereo -O3 $c -fvisibility=hidden -Wno-initializer-overrides -DEDGE264_BUILD -Iedge264 -Iedge264/src -c edge264/src/edge264.c -o "$o/edge264.o"
    ./zcc -target $stereo -O2 $c -Iedge264 -c "$here/stereo.c" -o "$o/stereo.o"
    link "$out/libmoonstereo.so" "$stereo" "$o/stereo.o" "$o/edge264.o" $help "$o/libc.so" "$o/libm.so"
    if [ $a != host ]; then to=$here/../app/src/main/jniLibs/$abi; mkdir -p "$to"; cp "$out"/*.so "$to/"; fi
    ls -l "$out"
done
