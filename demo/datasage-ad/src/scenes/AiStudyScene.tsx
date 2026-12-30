import React from "react";
import { Video } from "@remotion/media";
import {
  AbsoluteFill,
  Easing,
  Sequence,
  interpolate,
  spring,
  staticFile,
  useCurrentFrame,
  useVideoConfig,
} from "remotion";
import { DesktopWindowFrame } from "../components/DesktopWindowFrame";
import { FeaturePill } from "../components/FeaturePill";
import { GridBackground } from "../components/GridBackground";

const PART_A_DURATION = 138; // 4.6s @ 30fps: AI prompt -> Executive Paragraph + Bullet Insights + Bar chart
const CROSSFADE = 8;

export const AiStudyScene: React.FC = () => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();

  // Part A zoom: starts at 1.22x on the chat prompt, springs to 1.42x on the AI Executive Study
  const studyZoomSpring = spring({
    frame: Math.max(0, frame - 46),
    fps,
    config: { damping: 24, stiffness: 76 },
  });

  // Smooth blend into Part B (interactive charts & rating matrix)
  const partBProgress = interpolate(
    frame,
    [PART_A_DURATION - CROSSFADE, PART_A_DURATION + 21],
    [0, 1],
    {
      extrapolateLeft: "clamp",
      extrapolateRight: "clamp",
      easing: Easing.bezier(0.22, 1, 0.36, 1),
    }
  );

  const partBDrift = interpolate(frame, [PART_A_DURATION, 252], [0, 0.11], {
    extrapolateLeft: "clamp",
    extrapolateRight: "clamp",
  });

  const zoomScale =
    interpolate(
      partBProgress,
      [0, 1],
      [1.22 + studyZoomSpring * 0.2, 1.28]
    ) + partBDrift;

  const focusX = interpolate(
    partBProgress,
    [0, 1],
    [interpolate(studyZoomSpring, [0, 1], [62, 52]), 56]
  );

  const focusY = interpolate(
    partBProgress,
    [0, 1],
    [interpolate(studyZoomSpring, [0, 1], [54, 42]), 52]
  );

  const partBOpacity = interpolate(
    frame,
    [PART_A_DURATION - CROSSFADE, PART_A_DURATION],
    [0, 1],
    {
      extrapolateLeft: "clamp",
      extrapolateRight: "clamp",
    }
  );

  return (
    <AbsoluteFill style={{ backgroundColor: "#F8FAFC" }}>
      <GridBackground accentX={52} accentY={46} accentOpacity={0.16} />

      <FeaturePill
        tag="Step 02"
        label="Ask like a Data Scientist. Visualize instantly."
        enterDelay={4}
        position="top"
      />

      <DesktopWindowFrame
        title="DataSage AI — Local Ollama + DuckDB"
        statusLabel="PRIVATE AI"
        zoomScale={zoomScale}
        focusX={focusX}
        focusY={focusY}
        animateEntrance
        tiltSign={-1}
      >
        {/* Part A: Prompt -> Instant AI Executive Study + Bullet Insights */}
        <Sequence durationInFrames={PART_A_DURATION + 2}>
          <Video
            src={staticFile("demo.mp4")}
            trimBefore={Math.round(268 * fps)}
            playbackRate={1.08}
            muted
            objectFit="cover"
            style={{
              width: "100%",
              height: "100%",
            }}
          />
        </Sequence>

        {/* Part B: Interactive Rating Distribution, Donut Chart & Heatmap */}
        <Sequence from={PART_A_DURATION - CROSSFADE}>
          <AbsoluteFill style={{ opacity: partBOpacity }}>
            <Video
              src={staticFile("demo.mp4")}
              trimBefore={Math.round(113.5 * fps)}
              playbackRate={1.15}
              muted
              objectFit="cover"
              style={{
                width: "100%",
                height: "100%",
              }}
            />
          </AbsoluteFill>
        </Sequence>
      </DesktopWindowFrame>
    </AbsoluteFill>
  );
};
