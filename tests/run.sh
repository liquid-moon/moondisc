#!/bin/bash
# SPDX-License-Identifier: LGPL-2.1-or-later
# Runs the tests that need no phone and no disc.
#   ANDROID_JAR=$ANDROID_HOME/platforms/android-37/android.jar tests/run.sh [regular font] [bold font] [folder for pictures]
# The fonts must cover Chinese, Japanese and Korean, for example Noto Sans CJK (package fonts-noto-cjk).
set -e; bash "$(dirname "$0")/converter.sh"
cd "$(dirname "$0")"; app=../app/src/main; out=$(mktemp -d); mkdir "$out/app" "$out/tests"
regular=${1:-/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc}; bold=${2:-/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc}
javac -nowarn -Xlint:none -encoding UTF-8 -cp "${ANDROID_JAR:?set ANDROID_JAR}" -d "$out/app" $(find $app/java/io $app/java/bdjrt $app/java/com $app/java/org $app/java/javax -name '*.java')
javac -nowarn -encoding UTF-8 -cp "$out/app" -d "$out/tests" io/github/moondisc/*.java android/media/*.java
java -cp "$out/tests:$out/app" io.github.moondisc.OldTest "$out/app"
java -cp "$out/tests:$out/app" io.github.moondisc.LinkTest
java -cp "$out/tests:$out/app" io.github.moondisc.PlanesTest
java -cp "$out/tests:$out/app" io.github.moondisc.RawTest
java -cp "$out/tests:$out/app" io.github.moondisc.OutputTest
java -cp "$out/tests:$out/app" io.github.moondisc.VcdTest
java -cp "$out/tests:$out/app" io.github.moondisc.DriveTest
java -Xmx160m -cp "$out/tests:$out/app" io.github.moondisc.BrokenTest 1000   # damaged discs; with a larger number it tries more
mkdir "$out/disc"; javac -nowarn -Xlint:none -source 8 -target 8 -encoding UTF-8 -d "$out/disc" disc/*.java
java -cp "$out/tests:$out/app" io.github.moondisc.FenceTest "$out/disc"
java -Djava.awt.headless=true -cp "$out/tests:$out/app" io.github.moondisc.UiTest $app/res "$regular" "$bold" ${3:+"$3"}
