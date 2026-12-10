# Single-Lane Bridge on TeaVM — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A static web page where students edit `bridge.DefaultTrafficController`. In the browser, it is compiled with javac and TeaVM, checked against a strict allowlist, and run in a Web Worker that drives a freshly written bridge simulation. The page paints the simulation on a canvas.

**Architecture:**
- The page (plain JS) holds a CodeMirror editor, the canvas painter, the output panel and the storage.
- A long-lived **builder worker** uses teavm-javac (javac 21 + TeaVM 0.17, prebuilt as `compiler.wasm`):
  - compiles the student source against `sim.jar`;
  - runs our bytecode checker (Java compiled by TeaVM to `checker.js`) on javac's output;
  - asks TeaVM to emit a Wasm GC program with main class `bridge.sim.Main`.
- A **simulation worker**, started fresh for every successful build, runs that program and posts frames and output to the page.

**Tech Stack:**
- Java 17 (Maven) and JUnit 5.10.2.
- TeaVM 0.17.0: the Maven plugin builds the checker. teavm-javac artifacts are vendored from `https://teavm.org/playground/`.
- CodeMirror 6 via esm.sh.
- Font Awesome Free 6 (`fa-solid-900.woff2`, vendored).
- Playwright for Python (headless Chromium) for browser tests.
- GitHub Actions + Pages.

**Spec:** `docs/superpowers/specs/2026-12-09-teavm-bridge-design.md`

## Rulings this plan makes against the spec (recorded up front)

1. **Reuse teavm-javac instead of building our own.** The spec prefers ECJ, falls back to "javac as TeaVM's playground does", and leaves "reuse TeaVM's playground modules directly" to the builder.
   - teavm-javac exposes the in-memory API the spec wanted from ECJ: `addSourceFile`, `addJarFile`, `compile`, `listOutputFiles`/`getOutputFile`, `generateWebAssembly`.
   - It is about 6.7 MB in total, far under the 30 MB ceiling.
   - Building ECJ + TeaVM-in-browser ourselves would duplicate it.
2. **The generated simulation is Wasm GC, not JS.** teavm-javac emits Wasm GC only. TeaVM has supported coroutines (threads, `synchronized`, `wait`/`notify`) on Wasm GC since 0.13. Current Chrome, Edge and Firefox all support Wasm GC, which matches the user's browser decision. The Task 2 gate proves it works.
3. **Enforcement is by the bytecode checker only.** Students compile against the full SDK. The spec's restricted compile set existed to stop forbidden classes and to give readable errors. The checker stops them (class- and member-level), and its message names the culprit ("Not allowed: java.util.concurrent.Semaphore"), which is more readable than a compile error. As a result, the "indirectly referenced" problem cannot occur.
4. **No prebuilt no-op simulation bundle.** At startup, the page draws the empty road itself and builds the saved source right away. The cost is no cars for the few seconds of the first build. The saving is a second TeaVM Wasm GC build pipeline in Maven.

These rulings go into the executor's ledger as `Plan: Ruling: …` lines, and the handoff message lists them for the user.

## Global Constraints

- Repo: `/home/cesar/fccpd/single-lane-bridge/single-lane-bridge-teavm`, its own git repo, branch `main`. Never push. Environment: `. ~/.local/opt/env.sh` (JDK 17, Maven 3.9.9).
- Every commit message ends with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
- No `se.chalmers` anything, no sprite images, no code or coordinates from `../single-lane-bridge`.
- Package `bridge`. Student class `bridge.DefaultTrafficController`. Interface `bridge.TrafficController`, whose four methods each declare `throws InterruptedException`: `enterLeft`, `leaveRight` (cars heading right) and `enterRight`, `leaveLeft` (cars heading left).
- Performance ceilings: first visit ≤ 30 MB transferred; each rebuild after the first ≤ 10 s. Exceeding either means stop and report to the user.
- Browsers: current Chrome, Edge, Firefox must work; Safari is best-effort. Automated checks use headless Chromium via Playwright (user-level install in `~/.local/opt/pw-venv`).
- Rebuild debounce: 1500 ms after the last edit.
- Storage key `single-lane-bridge.source`. If storage is blocked, show the template and the status `Your browser is blocking storage — your work will not be saved`, and never write.
- Status texts (exact):
  - `Preparing compiler…`
  - `Building…`
  - `✔ Built HH:MM:SS — simulation restarted`
  - `✘ Not built — previous version still running`
  - `✘ Not built — no controller running yet`
  - `Collision: cars from both sides on the bridge`
  - `Simulation not responding — busy loop or deadlock?`
