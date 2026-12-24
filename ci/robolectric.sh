#!/usr/bin/env bash
set -euo pipefail
dest="${1:?Informe a pasta de destino}"
mkdir -p "$dest"
while read -r digest file; do
    version=${file#android-all-instrumented-}
    path="org/robolectric/android-all-instrumented/${version%.jar}/$file"
    valid() { printf '%s  %s\n' "$digest" "$1" | sha512sum --check --status; }
    if [[ -f "$dest/$file" ]] && valid "$dest/$file"; then continue; fi
    for repo in https://maven-central.storage-download.googleapis.com/maven2 https://repo.maven.apache.org/maven2; do
        if curl -fsSL --retry 2 --max-time 150 "$repo/$path" -o "$dest/$file.part" && valid "$dest/$file.part"; then
            mv "$dest/$file.part" "$dest/$file"
            break
        fi
    done
    valid "$dest/$file"
done < ci/robolectric.sha512
