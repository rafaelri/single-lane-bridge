// Page: editor, storage, painting, output and the two workers. Never runs student code.
const V = new URL(import.meta.url).searchParams.get("v") || "dev";
const versioned = (path) => `${path}?v=${V}`;

const STORAGE_KEY = "single-lane-bridge.source";
const DEBOUNCE_MS = 1500;
const WATCHDOG_MS = 3000;
const OUTPUT_CAP = 100_000;
const STATUS = {
  preparing: "Preparing compiler…",
  building: "Building…",
  built: (t) => `✔ Built ${t} — simulation restarted`,
  failedRunning: "✘ Not built — previous version still running",
  failedNothing: "✘ Not built — no controller running yet",
  collision: "Collision: cars from both sides on the bridge",
  stalled: "Simulation not responding — busy loop or deadlock?",
  crashed: (why) => `✘ Simulation crashed — ${why}`,
};
const STORAGE_BLOCKED = "Your browser is blocking storage — your work will not be saved";

const $ = (id) => document.getElementById(id);

// ---------- storage ----------
let storageOk = true;
function loadSaved() {
  try {
    return localStorage.getItem(STORAGE_KEY);
  } catch {
    storageOk = false;
    $("notice").textContent = STORAGE_BLOCKED;
    return null;
  }
}
function save(text) {
  if (!storageOk) return;
  try {
    localStorage.setItem(STORAGE_KEY, text);
  } catch {
    storageOk = false;
    $("notice").textContent = STORAGE_BLOCKED;
  }
}

// ---------- output (batched, capped) ----------
let pendingOutput = "";
function appendOutput(text) {
  pendingOutput += text;
  if (pendingOutput.length > OUTPUT_CAP) pendingOutput = pendingOutput.slice(-OUTPUT_CAP);
}
function clearOutput() {
  pendingOutput = "";
  $("output").textContent = "";
}
function flushOutput() {
  if (!pendingOutput) return;
  const el = $("output");
  const atBottom = el.scrollTop + el.clientHeight >= el.scrollHeight - 4;
  el.textContent = (el.textContent + pendingOutput).slice(-OUTPUT_CAP);
  pendingOutput = "";
  if (atBottom) el.scrollTop = el.scrollHeight;
}

// ---------- status ----------
let buildStatus = STATUS.preparing;
let lastFrame = "";
let lastFrameAt = 0;
let simWorker = null;
let simEverRan = false;
let simCrash = null; // why the running simulation died, or null

function currentStatus() {
  if (simCrash && buildStatus.startsWith("✔")) return STATUS.crashed(simCrash); // a newer build status wins
  if (simWorker && performance.now() - lastFrameAt > WATCHDOG_MS) return STATUS.stalled;
  if (/,1(;|$)/.test(lastFrame)) return STATUS.collision;
  return buildStatus;
}

// ---------- painting ----------
const ROAD = { W: 960, H: 320, BS: 400, BE: 560, RAMP: 70, YR: 196, YL: 124, YB: 160, LANE: 26, CAR: 44 };
const ctx = $("road").getContext("2d");

