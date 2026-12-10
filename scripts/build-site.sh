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
cp checker/target/checker/checker.js _site/checker.js
# licences travel with the binaries and the font (web/licenses/index.html links to these)
cp vendor/teavm-javac/LICENSE _site/licenses/TeaVM-Apache-2.0.txt
cp vendor/teavm-javac/openjdk/LICENSE _site/licenses/OpenJDK-LICENSE.txt
cp vendor/teavm-javac/openjdk/ASSEMBLY_EXCEPTION _site/licenses/OpenJDK-ASSEMBLY_EXCEPTION.txt
cp vendor/teavm-javac/openjdk/ADDITIONAL_LICENSE_INFO _site/licenses/OpenJDK-ADDITIONAL_LICENSE_INFO.txt
cp vendor/fontawesome/LICENSE.txt _site/licenses/FontAwesome-LICENSE.txt
VERSION=$(git rev-parse --short HEAD 2>/dev/null || echo dev)
if [ -n "$(git status --porcelain 2>/dev/null)" ]; then VERSION="$VERSION-$(date +%s)"; fi
sed -i "s/__VERSION__/$VERSION/g" _site/index.html
echo "Site ready in _site/ (version $VERSION)"
