import React from "react";
import { CameraMotionBlur } from "@remotion/motion-blur";
import {
  AbsoluteFill,
  Easing,
  Sequence,
  interpolate,
  spring,
  useCurrentFrame,
  useVideoConfig,
} from "remotion";
import { GridBackground } from "../components/GridBackground";
import { TRUST_BEAT_DURATION } from "../timeline";

type BeatConfig = {
  readonly title: string;
  readonly highlight: string;
  readonly eyebrow: string;
  readonly dark?: boolean;
  readonly icon: "bolt" | "infinity" | "shield";
};

const BEATS: readonly BeatConfig[] = [
  {
    eyebrow: "VECTORIZED IN-PROCESS SQL",
    title: "DuckDB",
    highlight: "Speed.",
    icon: "bolt",
  },
  {
    eyebrow: "NO TOKENS · NO RATE CAPS",
    title: "Zero API",
    highlight: "Limits.",
    icon: "infinity",
  },
  {
    eyebrow: "100% PRIVATE BY ARCHITECTURE",
    title: "Raw Rows",
    highlight: "Stay Local.",
    dark: true,
    icon: "shield",
  },
];

// Beat duration synced to Kokoro TTS trust segment in src/timeline.ts

const BeatIcon: React.FC<{
  readonly kind: BeatConfig["icon"];
  readonly dark?: boolean;
}> = ({ kind, dark }) => {
  const stroke = dark ? "#60A5FA" : "#2563EB";
  if (kind === "bolt") {
    return (
      <svg width="38" height="38" viewBox="0 0 24 24" fill="none">
        <path
          d="M13 2L4 14h7l-1 8 9-12h-7l1-8z"
          stroke={stroke}
          strokeWidth="2.2"
          strokeLinecap="round"
          strokeLinejoin="round"
        />
      </svg>
    );
  }
  if (kind === "infinity") {
    return (
      <svg width="38" height="38" viewBox="0 0 24 24" fill="none">
        <path
          d="M18.178 8c5.096 0 5.096 8 0 8-5.095 0-7.133-8-12.739-8-4.585 0-4.585 8 0 8 5.606 0 7.644-8 12.74-8z"
          stroke={stroke}
          strokeWidth="2.2"
          strokeLinecap="round"
          strokeLinejoin="round"
        />
      </svg>
    );
  }
  return (
    <svg width="38" height="38" viewBox="0 0 24 24" fill="none">
      <path
        d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"
        stroke={stroke}
        strokeWidth="2.2"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
      <path
        d="M9 12l2 2 4-4"
        stroke={stroke}
        strokeWidth="2.2"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
    </svg>
  );
};

const BeatContent: React.FC<{
  readonly beat: BeatConfig;
  readonly index: number;
}> = ({ beat, index }) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();

  const enter = spring({
    frame,
    fps,
    config: { damping: 14, stiffness: 230, mass: 0.7 },
  });

  const exit = interpolate(
    frame,
    [TRUST_BEAT_DURATION - 5, TRUST_BEAT_DURATION],
    [0, 1],
    {
      extrapolateLeft: "clamp",
      extrapolateRight: "clamp",
      easing: Easing.bezier(0.4, 0, 1, 1),
    }
  );

  const scale = interpolate(enter, [0, 1], [0.84, 1]) * (1 + exit * 0.06);
  const translateY = interpolate(enter, [0, 1], [44, 0]) - exit * 24;
  const opacity = enter * (1 - exit);

  return (
    <AbsoluteFill
      style={{
        display: "flex",
        flexDirection: "column",
        alignItems: "center",
        justifyContent: "center",
        opacity,
      }}
    >
      <div
        style={{
          display: "flex",
          flexDirection: "column",
          alignItems: "center",
          transform: `translateY(${translateY}px) scale(${scale})`,
        }}
      >
        {/* Icon badge */}
        <div
          style={{
            width: 80,
            height: 80,
            borderRadius: 24,
            backgroundColor: beat.dark
              ? "rgba(59, 130, 246, 0.16)"
              : "rgba(59, 130, 246, 0.1)",
            border: beat.dark
              ? "1px solid rgba(96, 165, 250, 0.35)"
              : "1px solid rgba(59, 130, 246, 0.22)",
            boxShadow: beat.dark
              ? "0 18px 38px -10px rgba(37, 99, 235, 0.4)"
              : "0 14px 30px -12px rgba(37, 99, 235, 0.25)",
            display: "flex",
            alignItems: "center",
            justifyContent: "center",
            marginBottom: 28,
          }}
        >
          <BeatIcon kind={beat.icon} dark={beat.dark} />
        </div>

        {/* Eyebrow */}
        <div
          style={{
            fontSize: 16,
            fontWeight: 700,
            letterSpacing: "0.14em",
            color: beat.dark ? "#94A3B8" : "#64748B",
            marginBottom: 16,
            fontFamily:
              'Inter, -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif',
          }}
        >
          {beat.eyebrow}
        </div>

        {/* Punchy headline */}
        <div
          style={{
            fontSize: 114,
            fontWeight: 800,
            letterSpacing: "-0.045em",
            lineHeight: 1.02,
            color: beat.dark ? "#FFFFFF" : "#0F172A",
            fontFamily:
              'Inter, -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif',
          }}
        >
          {beat.title}{" "}
          <span style={{ color: beat.dark ? "#60A5FA" : "#2563EB" }}>
            {beat.highlight}
          </span>
        </div>

        {/* 3-step progress indicator */}
        <div
          style={{
            display: "flex",
            gap: 10,
            marginTop: 44,
          }}
        >
          {BEATS.map((b, i) => (
            <div
              key={b.title}
              style={{
                width: i === index ? 44 : 10,
                height: 8,
                borderRadius: 9999,
                backgroundColor:
                  i === index
                    ? "#3B82F6"
                    : beat.dark
                      ? "rgba(255, 255, 255, 0.24)"
                      : "rgba(15, 23, 42, 0.14)",
              }}
            />
          ))}
        </div>
      </div>
    </AbsoluteFill>
  );
};

const BeatSlide: React.FC<{
  readonly beat: BeatConfig;
  readonly index: number;
}> = ({ beat, index }) => {
  return (
    <AbsoluteFill style={{ backgroundColor: beat.dark ? "#0F172A" : "#F8FAFC" }}>
      {beat.dark ? (
        <div
          style={{
            position: "absolute",
            inset: 0,
            background:
              "radial-gradient(ellipse 68% 58% at 50% 45%, rgba(59, 130, 246, 0.26), transparent 72%)",
          }}
        />
      ) : (
        <GridBackground accentX={50} accentY={44} accentOpacity={0.16} />
      )}

      <CameraMotionBlur samples={3} shutterAngle={120}>
        <BeatContent beat={beat} index={index} />
      </CameraMotionBlur>
    </AbsoluteFill>
  );
};

export const TrustMontageScene: React.FC = () => {
  return (
    <AbsoluteFill style={{ backgroundColor: "#F8FAFC" }}>
      {BEATS.map((beat, idx) => (
        <Sequence
          key={beat.title}
          from={idx * TRUST_BEAT_DURATION}
          durationInFrames={TRUST_BEAT_DURATION}
        >
          <BeatSlide beat={beat} index={idx} />
        </Sequence>
      ))}
    </AbsoluteFill>
  );
};