function paintRoad() {
  const { W, H, BS, BE, RAMP, YR, YL, YB, LANE } = ROAD;
  ctx.fillStyle = "#4f7f3a";
  ctx.fillRect(0, 0, W, H);
  // river under the bridge
  ctx.fillStyle = "#2f6fa8";
  ctx.fillRect(BS - 30, 0, BE - BS + 60, H);
  ctx.fillStyle = "#3b82c4";
  for (let y = 10; y < H; y += 34) ctx.fillRect(BS - 20 + (y % 3) * 12, y, 40, 3);
  // approach roads: two lanes narrowing to one lane on the bridge
  ctx.fillStyle = "#3d3d42";
  const top = YL - LANE, bottom = YR + LANE, deckTop = YB - LANE, deckBottom = YB + LANE;
  ctx.beginPath();
  ctx.moveTo(0, top); ctx.lineTo(BS - RAMP, top); ctx.lineTo(BS, deckTop);
  ctx.lineTo(BE, deckTop); ctx.lineTo(BE + RAMP, top); ctx.lineTo(W, top);
  ctx.lineTo(W, bottom); ctx.lineTo(BE + RAMP, bottom); ctx.lineTo(BE, deckBottom);
  ctx.lineTo(BS, deckBottom); ctx.lineTo(BS - RAMP, bottom); ctx.lineTo(0, bottom);
  ctx.closePath();
  ctx.fill();
  // bridge deck and railings
  ctx.fillStyle = "#6b5b4b";
  ctx.fillRect(BS, deckTop, BE - BS, deckBottom - deckTop);
  ctx.fillStyle = "#c9b79c";
  ctx.fillRect(BS, deckTop - 6, BE - BS, 5);
  ctx.fillRect(BS, deckBottom + 1, BE - BS, 5);
  for (let x = BS; x <= BE; x += 20) {
    ctx.fillRect(x, deckTop - 9, 3, 9);
    ctx.fillRect(x, deckBottom + 1, 3, 9);
  }
  // dashed centre line on the two-lane parts
  ctx.strokeStyle = "#e8d36a";
  ctx.lineWidth = 2;
  ctx.setLineDash([16, 12]);
  ctx.beginPath();
  ctx.moveTo(0, YB); ctx.lineTo(BS - RAMP, YB);
  ctx.moveTo(BE + RAMP, YB); ctx.lineTo(W, YB);
  ctx.stroke();
  ctx.setLineDash([]);
  // edge lines
  ctx.strokeStyle = "#d8d8d8";
  ctx.beginPath();
  ctx.moveTo(0, top + 3); ctx.lineTo(BS - RAMP, top + 3);
  ctx.moveTo(BE + RAMP, top + 3); ctx.lineTo(W, top + 3);
  ctx.moveTo(0, bottom - 3); ctx.lineTo(BS - RAMP, bottom - 3);
  ctx.moveTo(BE + RAMP, bottom - 3); ctx.lineTo(W, bottom - 3);
  ctx.stroke();
}

const CAR_GLYPH = ""; // Font Awesome car-side
function paintCars(frame) {
  if (!frame) return;
  ctx.font = '900 36px "Font Awesome 6 Free"';
  ctx.textBaseline = "middle";
  for (const part of frame.split(";")) {
    const [, dir, xs, ys, crashed] = part.split(",");
    const x = Number(xs), y = Number(ys);
    ctx.save();
    if (crashed === "1") {
      ctx.shadowColor = "#ff9800";
      ctx.shadowBlur = 24;
    }
    // the car-side glyph faces right: draw red cars as-is, mirror blue ones
    if (dir === "R") {
      ctx.fillStyle = "#d33";
      ctx.fillText(CAR_GLYPH, x, y);
    } else {
      ctx.fillStyle = "#36c";
      ctx.translate(x + ROAD.CAR, y);
      ctx.scale(-1, 1);
      ctx.fillText(CAR_GLYPH, 0, 0);
    }
    ctx.restore();
  }
}

function animate() {
  paintRoad();
  paintCars(lastFrame);
  flushOutput();
  const s = currentStatus();
  if ($("status").textContent !== s) $("status").textContent = s;
  requestAnimationFrame(animate);
}

// ---------- simulation worker ----------
function startSimulation(wasm) {
  if (simWorker) simWorker.terminate();
  clearOutput();
  lastFrame = "";
  window.__lastFrame = "";
  simCrash = null;
  lastFrameAt = performance.now();
  const worker = new Worker(versioned("sim-worker.js"), { type: "module" });
  worker.onmessage = (e) => {
    if (worker !== simWorker) return; // message from a terminated simulation
    const m = e.data;
    if (m.type === "frame") {
      lastFrame = m.data;
      window.__lastFrame = m.data;
      lastFrameAt = performance.now();
    } else if (m.type === "output") {
      appendOutput(m.text);
    } else if (m.type === "crashed") {
      reportCrash(m.message);
    }
  };
  // Anything the worker itself could not catch (it normally reports "crashed" first).
  worker.onerror = (ev) => {
    ev.preventDefault();
    if (worker === simWorker) reportCrash(ev.message || "unknown error");
  };
  simWorker = worker;
  simEverRan = true;
  worker.postMessage({ type: "start", wasm, version: V }, [wasm.buffer]);
}