- Output panel: at most one DOM update per animation frame, capped at 100 000 characters (oldest text dropped).
- Footer: `Car icon: Font Awesome Free (CC BY 4.0) · Built with TeaVM`.
- Allowed classes (internal names), and nothing else:
  - `java/lang/`: `Object String StringBuilder CharSequence Comparable Number Integer Long Short Byte Character Boolean Float Double Math System Thread Runnable Throwable Exception RuntimeException Error InterruptedException IllegalStateException IllegalArgumentException IllegalMonitorStateException ArithmeticException IndexOutOfBoundsException ArrayIndexOutOfBoundsException NullPointerException NumberFormatException CloneNotSupportedException Override`
  - `java/io/PrintStream`, `java/io/Serializable`, `bridge/TrafficController`
  - Bootstrap-only (no field or method refs allowed): `java/lang/invoke/StringConcatFactory`, `java/lang/invoke/MethodHandles$Lookup`, `java/lang/invoke/MethodType`, `java/lang/invoke/CallSite`
- Member rules:
  - `java/lang/Thread`: only `currentThread`, `sleep`, `getName`, `wait`, `notify`, `notifyAll`, `equals`, `hashCode`, `toString`.
  - `java/lang/System`: only `out`, `err`, `currentTimeMillis`, `nanoTime`, `identityHashCode`, `arraycopy`, `lineSeparator`.
- Class rules: `bridge/DefaultTrafficController` and `bridge/DefaultTrafficController$*` are always allowed. Any other class in javac's output is rejected with `Only nested classes are allowed: <dotted name>`.
- Violation message format: `Not allowed: <dotted class>` or `Not allowed: <dotted class>.<member>`.

## Review Focus

1. **Busy loop or never-returning constructor in student code.** Expected: the editor stays responsive, the status shows the "not responding" text within about 3 s, and the next edit rebuilds and replaces the worker. → Task 4 `test_busy_loop_does_not_freeze_editor`.
2. **Rapid edits while a build is running.** Expected: only the newest source's result is applied, and stale queued builds are skipped. → Task 4 `test_only_latest_edit_is_applied`.
3. **`println` flood** (`while (true) System.out.println(...)` inside a car call). Expected: the page stays responsive and the output panel stays ≤ 100 000 chars. → Task 4 `test_println_flood_is_capped`.
4. **Storage blocked.** Expected: the template is shown, the warning status appears, no exception, and the build still works. → Task 4 `test_storage_blocked`.
5. **Non-ASCII text** in source and in `println` (`"ponte ocupada — ação"`). Expected: it compiles and prints correctly in the panel. → Task 2 spike check, then Task 4 `test_non_ascii_output`.

---

## File Structure

