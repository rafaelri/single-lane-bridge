import { load } from "./teavm/compiler.wasm-runtime.js";

let codes = [];
function putchar(c) {
    if (c === 10) {
        // TeaVM hands over UTF-16 code units, one per call
        self.postMessage({ type: "output", text: String.fromCharCode(...codes) + "\n", codes: codes.slice() });
        codes = [];
    } else {
        codes.push(c);
    }
}

self.onmessage = async (e) => {
    const msg = e.data;
    if (msg.type === "start") {
        self.__commands = msg.commands || [];
        try {
            const app = await load(msg.wasm, {
                installImports(o) {
                    o.teavmConsole.putcharStdout = putchar;
                    o.teavmConsole.putcharStderr = putchar;
                },
            });
            app.exports.main([]);
        } catch (err) {
            self.postMessage({ type: "error", message: String(err && err.stack || err) });
        }
    }
};