function reportCrash(message) {
  if (simCrash) return; // report the first failure only
  const why = String(message).split("\n")[0].replace(/^Uncaught /, "").slice(0, 120) || "unknown error";
  simCrash = why;
  appendOutput(`Program stopped: ${why}\n`);
}

// ---------- builder worker ----------
let generation = 0;
let builderReady = false;
const builder = new Worker(versioned("builder-worker.js"), { type: "module" });
builder.onmessage = (e) => {
  const m = e.data;
  if (m.type === "ready") {
    builderReady = true;
    requestBuild();
  } else if (m.type === "result") {
    if (m.generation !== generation) return; // superseded by a newer edit
    window.__results = (window.__results || 0) + 1; // test hook: number of build results applied
    if (m.ok) {
      startSimulation(m.wasm);
      buildStatus = STATUS.built(new Date().toTimeString().slice(0, 8));
    } else {
      buildStatus = simEverRan && !simCrash ? STATUS.failedRunning : STATUS.failedNothing;
      clearOutput();
      appendOutput(m.messages + "\n");
    }
  } else if (m.type === "fatal") {
    buildStatus = "✘ The compiler could not start";
    appendOutput(m.message + "\n");
  }
};

function requestBuild() {
  if (!builderReady || !view) return; // both the compiler and the editor must be up
  generation++;
  buildStatus = STATUS.building;
  builder.postMessage({ type: "build", generation, source: getText() });
}

// ---------- editor ----------
let view;
let debounce = null;
function getText() {
  return view.state.doc.toString();
}
function setText(text) {
  view.dispatch({ changes: { from: 0, to: view.state.doc.length, insert: text } });
}
function onEdit() {
  save(getText()); // every change, so a reload right after typing loses nothing
  clearTimeout(debounce);
  debounce = setTimeout(requestBuild, DEBOUNCE_MS);
}
addEventListener("pagehide", () => { if (view) save(getText()); });

// ---------- no copy/paste (a deterrent; devtools can still get around it) ----------
const NO_CLIPBOARD = "Copy and paste are disabled in the editor.";
let noticeTimer;
function blockClipboard(event) {
  event.preventDefault();
  if (storageOk) {
    $("notice").textContent = NO_CLIPBOARD;
    clearTimeout(noticeTimer);
    noticeTimer = setTimeout(() => { if (storageOk) $("notice").textContent = ""; }, 3000);
  }
  return true;
}

async function start() {
  requestAnimationFrame(animate);
  const [{ EditorView, basicSetup }, { java }, template] = await Promise.all([
    import("https://esm.sh/codemirror@6.0.1"),
    import("https://esm.sh/@codemirror/lang-java@6.0.1"),
    fetch(versioned("DefaultTrafficController.java")).then((r) => r.text()),
    document.fonts.load('900 36px "Font Awesome 6 Free"'),
  ]);
  const saved = loadSaved();
  view = new EditorView({
    doc: saved ?? template,
    extensions: [basicSetup, java(),
      EditorView.domEventHandlers({
        copy: blockClipboard, cut: blockClipboard, paste: blockClipboard,
        drop: blockClipboard, dragstart: blockClipboard,
      }),
      EditorView.updateListener.of((u) => { if (u.docChanged) onEdit(); })],
    parent: $("editor"),
  });
  $("add-left").onclick = () => simWorker && simWorker.postMessage({ type: "add", dir: "R" });
  $("add-right").onclick = () => simWorker && simWorker.postMessage({ type: "add", dir: "L" });
  $("reset").onclick = () => {
    if (confirm("Replace your code with the original template? This cannot be undone.")) setText(template);
  };
  window.__template = template;
  window.__editor = { getText, setText };
  requestBuild(); // no-op if the builder isn't ready yet; it builds when it reports ready
}

start();