```
pom.xml                               parent: Java 17, JUnit, modules sim + checker
sim/pom.xml                           jar excludes bridge/DefaultTrafficController*.class
sim/src/main/java/bridge/TrafficController.java
sim/src/main/java/bridge/DefaultTrafficController.java     no-op stub, NOT in sim.jar
sim/src/main/java/bridge/sim/Direction.java                RIGHT (red, from left) / LEFT (blue, from right)
sim/src/main/java/bridge/sim/Road.java                     geometry constants + y(x, dir)
sim/src/main/java/bridge/sim/Car.java                      movement + controller calls (Runnable)
sim/src/main/java/bridge/sim/World.java                    cars, spawning, snapshot/collision
sim/src/main/java/bridge/sim/Frame.java                    encodes a snapshot as a string
sim/src/main/java/bridge/sim/Web.java                      JSO: postFrame, pollCommand (only JSO class)
sim/src/main/java/bridge/sim/Main.java                     wires World + threads (runs in browser)
sim/src/test/java/bridge/sim/{CarTest,WorldTest,FrameTest}.java
checker/pom.xml                       TeaVM maven plugin → target/checker/checker.js
checker/src/main/java/bridge/checker/Checker.java          pure Java, JVM-testable
checker/src/main/java/bridge/checker/web/CheckerExport.java  TeaVM entry exposing check()
checker/src/test/java/bridge/checker/{CheckerTest,Javac}.java
web/index.html, web/app.js, web/style.css
web/builder-worker.js, web/sim-worker.js
web/DefaultTrafficController.java    the template (single source of truth, fetched by app.js)
vendor/teavm-javac/{compiler.wasm,compiler.wasm-runtime.js,compile-classlib-teavm.bin,runtime-classlib-teavm.bin,LICENSE,SHA256SUMS,SOURCE.md}
vendor/fontawesome/{fa-solid-900.woff2,LICENSE.txt}
scripts/fetch-vendor.sh               (re)downloads vendor files, verifies SHA256SUMS
scripts/build-site.sh                 mvn package → assemble _site/
scripts/serve.sh                      python3 -m http.server -d _site 8000 (ensure .wasm → application/wasm)
tests/e2e/conftest.py, tests/e2e/test_*.py   Playwright (pytest) against a served _site
.github/workflows/pages.yml, README.md, .gitignore
```

---

### Task 1: Repo, sim model (pure Java)

**Files:** the root `pom.xml`, `.gitignore` (`target/ _site/ .superpowers/ __pycache__/`), `sim/pom.xml`, `TrafficController`, the `DefaultTrafficController` stub, `Direction`, `Road`, `Car`, `World`, `Frame`, and their tests.

**Interfaces (produced):**
- `enum Direction { RIGHT, LEFT }`. RIGHT means it spawns at the left edge, is drawn red, and calls `enterLeft`/`leaveRight`. LEFT means it spawns at the right edge, is drawn blue, and calls `enterRight`/`leaveLeft`.
- `final class Road`: `WIDTH = 960`, `HEIGHT = 320`, `BRIDGE_START = 400`, `BRIDGE_END = 560`, `CAR_LENGTH = 44`, `GAP = 14`, `STEP = 3` (px per tick), `TICK_MS = 30`, `LANE_Y_RIGHT = 196`, `LANE_Y_LEFT = 124`, `BRIDGE_Y = 160`, `RAMP = 70`.
  - `static int y(double x, Direction d)`: the lane y, linearly blended to `BRIDGE_Y` over the `RAMP` px before and after the bridge span.
- `class Car implements Runnable`: `Car(int id, Direction d, double x, TrafficController c, World w)`.
  - `x` is the car's left edge.
  - `boolean step() throws InterruptedException` advances one tick. It returns `false` once the car is fully off-canvas.
  - `run()` loops `step()` + `Thread.sleep(TICK_MS)`, removes itself from the world at the end, and exits quietly on `InterruptedException`. On any other `RuntimeException` from the controller it prints `Car stopped: controller threw <e>` to `System.err`, removes itself and exits.
  - Getters: `id()`, `direction()`, `x()`, `onBridge()` (entered and not yet left).
  - Movement per step:
    1. If the car ahead in the same direction is closer than `GAP`, don't move.
    2. Otherwise move `STEP`.
    3. RIGHT calls `enterLeft()` once when `x + CAR_LENGTH >= BRIDGE_START`, and `leaveRight()` once when `x >= BRIDGE_END`.
    4. LEFT is mirrored: `enterRight()` once when `x <= BRIDGE_END`, and `leaveLeft()` once when `x + CAR_LENGTH <= BRIDGE_START`.
- `class World`: `World(TrafficController c)`.
  - `Car spawn(Direction d)` creates the car and adds it, but doesn't start a thread. RIGHT spawns at `x = min(-CAR_LENGTH, lastRight.x - CAR_LENGTH - GAP)`. LEFT spawns at `x = max(WIDTH, lastLeft.x + CAR_LENGTH + GAP)`.
  - `Car ahead(Car c)` returns the nearest car in front, same direction.
  - `void remove(Car c)`.
  - `List<CarState> snapshot()`.
  - `record CarState(int id, Direction d, int x, int y, boolean crashed)`. `crashed` is true for every on-bridge car when cars of both directions are on the bridge.
  - All methods are thread-safe (synchronized on the world).
