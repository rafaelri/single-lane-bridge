// Simulation worker: runs one compiled program. Terminated (never reused) when a new build arrives.
const V = new URL(self.location.href).searchParams.get("v") || "dev";
const OUTPUT_CHUNK_CAP = 100_000;
const FLUSH_MS = 100;

let chunk = "";
let lastFlush = 0;

function flush() {
  if (chunk) self.postMessage({ type: "output", text: chunk });
  chunk = "";
  lastFlush = performance.now();
}

// TeaVM hands over one UTF-16 code unit per call. Flush by time even while Java code is busy-looping,
// because timers can't fire then.
function putchar(c) {
  chunk += String.fromCharCode(c);
  if (chunk.length > OUTPUT_CHUNK_CAP) chunk = chunk.slice(-OUTPUT_CHUNK_CAP);
  if (c === 10 && performance.now() - lastFlush > FLUSH_MS) flush();
}
setInterval(flush, FLUSH_MS);

self.__commands = [];

self.onmessage = async (e) => {
  const m = e.data;
  if (m.type === "add") {
    self.__commands.push(m.dir);
  } else if (m.type === "start") {
    try {
      const { load } = await import(new URL(`teavm/compiler.wasm-runtime.js?v=${V}`, self.location.href).href);
      const app = await load(m.wasm, {
        installImports(o) {
          o.teavmConsole.putcharStdout = putchar;
          o.teavmConsole.putcharStderr = putchar;
        },
      });
      app.exports.main([]);
    } catch (err) {
      flush();
      self.postMessage({ type: "crashed", message: String(err && err.message || err) });
    }
  }
};
