# Single-Lane Bridge

A browser exercise in Java monitors. Students write one class, `bridge.DefaultTrafficController`,
using only basic Java plus `synchronized`, `wait()` and `notify()`/`notifyAll()`, and watch it
control red and blue cars sharing a one-lane bridge.

Everything runs in the browser, with no server:

- The editor (CodeMirror 6) saves the student's code in `localStorage`, and rebuilds it about
  1.5 s after typing stops.
- A **builder worker** compiles the code with javac and TeaVM running in the browser
  ([teavm-javac](https://github.com/konsoletyper/teavm-javac)). It checks every compiled class
  against an allowlist (`checker/`), then has TeaVM turn the simulation plus the student's class
  into a WebAssembly program.
- A **simulation worker** runs that program. Each car is a Java thread calling the controller.
  The page paints the frames it sends on a canvas.
- Forbidden code is rejected with a message naming it, for example
  `Not allowed: java.lang.System.exit`. This covers `java.util.concurrent`, collections,
  reflection, lambdas, creating threads, and most of `Thread` and `System`.
- A deadlocked or busy-looping student program only stalls its own worker. The editor stays
  responsive, and the next build replaces the worker.

## Layout

| Path | What |
|---|---|
| `sim/` | Simulation (road, cars, world) and the `TrafficController` interface. Packaged as `sim.jar` for the in-browser compiler. |
| `checker/` | Bytecode allowlist checker, tested on the JVM and built by TeaVM into `checker.js`. |
| `web/` | The page, both workers, and the student template `DefaultTrafficController.java`. |
| `vendor/teavm-javac/` | The in-browser compiler, built from source (see its `SOURCE.md`). |
| `vendor/fontawesome/` | Font Awesome Free solid font, which supplies the car icon. |
| `tests/e2e/` | Browser tests (Playwright, headless Chromium). |

## Build and run locally

Needs JDK 17 and Maven.

```bash
scripts/build-site.sh     # mvn package + assemble _site/
scripts/serve.sh          # http://localhost:8000/
```

## Tests

```bash
mvn test                                   # simulation + checker (JVM)
pip install pytest playwright && playwright install chromium
pytest tests/e2e                           # builds the site, then drives it in headless Chromium
```

## Deploy (GitHub Pages)

1. Create a GitHub repository and push `main`.
2. In **Settings → Pages**, set **Source** to **GitHub Actions**.

The workflow `.github/workflows/pages.yml` builds and publishes `_site/`. All URLs are relative,
so the site works under `https://<user>.github.io/<repo>/`.

## Updating the in-browser compiler

`scripts/build-teavm-javac.sh` rebuilds `vendor/teavm-javac/` from a pinned teavm-javac commit.
It needs JDK 22+ (25 works). The prebuilt files on teavm.org are older and can't resolve
`wait()`/`notify()`.

## Credits and licences

- TeaVM and teavm-javac by Alexey Andreev: Apache-2.0.
- OpenJDK javac (inside `compiler.wasm`): GPLv2 with the Classpath Exception; jdk25u revision and
  source links in `vendor/teavm-javac/SOURCE.md`, licence texts in `vendor/teavm-javac/openjdk/`.
- CodeMirror: MIT, loaded from esm.sh.
- Car icon: Font Awesome Free 6. Icons CC BY 4.0, font SIL OFL 1.1.

The deployed site carries these licence texts under `licenses/`, linked from the page footer.