- `final class Frame`: `static String encode(List<CarState> cars)` produces `id,R|L,x,y,0|1` joined by `;` (empty string for no cars).

- [ ] **Step 1:** `git init -b main`, set repo-local identity (`cesar` / the same email as the other repo), add `.gitignore`, and commit the existing `docs/` as `docs: TeaVM bridge design and plan`.
- [ ] **Step 2: Write the failing tests.** Tests call `step()` directly (no threads) with a recording controller that appends method names to a list:
  - `CarTest.rightCarEntersOnceWhenFrontReachesBridge`: place a RIGHT car at `x = BRIDGE_START - CAR_LENGTH - 2` and step once. Expect `[enterLeft]`. Step 5 more times and the list is unchanged.
  - `CarTest.rightCarLeavesOnceWhenRearClears`: step until `x >= BRIDGE_END`. Expect the list to end with `leaveRight`, appearing once.
  - `CarTest.leftCarMirrors`: a LEFT car from `x = BRIDGE_END + 2` eventually records `[enterRight, leaveLeft]`.
  - `CarTest.keepsGapBehindStoppedCar`: a leader is held still (never stepped), and the follower spawned behind it is stepped 200 times. Then `leader.x() - (follower.x() + CAR_LENGTH) >= GAP`, and the gap is `< GAP + STEP`.
  - `CarTest.runtimeExceptionStopsCarAndReports`: `enterLeft` throws `new IllegalStateException("boom")`. Capture `System.err` and run `run()` on a thread, joining for up to 5 s. The thread has ended, the output contains `Car stopped: controller threw java.lang.IllegalStateException: boom`, and the world has no cars.
  - `CarTest.stepReturnsFalseWhenOffCanvas`.
  - `WorldTest.secondSpawnQueuesBehindFirst`: two RIGHT spawns give `second.x() == first.x() - CAR_LENGTH - GAP`.
  - `WorldTest.snapshotFlagsCrashWhenBothDirectionsOnBridge`.
  - `WorldTest.noCrashWithOneDirection`.
  - `WorldTest.yBlendsOntoBridge`: `Road.y(BRIDGE_START, RIGHT) == BRIDGE_Y`, `Road.y(0, RIGHT) == LANE_Y_RIGHT`, and `Road.y(0, LEFT) == LANE_Y_LEFT`.
  - `FrameTest.encodesCars`: two states give exactly `"1,R,10,196,0;2,L,600,124,1"`.
- [ ] **Step 3:** Run `mvn -q test`. Expected: compilation FAIL.
- [ ] **Step 4:** Implement. In `sim/pom.xml`, configure `maven-jar-plugin` `<excludes><exclude>bridge/DefaultTrafficController*.class</exclude></excludes>` and `<finalName>sim</finalName>`.
- [ ] **Step 5:** Run `mvn -q test`. Expected: PASS. `unzip -l sim/target/sim.jar | grep -c DefaultTrafficController` gives `0`.
- [ ] **Step 6:** Commit `feat: bridge simulation model`.

### Task 2: Vendor teavm-javac, `Main`/`Web`, and the GO/NO-GO spike

**Files:**
- `vendor/teavm-javac/*`, `scripts/fetch-vendor.sh`, `scripts/build-site.sh`, `scripts/serve.sh`.
- `sim/.../Web.java`, `sim/.../Main.java`.
- `web/spike.html`, `web/spike.js` (the spike is deleted in Task 4).
- `tests/e2e/conftest.py`, `tests/e2e/test_spike.py`.

**Interfaces:**
- Produces `Web`, built from `@JSBody` statics only:
  - `static void postFrame(String frame)` → `self.postMessage({type:"frame", data: frame})`.
  - `static String pollCommand()` → `(self.__commands && self.__commands.length) ? self.__commands.shift() : null`, returning `"R"` or `"L"`.
  - Add `teavm-jso` 0.17.0 as a `provided` dependency.
