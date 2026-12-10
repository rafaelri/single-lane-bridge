// Spike: compile a controller in a worker with teavm-javac, run the result in another worker.
const SRC = (marker) => `package bridge;
public class DefaultTrafficController implements TrafficController {
    private int right, left, count;
    public synchronized void enterLeft() throws InterruptedException {
        while (left > 0) wait();
        right++;
        count++;
        System.out.println("${marker} " + count);
    }
    public synchronized void leaveRight() { right--; notifyAll(); }
    public synchronized void enterRight() throws InterruptedException {
        while (right > 0) wait();
        left++;
    }
    public synchronized void leaveLeft() { left--; notifyAll(); }
}`;

const log = (s) => { document.getElementById("log").textContent += "\n" + s; };
const result = { frames: 0, bothDirections: false, crashSeen: false, stdout: "", rawCodes: [] };

const builder = new Worker("spike-builder.js", { type: "module" });
const ask = (msg) => new Promise((resolve) => {
    builder.onmessage = (e) => resolve(e.data);
    builder.postMessage(msg);
});

const t0 = performance.now();
const ready = await ask({ type: "init" });
result.loadMs = Math.round(performance.now() - t0);
log("env loaded in " + result.loadMs + " ms " + JSON.stringify(ready));

const first = await ask({ type: "build", source: SRC("ação") });
Object.assign(result, { compileMs: first.compileMs, generateMs: first.generateMs, outputFiles: first.outputFiles,
                        firstOk: first.ok, diagnostics: first.diagnostics });
log("first build: " + JSON.stringify({ ...first, wasm: undefined }));

const second = await ask({ type: "build", source: SRC("second") });
result.secondBuildMs = second.compileMs + second.generateMs;
log("second build: " + JSON.stringify({ ...second, wasm: undefined }));

if (first.ok) {
    const sim = new Worker("spike-sim.js", { type: "module" });
    sim.onmessage = (e) => {
        const m = e.data;
        if (m.type === "frame") {
            result.frames++;
            if (m.data.includes(",R,") && m.data.includes(",L,")) result.bothDirections = true;
            if (/,1(;|$)/.test(m.data)) result.crashSeen = true;
        } else if (m.type === "output") {
            result.stdout += m.text;
            if (m.codes) result.rawCodes.push(m.codes);
        } else if (m.type === "error") {
            result.simError = m.message;
        }
    };
    sim.postMessage({ type: "start", wasm: first.wasm, commands: ["R", "R", "L"] });
    await new Promise((r) => setTimeout(r, 9000));
}
log(JSON.stringify(result, null, 1));
window.SPIKE = result;
