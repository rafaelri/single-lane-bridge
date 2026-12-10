#!/usr/bin/env bash
# Downloads the third-party files we serve ourselves and verifies them against SHA256SUMS.
# If a SHA256SUMS file is missing it is created (first vendoring); afterwards it is the source of truth.
set -euo pipefail
cd "$(dirname "$0")/../vendor"

fetch() { # dir url
    local dir=$1 url=$2
    curl -fsSL -o "$dir/$(basename "$url")" "$url"
}

# The compiler itself (compiler.wasm etc.) is built from source: see scripts/build-teavm-javac.sh.
# teavm-javac has no LICENSE file (its sources carry Apache-2.0 headers): ship TeaVM's Apache-2.0 text
fetch teavm-javac https://raw.githubusercontent.com/konsoletyper/teavm/master/LICENSE
( cd teavm-javac && sha256sum -c --quiet SHA256SUMS )

fetch fontawesome https://cdnjs.cloudflare.com/ajax/libs/font-awesome/6.7.2/webfonts/fa-solid-900.woff2
fetch fontawesome https://raw.githubusercontent.com/FortAwesome/Font-Awesome/6.x/LICENSE.txt

for dir in fontawesome; do
    ( cd "$dir"
      if [ -f SHA256SUMS ]; then
          sha256sum -c --quiet SHA256SUMS
      else
          sha256sum $(ls | grep -v -e SHA256SUMS -e SOURCE.md) > SHA256SUMS
          echo "created $dir/SHA256SUMS"
      fi )
done
echo "vendor files OK"