- Produces `Main.main(String[])`:
  - creates `new World(new DefaultTrafficController())`;
  - starts a frame thread that calls `Web.postFrame(Frame.encode(world.snapshot()))` every 40 ms;
  - starts a command thread that polls every 50 ms and, on `"R"`/`"L"`, does `new Thread(world.spawn(dir)).start()`.
- Produces `scripts/build-site.sh`, which assembles `_site/` with:
  - `web/*` (excluding `spike*` from Task 4 on);
  - `vendor/teavm-javac/*` → `_site/teavm/`;
  - `vendor/fontawesome/*` → `_site/fonts/`;
  - `sim/target/sim.jar` → `_site/sim.jar`;
  - `checker/target/checker/checker.js` → `_site/checker.js` (from Task 3 on).

- [ ] **Step 1:** Write `scripts/fetch-vendor.sh`.
  - It downloads `compiler.wasm`, `compiler.wasm-runtime.js`, `compile-classlib-teavm.bin` and `runtime-classlib-teavm.bin` from `https://teavm.org/playground/`.
  - It downloads teavm-javac's `LICENSE` from `https://raw.githubusercontent.com/konsoletyper/teavm-javac/master/LICENSE`.
  - It downloads `fa-solid-900.woff2` and `LICENSE.txt` from the Font Awesome Free 6.7.2 release on cdnjs (`https://cdnjs.cloudflare.com/ajax/libs/font-awesome/6.7.2/webfonts/fa-solid-900.woff2`; licence text from `https://raw.githubusercontent.com/FortAwesome/Font-Awesome/6.x/LICENSE.txt`).
  - It writes `SHA256SUMS` when it is missing and verifies against it otherwise.
  - Write `SOURCE.md`: the origin URLs, download date and teavm-javac commit `2026-11-22 "Switch to stable TeaVM version"` (TeaVM 0.17.0). Run the script and commit the files.
- [ ] **Step 2:** Implement `Web` and `Main`. `mvn -q package` passes.
- [ ] **Step 3: Install Playwright.**
  - `python3 -m venv ~/.local/opt/pw-venv && ~/.local/opt/pw-venv/bin/pip install pytest playwright && ~/.local/opt/pw-venv/bin/playwright install chromium`.
  - If `playwright install-deps` would need sudo and Chromium fails to launch, stop and report to the user which system libraries are missing.
  - Write `tests/e2e/conftest.py`: a session fixture that runs `scripts/build-site.sh` once and serves `_site` on a free port with `http.server` (with `.wasm` mapped to `application/wasm`), plus a `page` fixture with console errors collected.
- [ ] **Step 4: Write the spike** (`web/spike.html` + `web/spike.js`). It is a module worker inline-built from `spike.js` and does the following:
  1. `load("teavm/compiler.wasm")` via `teavm/compiler.wasm-runtime.js`. `setSdk` and `setTeaVMClasslib` with the two `.bin` files. `addJarFile(sim.jar)`.
  2. `addSourceFile("bridge/DefaultTrafficController.java", SRC)`. SRC is a correct monitor solution using `synchronized`/`while (...) wait()`/`notifyAll()` that prints `"ação " + count` in `enterLeft`.
  3. Call `compile()`, then log `listOutputFiles()` and run `generateWebAssembly({outputName:"app", mainClass:"bridge.sim.Main"})`.
  4. Start a second worker. It loads the wasm via the same runtime `load` with `installImports` that buffer `putcharStdout` into lines, sets `self.__commands = ["R","R","L"]`, and calls `exports.main([])`.
  5. Report to the page as `window.SPIKE = {compileMs, generateMs, secondBuildMs, outputFiles, frames, stdout}`. `secondBuildMs` is a full rebuild with a changed source, timed separately.
- [ ] **Step 5: Write `test_spike.py`.** Open `/spike.html` and wait up to 120 s for `window.SPIKE`. Assert all of the following:
  - `outputFiles` contains exactly `bridge/DefaultTrafficController.class`;
  - at least 10 frames were received, and some frame contains both `,R,` and `,L,`;
  - `stdout` contains `ação 1`;
  - `secondBuildMs < 10000`;
  - the total bytes fetched (sum of response sizes via `page.on("response")`) are under 30 MB.

  Print all the timings.
