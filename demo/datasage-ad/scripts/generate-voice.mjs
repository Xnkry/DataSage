import { execFileSync } from "node:child_process";
import fs from "node:fs";
import path from "node:path";
import { KokoroTTS } from "kokoro-js";

const MODEL_ID = "onnx-community/Kokoro-82M-ONNX";

// Parse CLI args: node scripts/generate-voice.mjs [voiceId] [speed]
// Popular voices: am_michael, bm_george, am_fenrir, af_heart, bf_emma
const voice = process.argv[2] || "bm_george";
const speed = Number(process.argv[3] || "1.0");

const SEGMENTS = [
  {
    id: "hook",
    text: "Your data shouldn't have to leave your laptop just to make sense.",
  },
  {
    id: "reveal",
    text: "Meet DataSage — a local AI data science studio powered by DuckDB.",
  },
  {
    id: "csv",
    text: "Drop in any CSV, ask a question,",
  },
  {
    id: "study",
    text: "and get instant statistical studies, review insights, and interactive charts in seconds.",
  },
  {
    id: "trust",
    text: "No cloud uploads. No API limits. Raw rows never leave your device.",
  },
  {
    id: "outro",
    text: "Every dataset has a story. Find yours locally with DataSage.",
  },
];

const SILENCE_GAP_SEC = 0.45;
const TAIL_PAD_SEC = 0.35;

/**
 * Encode a mono Float32Array into a 16-bit PCM WAV Buffer.
 */
function encodeWav(samples, sampleRate) {
  const numChannels = 1;
  const bitsPerSample = 16;
  const byteRate = (sampleRate * numChannels * bitsPerSample) / 8;
  const blockAlign = (numChannels * bitsPerSample) / 8;
  const dataSize = samples.length * 2;
  const buffer = Buffer.alloc(44 + dataSize);

  buffer.write("RIFF", 0);
  buffer.writeUInt32LE(36 + dataSize, 4);
  buffer.write("WAVE", 8);
  buffer.write("fmt ", 12);
  buffer.writeUInt32LE(16, 16); // PCM chunk size
  buffer.writeUInt16LE(1, 20); // PCM format
  buffer.writeUInt16LE(numChannels, 22);
  buffer.writeUInt32LE(sampleRate, 24);
  buffer.writeUInt32LE(byteRate, 28);
  buffer.writeUInt16LE(blockAlign, 32);
  buffer.writeUInt16LE(bitsPerSample, 34);
  buffer.write("data", 36);
  buffer.writeUInt32LE(dataSize, 40);

  let offset = 44;
  for (let i = 0; i < samples.length; i++) {
    const s = Math.max(-1, Math.min(1, samples[i]));
    buffer.writeInt16LE(s < 0 ? Math.round(s * 0x8000) : Math.round(s * 0x7fff), offset);
    offset += 2;
  }
  return buffer;
}

/**
 * Trim near-silent leading/trailing samples while preserving natural breath tails.
 */
function trimSilence(samples, sampleRate, threshold = 0.004) {
  let start = 0;
  while (start < samples.length && Math.abs(samples[start]) < threshold) {
    start++;
  }
  let end = samples.length - 1;
  while (end > start && Math.abs(samples[end]) < threshold) {
    end--;
  }
  const leadPad = Math.round(0.03 * sampleRate);
  const tailPad = Math.round(0.14 * sampleRate);
  return samples.slice(
    Math.max(0, start - leadPad),
    Math.min(samples.length, end + tailPad)
  );
}

async function main() {
  console.log(`Loading Kokoro TTS (${MODEL_ID}, q8) with voice="${voice}", speed=${speed}...`);
  const tts = await KokoroTTS.from_pretrained(MODEL_ID, {
    dtype: "q8",
    device: "cpu",
  });

  const chunks = [];
  const timings = {};
  let sampleRate = 24000;
  let cursorSamples = 0;

  for (const seg of SEGMENTS) {
    console.log(`  Synthesizing [${seg.id}]: "${seg.text}"`);
    const raw = await tts.generate(seg.text, { voice, speed });
    sampleRate = raw.sampling_rate;
    const trimmed = trimSilence(raw.audio, sampleRate);

    const startSec = cursorSamples / sampleRate;
    const durationSec = trimmed.length / sampleRate;
    const endSec = startSec + durationSec;

    timings[seg.id] = {
      startSec: Number(startSec.toFixed(3)),
      endSec: Number(endSec.toFixed(3)),
      durationSec: Number(durationSec.toFixed(3)),
    };

    chunks.push(trimmed);
    cursorSamples += trimmed.length;

    const gapSamples = Math.round(SILENCE_GAP_SEC * sampleRate);
    chunks.push(new Float32Array(gapSamples));
    cursorSamples += gapSamples;
  }

  // Extra tail silence so the last word never gets clipped by encoder frames
  const tailSamples = Math.round(TAIL_PAD_SEC * sampleRate);
  chunks.push(new Float32Array(tailSamples));
  cursorSamples += tailSamples;

  const combined = new Float32Array(cursorSamples);
  let writeOffset = 0;
  for (const chunk of chunks) {
    combined.set(chunk, writeOffset);
    writeOffset += chunk.length;
  }

  const publicDir = path.resolve("public");
  fs.mkdirSync(publicDir, { recursive: true });
  const wavPath = path.join(publicDir, "voiceover.wav");
  const mp3Path = path.join(publicDir, "voiceover.mp3");

  fs.writeFileSync(wavPath, encodeWav(combined, sampleRate));
  console.log(`Wrote ${wavPath} (${(cursorSamples / sampleRate).toFixed(2)}s @ ${sampleRate}Hz)`);

  // Convert to high-quality normalized MP3 for fast Remotion scrubbing & rendering
  execFileSync("ffmpeg", [
    "-y",
    "-v",
    "error",
    "-i",
    wavPath,
    "-af",
    "loudnorm=I=-16:TP=-1.5:LRA=11",
    "-codec:a",
    "libmp3lame",
    "-b:a",
    "192k",
    mp3Path,
  ]);
  console.log(`Encoded ${mp3Path}`);

  const probedDuration = execFileSync("ffprobe", [
    "-v",
    "error",
    "-show_entries",
    "format=duration",
    "-of",
    "default=noprint_wrappers=1:nokey=1",
    mp3Path,
  ])
    .toString()
    .trim();

  console.log(`ffprobe verified duration: ${probedDuration}s`);
  console.log("Segment timings:", JSON.stringify(timings, null, 2));

  // Write TypeScript timings module so Remotion stays 100% synced even when swapping voices
  const timingsTsPath = path.resolve("src", "voiceoverTimings.ts");
  const tsContent = `// Auto-generated by scripts/generate-voice.mjs (voice: ${voice}, speed: ${speed})
export type VoiceSegmentTiming = {
  readonly startSec: number;
  readonly endSec: number;
  readonly durationSec: number;
};

export const VOICEOVER_VOICE = ${JSON.stringify(voice)};
export const VOICEOVER_TOTAL_DURATION_SEC = ${Number(probedDuration)};

export const VOICEOVER_SEGMENTS = ${JSON.stringify(timings, null, 2)} as const;
`;
  fs.writeFileSync(timingsTsPath, tsContent);
  console.log(`Updated ${timingsTsPath}`);
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
