import React from "react";
import {
  AbsoluteFill,
  interpolate,
  spring,
  useCurrentFrame,
  useVideoConfig,
} from "remotion";
import { DataSageLogo } from "../components/DataSageLogo";
import { GridBackground } from "../components/GridBackground";
import { StudioStage3D } from "../components/StudioStage3D";

export const OutroScene: React.FC = () => {
  const frame = useCurrentFrame();
  const { fps, durationInFrames } = useVideoConfig();

  const logoSpring = spring({
    frame: Math.max(0, frame - 3),
    fps,
    config: { damping: 18, stiffness: 145 },
  });

  const taglineSpring = spring({
    frame: Math.max(0, frame - 12),
    fps,
    config: { damping: 20, stiffness: 150 },
  });

  const ctaSpring = spring({
    frame: Math.max(0, frame - 21),
    fps,
    config: { damping: 20, stiffness: 150 },
  });

  const fadeOut = interpolate(
    frame,
    [durationInFrames - 7, durationInFrames],
    [1, 0],
    {
      extrapolateLeft: "clamp",
      extrapolateRight: "clamp",
    }
  );

  return (
    <AbsoluteFill style={{ backgroundColor: "#F8FAFC", opacity: fadeOut }}>
      <GridBackground accentX={50} accentY={40} accentOpacity={0.18} />
      <StudioStage3D variant="outro" opacity={0.85} />

      <AbsoluteFill
        style={{
          display: "flex",
          flexDirection: "column",
          alignItems: "center",
          justifyContent: "center",
        }}
      >
        {/* Brand mark + Wordmark */}
        <div
          style={{
            opacity: logoSpring,
            scale: `${interpolate(logoSpring, [0, 1], [0.86, 1])}`,
            translate: `0px ${interpolate(logoSpring, [0, 1], [24, 0])}px`,
            marginBottom: 34,
          }}
        >
          <DataSageLogo size={98} showWordmark animateBars delay={3} />
        </div>

        {/* Tagline */}
        <div
          style={{
            textAlign: "center",
            opacity: taglineSpring,
            translate: `0px ${interpolate(taglineSpring, [0, 1], [22, 0])}px`,
          }}
        >
          <p
            style={{
              margin: 0,
              fontSize: 50,
              fontWeight: 700,
              letterSpacing: "-0.03em",
              lineHeight: 1.22,
              color: "#0F172A",
              fontFamily:
                'Inter, -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif',
            }}
          >
            Every dataset has a story.{" "}
            <span style={{ color: "#2563EB" }}>Analyze locally.</span>
          </p>
        </div>

        {/* Clean footer badge */}
        <div
          style={{
            marginTop: 46,
            opacity: ctaSpring,
            translate: `0px ${interpolate(ctaSpring, [0, 1], [16, 0])}px`,
            display: "inline-flex",
            alignItems: "center",
            gap: 14,
            padding: "13px 28px",
            borderRadius: 9999,
            backgroundColor: "rgba(255, 255, 255, 0.94)",
            border: "1px solid rgba(15, 23, 42, 0.09)",
            boxShadow: "0 16px 36px -12px rgba(15, 23, 42, 0.14)",
          }}
        >
          <div
            style={{
              width: 8,
              height: 8,
              borderRadius: 9999,
              backgroundColor: "#10B981",
            }}
          />
          <span
            style={{
              fontSize: 19,
              fontWeight: 600,
              color: "#334155",
              letterSpacing: "-0.01em",
              fontFamily:
                'Inter, -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif',
            }}
          >
            Powered by DuckDB · Local AI · Zero Cloud Uploads
          </span>
        </div>
      </AbsoluteFill>
    </AbsoluteFill>
  );
};
