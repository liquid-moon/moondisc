#!/bin/bash
# SPDX-License-Identifier: LGPL-2.1-or-later
# Converted disc programs are kept over updates of the app. When the conversion or its rules change, Converter.VERSION
# must rise, or programs converted before would go on with the old rules. After raising it: tests/converter.sh --write
set -e
cd "$(dirname "$0")"; j=../app/src/main/java
v=$(sed -n 's/.*static final int VERSION = \([0-9]*\);.*/\1/p' $j/io/github/moondisc/Converter.java)
sum=$(cat $j/io/github/moondisc/Converter.java $j/org/videolan/Fence.java | tr -d '\r' | sha256sum | cut -d' ' -f1)
read -r ov osum < converter.sum || true
if [ "$1" = --write ]; then [ "$v" != "$ov" ] || [ "$sum" = "$osum" ] || { echo "raise Converter.VERSION first"; exit 1; }; echo "$v $sum" > converter.sum; exit; fi
[ "$v $sum" = "$ov $osum" ] || { echo "FAIL Converter.java or Fence.java changed: raise Converter.VERSION, then run tests/converter.sh --write"; exit 1; }
echo "ok   converter version $v matches its rules"
