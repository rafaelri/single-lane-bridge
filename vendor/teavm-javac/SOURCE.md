# teavm-javac (built from source)

In-browser Java compiler: OpenJDK javac (jdk25u) + TeaVM 0.17.0, compiled to WebAssembly GC.

- Project: https://github.com/konsoletyper/teavm-javac (by Alexey Andreev, the TeaVM author)
- Built 2026-12-09 from commit b89345ad (2026-11-22, "Switch to stable TeaVM version") with JDK 25,
  using scripts/build-teavm-javac.sh: compiler.wasm, compiler.wasm-runtime.js,
  compile-classlib-teavm.bin, runtime-classlib-teavm.bin.
- Why not the files on teavm.org/playground: they date from June 2025, before teavm-javac's
  October 2025 fix that applies TeaVM's @Rename to its class library; with them javac cannot
  resolve Object.wait()/notify()/notifyAll().
- Licence: Apache-2.0. The teavm-javac repository has no LICENSE file, but its sources carry
  Apache-2.0 headers; LICENSE here is TeaVM's Apache-2.0 text.
- compiler.wasm also contains OpenJDK javac from jdk25u revision
  6c48f4ed707bf0b15f9b6098de30db8aae6fa40f (teavm-javac's `jdk.revision` in gradle.properties),
  licensed GPLv2 with the Classpath Exception. Corresponding source:
  https://github.com/openjdk/jdk25u/tree/6c48f4ed707bf0b15f9b6098de30db8aae6fa40f
  (archive: https://github.com/openjdk/jdk25u/archive/6c48f4ed707bf0b15f9b6098de30db8aae6fa40f.zip),
  plus teavm-javac at https://github.com/konsoletyper/teavm-javac/tree/b89345ad.
  openjdk/LICENSE, openjdk/ASSEMBLY_EXCEPTION and openjdk/ADDITIONAL_LICENSE_INFO are copied
  unchanged from that archive.
