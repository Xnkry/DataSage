import React from "react";
import { CameraMotionBlur } from "@remotion/motion-blur";
import {
  AbsoluteFill,
  Easing,
  interpolate,
  spring,
  useCurrentFrame,
  useVideoConfig,
} from "remotion";
import { GridBackground } from "../components/GridBackground";
import { StudioStage3D } from "../components/StudioStage3D";

const WORDS = [
  { text: "Stop", accent: false },
  { text: "uploading", accent: false },
  { text: "private", accent: false },
  { text: "CSVs", accent: true },
  { text: "to", accent: false },
  { text: "the", accent: false },
  { text: "cloud.", accent: false, strike: true },
];

const HookTypography: React.FC = () => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();

  const badgeSpring = spring({
    frame: Math.max(0, frame - 1),
    fps,
    config: { damping: 16, stiffness: 200 },
  });

  const strikeProgress = interpolate(frame, [37, 49], [0, 1], {
    extrapolateLeft: "clamp",
    extrapolateRight: "clamp",
    easing: Easing.bezier(0.16, 1, 0.3, 1),
  });

  const subProgress = spring({
    frame: Math.max(0, frame - 26),
    fps,
    config: { damping: 18, stiffness: 160 },
  });

  return (
    <AbsoluteFill
      style={{
        display: "flex",
        flexDirection: "column",
        alignItems: "center",
        justifyContent: "center",
        padding: "0 160px",
      }}
    >
      {/* Top eyebrow pill */}
      <div
        style={{
          marginBottom: 36,
          opacity: badgeSpring,
          translate: `0px ${interpolate(badgeSpring, [0, 1], [20, 0])}px`,
          display: "inline-flex",
          alignItems: "center",
          gap: 10,
          padding: "9px 20px",
          borderRadius: 9999,
          backgroundColor: "rgba(255, 255, 255, 0.85)",
          border: "1px solid rgba(239, 68, 68, 0.25)",
          boxShadow: "0 8px 24px -10px rgba(239, 68, 68, 0.2)",
        }}
      >
        <div
          style={{
            width: 8,
            height: 8,
            borderRadius: 9999,
            backgroundColor: "#EF4444",
          }}
        />
        <span
          style={{
            fontSize: 15,
            fontWeight: 700,
            letterSpacing: "0.09em",
            textTransform: "uppercase",
            color: "#DC2626",
            fontFamily:
              'Inter, -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif',
          }}
        >
          Privacy shouldn&apos;t be optional
        </span>
      </div>

      {/* Kinetic headline */}
      <div
        style={{
          display: "flex",
          flexWrap: "wrap",
          justifyContent: "center",
          columnGap: 24,
          rowGap: 14,
          maxWidth: 1320,
          textAlign: "center",
        }}
      >
        {WORDS.map((word, idx) => {
          const wordDelay = 3 + idx * 2.5;
          const p = spring({
            frame: Math.max(0, frame - wordDelay),
            fps,
            config: { damping: 14, stiffness: 220, mass: 0.75 },
          });

          return (
            <span
              key={word.text}
              style={{
                position: "relative",
                display: "inline-block",
                fontSize: 96,
                fontWeight: 800,
                letterSpacing: "-0.04em",
                lineHeight: 1.08,
                color: word.accent ? "#2563EB" : "#0F172A",
                opacity: p,
                translate: `0px ${interpolate(p, [0, 1], [48, 0])}px`,
                scale: `${interpolate(p, [0, 1], [0.92, 1])}`,
                fontFamily:
                  'Inter, -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif',
              }}
            >
              {word.text}
              {word.strike && (
                <span
                  style={{
                    position: "absolute",
                    left: -6,
                    right: -6,
                    top: "54%",
                    height: 7,
                    borderRadius: 9999,
                    backgroundColor: "#EF4444",
                    transformOrigin: "left center",
                    transform: `scaleX(${strikeProgress})`,
                  }}
                />
              )}
            </span>
          );
        })}
      </div>

      {/* Subtle supporting line */}
      <p
        style={{
          marginTop: 40,
          fontSize: 28,
          fontWeight: 500,
          color: "#475569",
          letterSpacing: "-0.015em",
          opacity: subProgress,
          translate: `0px ${interpolate(subProgress, [0, 1], [20, 0])}px`,
          fontFamily:
            'Inter, -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif',
        }}
      >
        Your data shouldn&apos;t have to leave your laptop just to make sense.
      </p>
    </AbsoluteFill>
  );
};

export const HookScene: React.FC = () => {
  return (
    <AbsoluteFill style={{ backgroundColor: "#F8FAFC" }}>
      <GridBackground accentX={50} accentY={38} accentOpacity={0.16} />
      <StudioStage3D variant="intro" opacity={0.72} />
      <CameraMotionBlur samples={3} shutterAngle={120}>
        <HookTypography />
      </CameraMotionBlur>
    </AbsoluteFill>
  );
};