- [ ] **Step 6:** Run `~/.local/opt/pw-venv/bin/pytest tests/e2e/test_spike.py -s`. Expected: PASS, with the timings printed.
  - **If the javac/TeaVM steps fail, threads misbehave or a ceiling is exceeded: STOP.** Report the exact failure and the numbers to the user, and do not continue.
  - If `ação` comes out garbled only because `putchar` hands over UTF-8 bytes, decode with `TextDecoder` in the line buffer and re-run. That counts as a fix, not a failure.
- [ ] **Step 7: Ask the user** to open `http://localhost:8000/spike.html` (`scripts/serve.sh`) in their own browser and confirm that the printed result shows the frames and `ação 1`.
- [ ] **Step 8:** Commit `feat: vendored in-browser compiler and spike`. Ledger the timings.

### Task 3: Bytecode checker (JVM-tested) + `checker.js`

**Files:** `checker/pom.xml`, `Checker.java`, `web/CheckerExport.java`, `CheckerTest.java`, `Javac.java` (test helper).

**Interfaces (produced):**
- `public static List<String> Checker.check(String classFileName, byte[] bytes)`. `classFileName` looks like `bridge/DefaultTrafficController$1.class`. The result is a sorted, de-duplicated list of messages in the exact Global Constraints formats; empty means OK. The scan covers:
  - every `CONSTANT_Class` (array wrappers stripped);
  - every `L…;` in field/method descriptors, `NameAndType` descriptors, `MethodType` and `Signature` attributes;
  - every `Fieldref`/`Methodref`/`InterfaceMethodref` owner+name, against the member rules.
  - The class-name rule (`Only nested classes…`) uses `this_class`.
- `checker.js`: a TeaVM **JavaScript** build of `CheckerExport`. Use the `teavm-maven-plugin` 0.17.0 goal `compile`, with `targetType` `JAVASCRIPT`, ES2015 module output and `targetDirectory` `target/checker`. It must be importable from a module worker as `import { check } from "./checker.js"`, where `check(name: string, bytes: Int8Array): string[]`. If the plugin can't export a named function, have `CheckerExport.main` assign `globalThis.bridgeCheck` via a `@JSFunctor`, and import the module for its side effect. Ledger whichever is used.

- [ ] **Step 1: Write the failing tests.** `Javac.compile(String source)` uses the JDK's `ToolProvider` compiler with `--release 17`, the `sim/target/classes` classpath and an in-memory or temp output, and returns `Map<String,byte[]>` keyed `bridge/…class`. `CheckerTest` is parameterized.
  - **ALLOWED** (each a member inserted into the template; `checkAll` returns empty):
    - the template;
    - a full monitor solution with `"n=" + n` string concatenation (indy);
    - `var x = 1;` in a method;
    - a switch expression on an `int`;
    - a text block;
    - `Thread.sleep(5)`, `Thread.currentThread().getName()`;
    - `System.out.println`, `System.err.println`, `System.currentTimeMillis()`;
    - an anonymous `Runnable`;
    - `synchronized (DefaultTrafficController.class) { }`;
    - `Integer.parseInt("3")`;
    - `int[] b = a.clone()`.
  - **REJECTED** (`source member | expected message`):
    - `java.util.concurrent.Semaphore s;` | `Not allowed: java.util.concurrent.Semaphore`
    - `void q(){ System.exit(0); }` | `Not allowed: java.lang.System.exit`
    - `void q(){ Thread.currentThread().stop(); }` | `Not allowed: java.lang.Thread.stop`
    - `void q(){ new Thread().start(); }` | `Not allowed: java.lang.Thread.<init>`
    - `Runnable r = () -> {};` | `Not allowed: java.lang.invoke.LambdaMetafactory`
    - `record P(int a) {}` | `Not allowed: java.lang.Record`
    - `enum E { A }` | `Not allowed: java.lang.Enum`
    - `Object c = getClass();` | `Not allowed: java.lang.Class`
    - `void q(){ java.lang.invoke.MethodType.methodType(void.class); }` | `Not allowed: java.lang.invoke.MethodType.methodType`
    - a second top-level `class Helper {}` in the file | `Only nested classes are allowed: bridge.Helper`
