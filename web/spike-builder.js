import { load } from "./teavm/compiler.wasm-runtime.js";

const bin = async (path) => new Int8Array(await (await fetch(path)).arrayBuffer());
let compiler;
let diagnostics = [];

self.onmessage = async (e) => {
    const msg = e.data;
    try {
        if (msg.type === "init") {
            const [mod, sdk, classlib, simJar] = await Promise.all([
                load(new URL("teavm/compiler.wasm", import.meta.url).href),
                bin("teavm/compile-classlib-teavm.bin"),
                bin("teavm/runtime-classlib-teavm.bin"),
                bin("sim.jar"),
            ]);
            compiler = mod.exports.createCompiler();
            compiler.onDiagnostic((d) => diagnostics.push(
                `${d.type} ${d.severity} ${d.fileName}:${d.lineNumber} ${d.message}`));
            compiler.setSdk(sdk);
            compiler.setTeaVMClasslib(classlib);
            compiler.addJarFile(simJar);
            self.postMessage({ type: "ready" });
        } else if (msg.type === "build") {
            diagnostics = [];
            compiler.clearSourceFiles();
            compiler.clearOutputFiles();
            compiler.addSourceFile("DefaultTrafficController.java", msg.source);
            const t0 = performance.now();
            const compiled = compiler.compile();
            const t1 = performance.now();
            const outputFiles = Array.from(compiler.listOutputFiles());
            let generated = false;
            if (compiled) {
                generated = await compiler.generateWebAssembly({ outputName: "app", mainClass: "bridge.sim.Main" });
            }
            const t2 = performance.now();
            const wasm = generated ? compiler.getWebAssemblyOutputFile("app.wasm") : null;
            self.postMessage({
                type: "result", ok: generated, compiled, outputFiles, diagnostics,
                compileMs: Math.round(t1 - t0), generateMs: Math.round(t2 - t1),
                wasmBytes: wasm ? wasm.length : 0, wasm,
            });
        }
    } catch (err) {
        self.postMessage({ type: "result", ok: false, error: String(err && err.stack || err), diagnostics });
    }
};
