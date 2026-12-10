# Single-Lane Bridge on TeaVM — Design

Date: 2026-12-09

## Intent

This is a from-scratch rewrite of the browser-based single-lane bridge exercise,
replacing CheerpJ with TeaVM. Students write one Java class,
`DefaultTrafficController`, using only basic Java plus `synchronized`, `wait`
and `notify`/`notifyAll`. They see it drive a bridge simulation immediately, and
their work is saved in the browser. The rewrite makes the exercise fully the
author's own:

- no `se.chalmers.cse` package;
- no original sprites;
- no carried-over car movement or bridge logic.

The previous CheerpJ version (`../single-lane-bridge`, branch `cheerpj-port`)
was accepted as working. This project replaces it and doesn't build on its code.
Its lessons are carried over (see "Lessons carried over").

## Goals

- **Client-side, static hosting.** Fully client-side and hosted as static files
  on GitHub Pages, deployed by GitHub Actions.
- **One page.** A Java code editor (CodeMirror 6, Java highlighting) showing
  `DefaultTrafficController`, next to the running simulation, with a
  status/output area below.
- **Rebuild on edit.** Editing triggers a rebuild about 1.5 s after typing
  stops. A successful build restarts the simulation with the new controller.
- **Saved in the browser.** The student's source is saved in the browser and
  restored on the next visit. It is saved even when it doesn't compile.
- **Rules enforced strictly.** Anything outside the allowed classes and members
  (in particular `java.util.concurrent`, reflection, `System.exit`,
  `Thread.stop`/`suspend`, creating threads) is rejected with a message naming
  the culprit.
- **Visuals.**
  - The road and bridge are drawn with plain canvas shapes.
  - Cars are the Font Awesome Free `car-side` glyph: red for cars going right,
    blue for cars going left, each mirrored to face its direction of travel.

## Non-goals

- Server-side compilation, accounts, submission or grading.
- Editing any file other than `DefaultTrafficController`.
- Desktop/JVM run mode for students.
- Protecting the app's code. It is public on Pages and simply not shown in the UI.

## Anti-goals (a failure even if it works)

- Students need to read or understand the simulation code.
- A forbidden construct slips through, whether via a fully-qualified name, a
  wildcard import or a member of an allowed class.
- Student work is lost on reload, on a failed build or on a failed read.
- A student bug (deadlock, busy loop, println flood, `while(true)` in a
  constructor) freezes the editor or needs a page reload to recover from.
- Any trace of the old project: the `se.chalmers` namespace, its sprites, or
  its movement code and coordinates.

## Constraints

- **Location.** A new, separate repository at
  `/home/cesar/fccpd/single-lane-bridge/single-lane-bridge-teavm` (its own
  `git init`, not a branch).
- **TeaVM.** Use the current TeaVM release with the **JavaScript** backend. Its
  green-thread support for `Thread`, `synchronized`, `wait`/`notify` and
  `Thread.sleep` is the most mature there.
- **Toolchain.** JDK 17 + Maven are already installed in `~/.local/opt`
  (`. ~/.local/opt/env.sh`). CI uses `actions/setup-java` with Temurin 17.
- **Licences.**
  - TeaVM: Apache-2.0. ECJ: EPL-2.0. CodeMirror: MIT.
  - Font Awesome Free: icons CC BY 4.0, font SIL OFL. The page footer carries
    the attribution line "Car icon: Font Awesome Free (CC BY 4.0)".
- **GitHub Pages limits.** Static files only and no custom headers, so no
  COOP/COEP and no `SharedArrayBuffer`. The design must not need them.
- **Performance ceilings (user decision).** First visit downloads at most about
  30 MB, and each rebuild takes at most about 10 s. Exceeding either means
  stop and report, not go.
- **Browsers (user decision).** Current Chrome, Edge and Firefox must work.
  Safari is best-effort. This allows reusing TeaVM playground parts even if
  they need WebAssembly GC.