- [ ] **Step 2:** Run `mvn -q test -pl checker -am`. Expected: FAIL (no `Checker`).
- [ ] **Step 3:** Implement `Checker`, then `CheckerExport` and the TeaVM plugin config.
- [ ] **Step 4:** Run `mvn -q package`. Expected: tests PASS and `checker/target/checker/checker.js` exists.
- [ ] **Step 5:** Commit `feat: bytecode allowlist checker`.

### Task 4: The page and workers

**Files:** `web/index.html`, `web/app.js`, `web/style.css`, `web/builder-worker.js`, `web/sim-worker.js`, `web/DefaultTrafficController.java`. Delete `web/spike*`. Add `tests/e2e/test_page.py`.

**Interfaces:**
- Builder worker messages.
  - In: `{type:"build", generation, source}`.
  - Out: `{type:"ready"}` once the environment is loaded, then `{type:"result", generation, ok, messages, wasm?}`.
    - `messages` is a string. Compile diagnostics are formatted `Line N: message` (one per line, errors only).
    - Checker violations come one per line.
    - TeaVM failures come as their diagnostic messages.
    - Unexpected exceptions come as `Internal error: <message>`.
  - It keeps only the newest pending request: when a new `build` arrives while one is running, any queued older request is replaced. A result whose generation is older than the newest request received is still posted, and the page ignores it.
- Sim worker messages.
  - In: `{type:"start", wasm}` and `{type:"add", dir:"R"|"L"}`.
  - Out: `{type:"frame", data}`, `{type:"output", text}` (batched every 100 ms) and `{type:"crashed", message}` when `main` throws.
- `app.js` behaviour:
  - **Startup:**
    1. Fetch the template.
    2. Read storage (handling blocked storage per Global Constraints).
    3. Create CodeMirror 6 (`https://esm.sh/codemirror@6.0.1` + `https://esm.sh/@codemirror/lang-java@6.0.1`) with the text.
    4. Draw the empty road.
    5. Start the builder with status `Preparing compiler…`, and build once it reports `ready`.
  - **Edits:** debounce 1500 ms, then save, set `Building…`, increment the generation and post the build.
  - **On a result for the latest generation:**
    - ok → terminate the old sim worker, start a new one, clear the output, set `✔ Built …`;
    - otherwise → show the messages and the `✘ Not built — …` status.
  - **Watchdog:** if the running sim sends no frame for 3000 ms, set `Simulation not responding — busy loop or deadlock?`.
  - **Painting:** every animation frame, paint the road (grass, asphalt approach lanes, ramps, bridge deck with railings, dashed markings) and each car as `` in `900 36px "Font Awesome 6 Free"`. Red `#d33` RIGHT cars are mirrored with `scale(-1,1)`; blue `#36c` LEFT cars are not mirrored. A crashed car gets an orange glow, and the status shows the collision text while any car is crashed.
  - **Buttons:** Add Left / Add Right post `add` R / L. Reset uses `confirm("Replace your code with the original template? This cannot be undone.")`.
  - Footer per Global Constraints.
- Cache versioning (spec "Caching"):
  - `scripts/build-site.sh` writes `_site/version.js` (`export const VERSION = "<git short sha>"`).
  - `index.html` loads `app.js?v=…`. The build script substitutes the token `__VERSION__` in `index.html`.
  - `app.js` and the workers import `version.js` and append `?v=${VERSION}` to every fetch, import or worker URL: `sim.jar`, `checker.js`, `teavm/*`, `*-worker.js` and the template.
  - Test `test_resources_are_versioned`: every request for those files carries `?v=`.

