// Warraq's Phonon bridge: loads Phonon checkpoints served by the app and speaks through Web Audio.
import { PhononTTS } from './index.js';

const bridge = window.WarraqPhonon;
function post(obj) {
  try { bridge && bridge.post(JSON.stringify(obj)); } catch (e) { console.error('bridge post failed', e); }
}
const abs = (p) => new URL(p, import.meta.url).href;

let model = null;
let modelKey = null;
let loadingKey = null;
let loadingPromise = null;
let blobWorkerUrl = null;
const active = new Map();

function baseFor(lang) { return `https://warraq.phonon/models/${lang}`; }

function modelSpec(lang) {
  const base = baseFor(lang);
  return {
    weights: { q8: `${base}/model.q8.gguf` },
    tokenizer: `${base}/tokenizer.json`,
    config: `${base}/config.json`,
    voices: { default: `${base}/default-voice.safetensors` },
    defaultVoice: 'default',
  };
}

// Android WebView refuses to start a Worker loaded straight from our intercepted https origin,
// while a blob: module worker can import the same absolute-origin modules. Fetch worker.js,
// rewrite its relative specifiers to absolute asset URLs, and run it from a blob URL.
async function getWorkerUrl() {
  if (blobWorkerUrl) return blobWorkerUrl;
  let src = await (await fetch(abs('./worker.js'))).text();
  src = src.replace(/(from\s*)(['"])\.\/([^'"]+)\2/g, (_, pre, q, p) => `${pre}${q}${abs('./' + p)}${q}`);
  src = src.replace(/(import\s*\(\s*)(['"])\.\/([^'"]+)\2\s*\)/g, (_, pre, q, p) => `${pre}${q}${abs('./' + p)}${q})`);
  src = src.replace(/new URL\((['"])\.\/([^'"]+)\1,\s*import\.meta\.url\)/g, (_, q, p) => `new URL(${q}${abs('./' + p)}${q})`);
  blobWorkerUrl = URL.createObjectURL(new Blob([src], { type: 'text/javascript' }));
  return blobWorkerUrl;
}

async function getModel(lang, delta) {
  // Quantize the condition to two decimals so tiny rate slider jitter doesn't reload the model.
  const d = Math.round((Number(delta) || 0) * 100) / 100;
  const key = lang + '|' + d;
  if (model && modelKey === key) return model;
  if (loadingPromise && loadingKey === key) return loadingPromise;
  if (loadingPromise) {
    try { await loadingPromise; } catch (_) {}
    if (model && modelKey === key) return model;
  }
  if (model) {
    try { model.dispose(); } catch (_) {}
    model = null; modelKey = null;
  }
  loadingKey = key;
  loadingPromise = (async () => {
    const workerUrl = await getWorkerUrl();
    const opts = {
      lang,
      model: modelSpec(lang),
      cache: false,
      threads: 1,
      device: 'cpu',
      quant: 'q8',
      workerUrl,
      wasmUrl: abs('./wasm/phonon_tts_bg.wasm'),
      simdWasmUrl: abs('./wasm/phonon_tts_simd_bg.wasm'),
      onProgress: (p) => post({ type: 'progress', lang, file: p.file, loaded: p.loaded, total: p.total, cached: p.cached }),
    };
    if (d !== 0) opts.conditions = { duration_delta: d };
    const inst = await PhononTTS.load(opts);
    if (loadingKey !== key) { try { inst.dispose(); } catch (_) {} }
    else {
      model = inst; modelKey = key;
      post({ type: 'ready', lang, delta: d, sampleRate: inst.sampleRate, voices: inst.voices, languages: inst.languages, device: inst.device, threads: inst.threads, threadsReason: inst.threadsReason });
    }
    return model;
  })().catch((err) => {
    post({ type: 'error', lang, message: String(err && err.message ? err.message : err) });
    throw err;
  }).finally(() => {
    if (loadingKey === key) { loadingPromise = null; loadingKey = null; }
  });
  return loadingPromise;
}

function f32ToBase64(f32) {
  const u8 = new Uint8Array(f32.buffer, f32.byteOffset, f32.byteLength);
  let out = '';
  const step = 0x8000;
  for (let i = 0; i < u8.length; i += step) {
    out += String.fromCharCode.apply(null, u8.subarray(i, Math.min(u8.length, i + step)));
  }
  return btoa(out);
}

async function speak(request) {
  const { token, lang, text, voice, rate, delta, partIndex, first, last } = request;
  const rec = { token, cancelled: false, ctrl: new AbortController() };
  active.set(token, rec);
  let stream = null;
  try {
    const inst = await getModel(lang, delta);
    if (rec.cancelled) { post({ type: 'cancelled', token }); return; }
    const wanted = voice || 'default';
    if (wanted !== 'default' && !inst.voices.includes(wanted)) {
      await inst.addVoice(wanted, `${baseFor(lang)}/voices/${encodeURIComponent(wanted)}.safetensors`);
    }
    if (rec.cancelled) { post({ type: 'cancelled', token }); return; }
    const speechOpts = { signal: rec.ctrl.signal };
    if (wanted !== 'default') speechOpts.voice = wanted;
    stream = inst.stream(text, speechOpts);
    stream.done.catch(() => {});
    let started = false;
    let frames = 0;
    for await (const pcm of stream) {
      if (rec.cancelled) break;
      if (!pcm || pcm.length === 0) continue;
      if (!started) {
        started = true;
        post({ type: 'start', token, lang, partIndex });
      }
      const ok = bridge.pcm(token, f32ToBase64(pcm));
      frames += pcm.length;
      if (ok === false) {
        rec.cancelled = true;
        try { rec.ctrl.abort(); } catch (_) {}
        break;
      }
    }
    if (rec.cancelled) {
      post({ type: 'cancelled', token });
      return;
    }
    post({ type: 'streamEnd', token, lang, partIndex, first, last, frames });
  } catch (err) {
    if (!rec.cancelled) post({ type: 'error', token, partIndex, message: String(err && err.message ? err.message : err) });
    else post({ type: 'cancelled', token });
  } finally {
    active.delete(token);
  }
}

function stopAll() {
  for (const rec of active.values()) {
    rec.cancelled = true;
    try { rec.ctrl.abort(); } catch (_) {}
  }
  active.clear();
}

async function warmup(lang, delta) {
  const d = Math.round((Number(delta) || 0) * 100) / 100;
  const key = lang + '|' + d;
  if (model && modelKey === key) return;
  // Never disturb an active utterance or a model load in progress just to pre-warm another key.
  if (active.size > 0 || loadingPromise) return;
  try { await getModel(lang, delta); } catch (_) {}
}

window.wp = {
  speak: (json) => { try { speak(JSON.parse(json)); } catch (e) { console.error(e); } },
  stop: () => { try { stopAll(); } catch (e) { console.error(e); } },
  warmup: (lang, delta) => { warmup(lang, delta); },
  dispose: () => { stopAll(); if (model) { try { model.dispose(); } catch (_) {} model = null; modelKey = null; } },
};

console.log('[warraq-phonon] bridge ready, crossOriginIsolated=' + self.crossOriginIsolated);
post({ type: 'pageReady' });
