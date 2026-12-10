#!/usr/bin/env bash
# Builds the Java modules and assembles the static site in _site/.
set -euo pipefail
cd "$(dirname "$0")/.."
mvn -B -q package
rm -rf _site
mkdir -p _site/teavm _site/fonts
cp -r web/. _site/
cp vendor/teavm-javac/compiler.wasm vendor/teavm-javac/compiler.wasm-runtime.js \
   vendor/teavm-javac/compile-classlib-teavm.bin vendor/teavm-javac/runtime-classlib-teavm.bin _site/teavm/
cp vendor/fontawesome/fa-solid-900.woff2 _site/fonts/
cp sim/target/sim.jar _site/sim.jar
if [ -f checker/target/checker/checker.js ]; then cp checker/target/checker/checker.js _site/checker.js; fi
VERSION=$(git rev-parse --short HEAD 2>/dev/null || echo dev)
if [ -n "$(git status --porcelain 2>/dev/null)" ]; then VERSION="$VERSION-$(date +%s)"; fi
sed -i "s/__VERSION__/$VERSION/g" _site/index.html
echo "Site ready in _site/ (version $VERSION)"