- [ ] **Step 1: Write the failing tests** in `test_page.py`. Each test opens `/` and, where noted, sets editor text with `page.evaluate` through an `window.__editor` test hook (`setText`, `getText`) that `app.js` exposes:
  - `test_template_builds`: the status matches `✔ Built` within 60 s, and clicking Add Left then Add Right gives a frame with cars within 5 s (`window.__lastFrame` hook).
  - `test_compile_error_keeps_previous`: insert `int x` without `;`. The status becomes `✘ Not built — previous version still running`, and the output contains `Line `.
  - `test_forbidden_is_rejected`: insert `java.util.concurrent.Semaphore s;`. The output contains `Not allowed: java.util.concurrent.Semaphore`.
  - `test_reload_restores_code`: set the text, wait 2 s, reload, and the editor text is equal.
  - `test_busy_loop_does_not_freeze_editor`: a constructor with `while (true) {}`, after a successful build. Within 6 s the status shows the not-responding text, and `__editor.setText` still works (`evaluate` returns within 1 s).
  - `test_only_latest_edit_is_applied`: three different valid sources 300 ms apart; the final status is `✔ Built`, and the stdout marker printed in the constructor equals the third source's marker.
  - `test_println_flood_is_capped`: `enterLeft` prints in a `while(true)` loop, then Add Left. After 5 s, the output length is ≤ 100000, and `page.evaluate("1+1")` returns within 1 s.
  - `test_storage_blocked`: `add_init_script` makes the `localStorage` getter throw. The template is shown, the warning status appears, and it still builds.
  - `test_non_ascii_output`: printing `"ponte ocupada — ação"` shows exactly that in the output.
  - `test_no_console_errors`: no page errors during `test_template_builds`.
- [ ] **Step 2:** Run `pytest tests/e2e/test_page.py`. Expected: FAIL.
- [ ] **Step 3:** Implement. Write the template exactly as follows:

```java
package bridge;

/*
 * Single-lane bridge.
 *
 * Red cars drive to the right: they call enterLeft() when they reach the
 * bridge and leaveRight() when they have crossed it.
 * Blue cars drive to the left: enterRight() ... leaveLeft().
 * Never let cars from both sides be on the bridge at the same time.
 *
 * Allowed: primitive types, arrays, String, fields, synchronized,
 * wait(), notify() and notifyAll(). Nothing from java.util.concurrent,
 * no other libraries, no lambdas, no new threads.
 * Don't busy-wait: block with wait() inside a while loop.
 * System.out.println output appears in the panel below.
 */
public class DefaultTrafficController implements TrafficController {

    public void enterLeft() throws InterruptedException {
    }

    public void leaveRight() throws InterruptedException {
    }

    public void enterRight() throws InterruptedException {
    }

    public void leaveLeft() throws InterruptedException {
    }
}
```

- [ ] **Step 4:** Run the whole suite: `mvn -q test` plus `pytest tests/e2e`. Expected: all PASS.
- [ ] **Step 5: Ask the user** to try `http://localhost:8000/` in their browser: write a real solution, add cars from both sides, break it, and reload.
- [ ] **Step 6:** Commit `feat: editor page, builder and simulation workers`.

### Task 5: Deploy

**Files:** `.github/workflows/pages.yml`, `README.md`, `tests/e2e/test_base_path.py`.

- [ ] **Step 1:** `test_base_path.py` serves `_site` copied under `/<tmp>/root/single-lane-bridge/` and opens `/single-lane-bridge/`. Status `✔ Built` within 60 s. Run it. Expected: PASS (all URLs relative).
- [ ] **Step 2: Workflow.**
  - Triggers: push to `main` and `workflow_dispatch`.
  - Permissions: `contents: read`, `pages: write`, `id-token: write`.
  - Job `build`: checkout@v4, setup-java@v4 (temurin 17, maven cache), `bash scripts/build-site.sh`, upload-pages-artifact@v3 with `_site`.
  - Job `deploy`: deploy-pages@v4.
  - Vendor files are committed, so CI does no fetching.
- [ ] **Step 3: README.** Cover what it is, the local run (`scripts/build-site.sh && scripts/serve.sh`), tests, and deployment (push, then set Pages Source to GitHub Actions). Add licences/credits for TeaVM and teavm-javac (Apache-2.0), CodeMirror (MIT) and Font Awesome Free (icons CC BY 4.0, font OFL).
- [ ] **Step 4:** Commit `ci: deploy to GitHub Pages`. Tell the user how to create the repo and push. Do not push.
