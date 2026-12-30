import React from "react";
import { TransitionSeries, springTiming } from "@remotion/transitions";
import { blurSlide } from "@remotion/transitions/blur-slide";
import { crossZoom } from "@remotion/transitions/cross-zoom";
import { AbsoluteFill } from "remotion";
import { AudioTrack } from "./components/AudioTrack";
import { BlueLightLeak } from "./components/BlueLightLeak";
import { SfxTrack } from "./components/SfxTrack";
import { AiStudyScene } from "./scenes/AiStudyScene";
import { CsvImportScene } from "./scenes/CsvImportScene";
import { HookScene } from "./scenes/HookScene";
import { OutroScene } from "./scenes/OutroScene";
import { RevealScene } from "./scenes/RevealScene";
import { TrustMontageScene } from "./scenes/TrustMontageScene";
import {
  CSV_DURATION,
  HOOK_DURATION,
  OUTRO_DURATION,
  O_REVEAL_TO_CSV,
  O_TRUST_TO_OUTRO,
  REVEAL_DURATION,
  STUDY_DURATION,
  TRUST_DURATION,
  T_CSV_TO_STUDY,
  T_HOOK_TO_REVEAL,
  T_STUDY_TO_TRUST,
} from "./timeline";

export type DataSageAdProps = {
  readonly hasVoiceover: boolean;
  readonly hasMusic: boolean;
};

export const DataSageAd: React.FC<DataSageAdProps> = ({
  hasVoiceover,
  hasMusic,
}) => {
  return (
    <AbsoluteFill style={{ backgroundColor: "#F8FAFC" }}>
      <TransitionSeries>
        {/* 1. Hook (3D studio stage + motion-blurred kinetic typography) */}
        <TransitionSeries.Sequence name="Hook" durationInFrames={HOOK_DURATION}>
          <HookScene />
        </TransitionSeries.Sequence>

        <TransitionSeries.Transition
          presentation={blurSlide({ direction: "from-bottom", blur: 10 })}
          timing={springTiming({
            config: { damping: 200 },
            durationInFrames: T_HOOK_TO_REVEAL,
          })}
          motionBlur={{ shutterAngle: 150, samples: 4 }}
        />

        {/* 2. Brand Reveal (3D studio stage + animated logo + tech pills) */}
        <TransitionSeries.Sequence
          name="Brand Reveal"
          durationInFrames={REVEAL_DURATION}
        >
          <RevealScene />
        </TransitionSeries.Sequence>

        {/* Blue-shifted optical light leak flash into the 3D desktop showcase */}
        <TransitionSeries.Overlay durationInFrames={O_REVEAL_TO_CSV}>
          <BlueLightLeak seed={2} hueShift={240} peakOpacity={0.62} />
        </TransitionSeries.Overlay>

        {/* 3. Feature Action 1: CSV Import & Local DuckDB Profiling */}
        <TransitionSeries.Sequence
          name="CSV Import & Profiling"
          durationInFrames={CSV_DURATION}
        >
          <CsvImportScene />
        </TransitionSeries.Sequence>

        <TransitionSeries.Transition
          presentation={crossZoom({ strength: 0.35 })}
          timing={springTiming({
            config: { damping: 200 },
            durationInFrames: T_CSV_TO_STUDY,
          })}
        />

        {/* 4. Feature Action 2: AI Chatbot Study & Interactive Charts */}
        <TransitionSeries.Sequence
          name="AI Study & Charts"
          durationInFrames={STUDY_DURATION}
        >
          <AiStudyScene />
        </TransitionSeries.Sequence>

        <TransitionSeries.Transition
          presentation={blurSlide({ direction: "from-right", blur: 12 })}
          timing={springTiming({
            config: { damping: 200 },
            durationInFrames: T_STUDY_TO_TRUST,
          })}
          motionBlur={{ shutterAngle: 150, samples: 4 }}
        />

        {/* 5. Trust Montage (3 motion-blurred rhythmic beats) */}
        <TransitionSeries.Sequence
          name="Trust Montage"
          durationInFrames={TRUST_DURATION}
        >
          <TrustMontageScene />
        </TransitionSeries.Sequence>

        {/* Blue-shifted optical light leak flash into the 3D Outro end card */}
        <TransitionSeries.Overlay durationInFrames={O_TRUST_TO_OUTRO}>
          <BlueLightLeak seed={7} hueShift={240} peakOpacity={0.7} />
        </TransitionSeries.Overlay>

        {/* 6. Outro End Card (3D studio stage + animated logo + tagline) */}
        <TransitionSeries.Sequence
          name="Outro"
          durationInFrames={OUTRO_DURATION}
        >
          <OutroScene />
        </TransitionSeries.Sequence>
      </TransitionSeries>

      {/* Synced Kokoro Voiceover + Optional Background Music */}
      <AudioTrack hasVoiceover={hasVoiceover} hasMusic={hasMusic} />

      {/* Commercial Sound Design (@remotion/sfx) */}
      <SfxTrack />
    </AbsoluteFill>
  );
};
