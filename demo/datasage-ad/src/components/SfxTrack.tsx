import React from "react";
import { Audio } from "@remotion/media";
import {
  ding,
  mouseClick,
  shutterModern,
  uiSwitch,
  whip,
  whoosh,
} from "@remotion/sfx";
import {
  CSV_START,
  OUTRO_START,
  REVEAL_START,
  STUDY_START,
  TRUST_BEAT_DURATION,
  TRUST_START,
} from "../timeline";

/**
 * Subtle commercial sound design synced dynamically to TransitionSeries cuts,
 * UI actions, camera zooms, and the 3-beat trust montage (30fps).
 * Balanced cleanly below the Kokoro voiceover.
 */
export const SfxTrack: React.FC = () => {
  return (
    <>
      {/* Hook -> Brand Reveal (blurSlide) */}
      <Audio src={whoosh} from={REVEAL_START - 2} volume={0.13} playbackRate={1.05} />

      {/* Brand Reveal -> CSV Import (BlueLightLeak flash) */}
      <Audio src={whip} from={CSV_START - 4} volume={0.11} playbackRate={0.92} />

      {/* CSV file selected & instant KPI cards pop */}
      <Audio src={mouseClick} from={CSV_START + 51} volume={0.15} />
      <Audio src={uiSwitch} from={CSV_START + 64} volume={0.1} />

      {/* CSV Import -> AI Study (crossZoom) */}
      <Audio src={whoosh} from={STUDY_START - 3} volume={0.14} playbackRate={1.12} />

      {/* AI Executive Study renders & camera zooms in */}
      <Audio src={uiSwitch} from={STUDY_START + 49} volume={0.11} />

      {/* AI Study -> Interactive Charts crossfade */}
      <Audio src={shutterModern} from={STUDY_START + 130} volume={0.09} />

      {/* AI Study -> Trust Montage (blurSlide) */}
      <Audio src={whip} from={TRUST_START - 3} volume={0.13} playbackRate={1.05} />

      {/* Trust Montage 3 rhythmic beats */}
      <Audio src={uiSwitch} from={TRUST_START + 2} volume={0.13} />
      <Audio
        src={uiSwitch}
        from={TRUST_START + TRUST_BEAT_DURATION + 2}
        volume={0.14}
        playbackRate={1.08}
      />
      <Audio
        src={shutterModern}
        from={TRUST_START + TRUST_BEAT_DURATION * 2 + 2}
        volume={0.15}
      />

      {/* Trust Montage -> Outro (BlueLightLeak flash) */}
      <Audio src={whoosh} from={OUTRO_START - 4} volume={0.13} playbackRate={0.86} />
      <Audio src={ding} from={OUTRO_START + 9} volume={0.08} />
    </>
  );
};
