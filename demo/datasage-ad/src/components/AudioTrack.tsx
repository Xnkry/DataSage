import React from "react";
import { Audio } from "@remotion/media";
import {
  interpolate,
  staticFile,
  useCurrentFrame,
  useVideoConfig,
} from "remotion";
import {
  VO_CSV_FROM,
  VO_HOOK_FROM,
  VO_OUTRO_FROM,
  VO_REVEAL_FROM,
  VO_STUDY_FROM,
  VO_TRUST_FROM,
} from "../timeline";
import { VOICEOVER_SEGMENTS } from "../voiceoverTimings";

type AudioTrackProps = {
  readonly hasVoiceover: boolean;
  readonly hasMusic: boolean;
};

// Extra tail safety margin (0.24s fits inside the 0.45s silence gap between Kokoro segments)
const TAIL_SAFETY_SEC = 0.24;

const BackgroundMusic: React.FC = () => {
  const frame = useCurrentFrame();
  const { durationInFrames, fps } = useVideoConfig();

  const fadeIn = interpolate(frame, [0, 1 * fps], [0, 1], {
    extrapolateLeft: "clamp",
    extrapolateRight: "clamp",
  });
  const fadeOut = interpolate(
    frame,
    [durationInFrames - 1.5 * fps, durationInFrames],
    [1, 0],
    {
      extrapolateLeft: "clamp",
      extrapolateRight: "clamp",
    }
  );

  return (
    <Audio
      src={staticFile("music.mp3")}
      loop
      volume={0.15 * fadeIn * fadeOut}
    />
  );
};

export const AudioTrack: React.FC<AudioTrackProps> = ({
  hasVoiceover,
  hasMusic,
}) => {
  const { fps } = useVideoConfig();

  const segments = [
    { from: VO_HOOK_FROM, seg: VOICEOVER_SEGMENTS.hook, id: "hook" },
    { from: VO_REVEAL_FROM, seg: VOICEOVER_SEGMENTS.reveal, id: "reveal" },
    { from: VO_CSV_FROM, seg: VOICEOVER_SEGMENTS.csv, id: "csv" },
    { from: VO_STUDY_FROM, seg: VOICEOVER_SEGMENTS.study, id: "study" },
    { from: VO_TRUST_FROM, seg: VOICEOVER_SEGMENTS.trust, id: "trust" },
    { from: VO_OUTRO_FROM, seg: VOICEOVER_SEGMENTS.outro, id: "outro" },
  ];

  return (
    <>
      {hasVoiceover &&
        segments.map(({ id, from, seg }) => (
          <Audio
            key={id}
            src={staticFile("voiceover.mp3")}
            from={from}
            trimBefore={Math.round(seg.startSec * fps)}
            durationInFrames={Math.ceil((seg.durationSec + TAIL_SAFETY_SEC) * fps)}
          />
        ))}

      {hasMusic && <BackgroundMusic />}
    </>
  );
};
