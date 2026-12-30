import { VOICEOVER_SEGMENTS } from "./voiceoverTimings";

// 30fps delivers crisp motion with 2x faster local WebGL rendering (~1,048 frames vs 2,096)
export const FPS = 30;

// Transition durations (frames @ 30fps)
export const T_HOOK_TO_REVEAL = 11;
export const T_CSV_TO_STUDY = 11;
export const T_STUDY_TO_TRUST = 10;

// Overlay durations (do not shorten timeline)
export const O_REVEAL_TO_CSV = 15;
export const O_TRUST_TO_OUTRO = 16;

// Dynamic scene durations derived from Kokoro TTS segment lengths so zero words ever clip
export const HOOK_DURATION = Math.max(
  105,
  Math.ceil((VOICEOVER_SEGMENTS.hook.durationSec + 0.35) * FPS)
);
export const REVEAL_DURATION = 132; // 4.4s (reveal VO bridges cleanly via L-cut into CSV entrance)
export const CSV_DURATION = 234; // 7.8s
export const STUDY_DURATION = Math.max(
  240,
  Math.ceil((VOICEOVER_SEGMENTS.study.durationSec + 2.0) * FPS)
);

// 3 equal beats for Trust Montage, guaranteed longer than the full trust VO + breathing room
const TRUST_MIN_FRAMES = Math.ceil(
  (VOICEOVER_SEGMENTS.trust.durationSec + 0.55) * FPS
);
export const TRUST_BEAT_DURATION = Math.max(44, Math.ceil(TRUST_MIN_FRAMES / 3));
export const TRUST_DURATION = TRUST_BEAT_DURATION * 3;

export const OUTRO_DURATION = Math.max(
  120,
  Math.ceil((VOICEOVER_SEGMENTS.outro.durationSec + 0.75) * FPS)
);

// Exact scene start frames accounting for TransitionSeries overlaps
export const HOOK_START = 0;
export const REVEAL_START = HOOK_START + HOOK_DURATION - T_HOOK_TO_REVEAL;
export const CSV_START = REVEAL_START + REVEAL_DURATION;
export const STUDY_START = CSV_START + CSV_DURATION - T_CSV_TO_STUDY;
export const TRUST_START = STUDY_START + STUDY_DURATION - T_STUDY_TO_TRUST;
export const OUTRO_START = TRUST_START + TRUST_DURATION;

export const TOTAL_DURATION_IN_FRAMES = OUTRO_START + OUTRO_DURATION;

// Voiceover placement (frames) — zero overlaps, zero clipped endings
export const VO_HOOK_FROM = 3;
export const VO_REVEAL_FROM = Math.max(
  REVEAL_START + 6,
  VO_HOOK_FROM + Math.ceil((VOICEOVER_SEGMENTS.hook.durationSec + 0.25) * FPS)
);
export const VO_CSV_FROM = Math.max(
  CSV_START + 15,
  VO_REVEAL_FROM +
    Math.ceil((VOICEOVER_SEGMENTS.reveal.durationSec + 0.35) * FPS)
);
export const VO_STUDY_FROM = Math.max(
  STUDY_START + 8,
  VO_CSV_FROM + Math.ceil((VOICEOVER_SEGMENTS.csv.durationSec + 0.3) * FPS)
);
export const VO_TRUST_FROM = Math.max(
  TRUST_START + 4,
  VO_STUDY_FROM + Math.ceil((VOICEOVER_SEGMENTS.study.durationSec + 0.35) * FPS)
);
export const VO_OUTRO_FROM = Math.max(
  OUTRO_START + 7,
  VO_TRUST_FROM + Math.ceil((VOICEOVER_SEGMENTS.trust.durationSec + 0.35) * FPS)
);
