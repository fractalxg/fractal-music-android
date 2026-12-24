#!/usr/bin/env bash
set -euo pipefail
mkdir -p evidence
pkg=io.github.fractalxg.music.debug
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell input keyevent 82
adb shell am start -W -S -n "$pkg/io.github.fractalxg.music.MainActivity" | tee evidence/launch.txt
adb shell am force-stop "$pkg"
adb shell am instrument -w "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee evidence/instrumentation.txt
for file in inicio.png compartilhar.png mural.png mural-compacto.png retrospectiva.png artista.png ranking.png analises.png diagnostico.png metrics.txt; do
    adb exec-out run-as "$pkg" cat "files/$file" > "evidence/$file" || true
done
grep -Fq 'OK (1 test)' evidence/instrumentation.txt
grep -q '^TotalTime:' evidence/launch.txt
grep -q '^activity_to_content_ms=' evidence/metrics.txt
grep -q '^pss_kib=' evidence/metrics.txt
python3 - <<'PY'
import glob,struct
for path in glob.glob("evidence/*.png"):
    data=open(path,"rb").read()
    assert data.startswith(b'\x89PNG\r\n\x1a\n') and b'IEND' in data[-16:],path
    w,h=struct.unpack(">II",data[16:24])
    assert w>=320 and h>=480,path
PY
cat evidence/metrics.txt