- **Student Java level (designer's call).** Aim for Java 17 source syntax
  (`var`, switch expressions, text blocks) if ECJ, the checker and in-browser
  TeaVM handle the resulting bytecode. For example, string concatenation must
  either avoid `StringConcatFactory` or have that one bootstrap explicitly
  permitted. Otherwise use Java 8 source/target and say so in the template.
  Records, enums, lambdas and `assert` stay rejected either way.
- **Repository and deploy.** A local git repo plus a deploy workflow. The user
  creates the GitHub repo and pushes. The builder never pushes.
- **Verification (user decision).** A headless Chromium (Playwright,
  user-level, no sudo) may be installed in WSL for automated browser smoke
  tests, including the spike. The user is asked only for a final check.

## Approaches considered

1. **Compiler and TeaVM both run in the browser (chosen).** Each build:
   - compiles the student's source to bytecode;
   - checks it;
   - has TeaVM (itself compiled to JS) translate the app plus the student class
     into a fresh JS program, which is then run.

   TeaVM's online playground shows the pipeline works. The cost is a large
   first download and builds that take seconds.
2. **An in-browser JVM/bytecode interpreter (e.g. Doppio).** Rejected: it is
   unmaintained, Java-8-era, and not TeaVM.
3. **Our own restricted-Java-to-JS translator.** Rejected: we'd own a
   compiler, and students would see non-Java behaviour.

Within approach 1, **the compiler is ECJ**, at the user's suggestion. Its
in-memory API (`org.eclipse.jdt.internal.compiler.Compiler` with an
`INameEnvironment` and in-memory compilation units) needs no filesystem, and
the previous project proved ECJ compiles student code correctly against a
restricted class set. **Fallback:** if ECJ can't be made to run under TeaVM's
class library, use javac as TeaVM's playground does. Nothing outside the
"compiler" component depends on the choice.

## Design

### Architecture: page + two Web Workers

```
index.html (main thread: never runs student code; paints the canvas)
 ├─ CodeMirror editor, status line, output panel, Reset, Add Left / Add Right
 ├─ Builder worker  (long-lived; TeaVM-compiled Java: ECJ + checker + TeaVM compiler)
 │     in:  { generation, source }
 │     out: { generation, ok, messages, js }   (js = simulation program incl. student class)
 └─ Simulation worker  (one per successful build; terminated on rebuild)
       runs the generated JS; owns the car model and threads; draws nothing
       in:  "add-left" / "add-right"
       out: frame state each tick (car id, direction, x, lane, crashed?),
            output lines (println), status (e.g. crash detected)
```

Running the simulation in a **worker** that only sends frame state is the
designer's call. The page paints those frames on a normal `<canvas>` with the
car font, which avoids uneven browser support for OffscreenCanvas and fonts
in workers. It also satisfies the "never freezes the editor" anti-goal:

- A busy loop or deadlock only stalls that worker.
- A restart is `worker.terminate()` followed by starting a new one, so no
  orphaned threads ever survive a rebuild.
- A constructor that never returns only hangs the simulation worker, never the
  builder.

### Build pipeline (builder worker)

1. **Compile** with ECJ, targeting Java 8 bytecode. It compiles against an
   in-memory "API" class set:
   - the allowlist;
   - the extras the compiler needs to resolve types (e.g. `java/lang/Class`,
     `CloneNotSupportedException`, `NumberFormatException`, `Enum`,
     `AutoCloseable`), so the student gets a readable error instead of
     "indirectly referenced" at line 1;
   - the app's `TrafficController` interface.

   Compile errors are returned with line numbers.
2. **Bytecode check** on every produced class. It parses the constant pool and
   rejects any referenced class (class constants, field/method descriptors,
   generic signatures) that isn't allowlisted. **Member-level rules** apply to
   `java.lang.Thread` and `java.lang.System` (lesson from the CheerpJ review):
   - `Thread`: only `currentThread`, `sleep`, `getName`, plus `Object` methods.
     No `<init>`, `start`, `stop`, `suspend`, `resume`, `join` or `enumerate`.
   - `System`: only `out`, `err`, `currentTimeMillis`, `nanoTime`,
     `identityHashCode`, `arraycopy`, `lineSeparator`.

   Messages read `Not allowed: java.lang.Thread.stop`.
3. **Translate:** TeaVM in the browser compiles the app classes plus the student
   classes into one JS program.
4. **Robustness.**
   - Any `Throwable` inside the pipeline becomes a failed build with a message,
     so the status never stays on "Building…".
   - Results tagged with a stale generation are dropped, and a stale queued
     build is skipped before it starts.

### Allowlist (classes)

`Object, String, StringBuilder, CharSequence, Comparable, Number, Integer,
Long, Short, Byte, Character, Boolean, Float, Double, Math, System (members
restricted), Thread (members restricted), Runnable, Throwable, Exception,
RuntimeException, Error, InterruptedException, IllegalStateException,
IllegalArgumentException, IllegalMonitorStateException, ArithmeticException,
IndexOutOfBoundsException, ArrayIndexOutOfBoundsException,
NullPointerException, NumberFormatException, CloneNotSupportedException,
Override` (all `java.lang`), plus `java.io.PrintStream`,
`java.io.Serializable`, and the app's `TrafficController`.
`DefaultTrafficController` and its nested classes are always allowed. Other
top-level classes in the file are rejected with "Only nested classes are
allowed: <name>".

### App code (written fresh)

- **Package:** `bridge` (designer's call: short and neutral). The student class
  is `bridge.DefaultTrafficController` and the interface is
  `bridge.TrafficController`:

```java
public interface TrafficController {
    void enterLeft() throws InterruptedException;   // car heading right reaches the bridge
    void leaveRight() throws InterruptedException;  // ...and leaves it
    void enterRight() throws InterruptedException;  // car heading left reaches the bridge
    void leaveLeft() throws InterruptedException;   // ...and leaves it
}
```

- **Template** shown to new students: the four empty methods plus a comment
  stating the rules (allowed constructs; no busy-waiting; println output
  appears in the panel below).
- **Road model (new):**
  - Two lanes approach from each side and merge to a one-lane bridge in the
    middle, drawn as filled shapes: grass, asphalt, lane markings, bridge deck
    and railings.
  - Each car is a `Runnable` run on its own `Thread`, ticking at a fixed
    interval. It advances its position, keeps a minimum gap to the car ahead in
    its lane, calls `enter…` once when its front reaches the bridge, and calls
    `leave…` once when its rear clears it.
  - Cars despawn after leaving the canvas.
  - **Crash detection** (designer's call, as feedback for students): if cars
    from both directions are on the bridge at once, they are drawn with a
    warning highlight and the status reports
    "Collision: cars from both sides on the bridge".
- **Controller exceptions:**
  - `InterruptedException` ends the car.
  - Any other exception ends that car and prints
    `Car stopped: controller threw <exception>` to the output.
- **Car glyph:** the Font Awesome Free `car-side` glyph (solid), drawn with
  `fillText` by the page on its canvas, after `document.fonts.load`. Red cars
  are mirrored to face right and blue cars face left.
- **Buttons:** "Add Left" spawns a red car at the left edge heading right, and
  "Add Right" spawns a blue car at the right edge heading left.

### Output

- The simulation worker sends `System.out`/`System.err` lines to the page.
- The page appends them to the output panel in **batches**: at most one pending
  flush per animation frame. The panel is capped at about 100k characters, and
  the oldest text is dropped first.
- Output from a terminated worker is ignored.

### Persistence

- `localStorage["single-lane-bridge.source"]` holds the student's text, saved
  on every debounced edit.
- If storage is unavailable (any `localStorage` access throws), the editor
  shows the template and the status says "Your browser is blocking storage —
  your work will not be saved". Saving is skipped for that session, and there
  is no backup copy because nothing readable exists to back up. Otherwise a
  stored value is always a string and is shown as-is.
- **Reset** (after a confirmation dialog) restores the template.

### Page and layout

```
+------------------------------------------------------------------+
| DefaultTrafficController.java  | [canvas: road + bridge + cars]  |
|  (CodeMirror, Java)            |                                 |
|                                |   [Add Left]      [Add Right]   |
+------------------------------------------------------------------+
| ✔ Built 14:02:11 — simulation restarted                 [Reset]  |
| output / compile errors                                          |
+------------------------------------------------------------------+
| Car icon: Font Awesome Free (CC BY 4.0) · Built with TeaVM        |
+------------------------------------------------------------------+
```

- **Status texts:**
  - `Building…`
  - `✔ Built HH:MM:SS — simulation restarted`
  - `✘ Not built — previous version still running` (or `— no controller
    running yet` before the first successful build)
- **Startup:**
  - Load the saved source (or the template).
  - Show a loading indicator while the builder worker boots and fetches its
    resources.
  - Build once. Until then, the simulation runs with a no-op controller from a
    prebuilt bundle, so the page is usable immediately.

### Build and hosting

- **Maven multi-module (or a single module with two TeaVM executions):**
  - **sim:** the app plus the interface and template, Java 17 source.
  - **builder:** ECJ, the checker and the TeaVM compiler, compiled by TeaVM to
    `builder.js`.

  The build also produces the resource bundle the in-browser TeaVM needs: the
  TeaVM classlib, the app classes and the API class set.
- **Static site:** `web/index.html`, a CodeMirror bundle (prebuilt ES module
  from a CDN, or vendored), `builder.js` and its resources, and the prebuilt
  no-op `sim.js`.
- **Local serving:** a local static server with HTTP Range support. Reuse the
  previous project's idea, rewritten.
- **CI:** a GitHub Actions workflow builds and deploys to Pages. The page works
  under a `/<repo>/` base path (relative URLs only).
- **Caching:** resource files carry a content hash or version in their names, so
  returning students never mix an old API set with a new checker (lesson from
  the CheerpJ review).

### Lessons carried over from the CheerpJ version

- Compile against a restricted class set, with extras for readable errors, and
  run the bytecode check on top.
- Member-level rules for `Thread` and `System`.
- Never let a build throw past the pipeline. Drop stale generations.
- Throttle output to the UI.
- Version cached resources.
- Never overwrite saved work after a failed read (here: if storage is
  unavailable, never write).

## Left to the builder

- **Spike first (a go/no-go gate)**, inside a worker, on a local server, in
  headless Chromium, and then confirmed by the user in their own browser:
  - (a) ECJ compiles a source string to bytecode under TeaVM;
  - (b) TeaVM in the browser translates the app plus that class to JS, which
    runs and does `wait`/`notify` across two threads.

  If (a) fails, fall back to javac (as in TeaVM's playground). If (b) is
  infeasible or breaks the performance ceilings, stop and report back. Record
  the download size and first- and later-build timings.
- How TeaVM-in-browser gets its classlib and resources (format and loading),
  and whether to reuse TeaVM's playground modules directly.
- Exact geometry, colours, speeds, gaps and tick rate of the road and cars.
  They must be visibly new, not the old coordinates.
- Whether CodeMirror is vendored or loaded from a CDN.
- Inline error markers in the editor (optional).
- Test strategy for the pure-Java parts (checker, pipeline, car model) on the
  JVM with JUnit. Browser parts run as Playwright smoke tests in headless
  Chromium.
