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

const PILLS = ["100% Local Execution", "DuckDB SQL Engine", "Private AI Insights"];

export const RevealScene: React.FC = () => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();

  const logoSpring = spring({
    frame: Math.max(0, frame - 3),
    fps,
    config: { damping: 16, stiffness: 160 },
  });

  const headlineSpring = spring({
    frame: Math.max(0, frame - 9),
    fps,
    config: { damping: 18, stiffness: 165 },
  });

  const subSpring = spring({
    frame: Math.max(0, frame - 17),
    fps,
    config: { damping: 20, stiffness: 150 },
  });

  return (
    <AbsoluteFill style={{ backgroundColor: "#F8FAFC" }}>
      <GridBackground accentX={50} accentY={40} accentOpacity={0.18} />
      <StudioStage3D variant="intro" opacity={0.85} />

      <AbsoluteFill
        style={{
          display: "flex",
          flexDirection: "column",
          alignItems: "center",
          justifyContent: "center",
        }}
      >
        {/* Brand mark */}
        <div
          style={{
            marginBottom: 32,
            opacity: logoSpring,
            scale: `${interpolate(logoSpring, [0, 1], [0.78, 1])}`,
            translate: `0px ${interpolate(logoSpring, [0, 1], [28, 0])}px`,
          }}
        >
          <DataSageLogo size={96} showWordmark={false} animateBars delay={3} />
        </div>

        {/* Main Reveal Title */}
        <h1
          style={{
            margin: 0,
            fontSize: 112,
            fontWeight: 800,
            letterSpacing: "-0.045em",
            lineHeight: 1.04,
            color: "#0F172A",
            opacity: headlineSpring,
            translate: `0px ${interpolate(headlineSpring, [0, 1], [32, 0])}px`,
            fontFamily:
              'Inter, -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif',
          }}
        >
          Meet <span style={{ color: "#2563EB" }}>DataSage.</span>
        </h1>

        {/* Subtitle */}
        <p
          style={{
            marginTop: 24,
            marginBottom: 46,
            fontSize: 36,
            fontWeight: 500,
            letterSpacing: "-0.02em",
            color: "#475569",
            opacity: subSpring,
            translate: `0px ${interpolate(subSpring, [0, 1], [20, 0])}px`,
            fontFamily:
              'Inter, -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif',
          }}
        >
          Local AI Data Science, powered by{" "}
          <span style={{ color: "#0F172A", fontWeight: 700 }}>DuckDB.</span>
        </p>

        {/* Clean capability pills */}
        <div
          style={{
            display: "flex",
            alignItems: "center",
            gap: 16,
          }}
        >
          {PILLS.map((label, idx) => {
            const p = spring({
              frame: Math.max(0, frame - (24 + idx * 3.5)),
              fps,
              config: { damping: 18, stiffness: 170 },
            });

            return (
              <div
                key={label}
                style={{
                  opacity: p,
                  translate: `0px ${interpolate(p, [0, 1], [18, 0])}px`,
                  padding: "12px 24px",
                  borderRadius: 9999,
                  backgroundColor: "rgba(255, 255, 255, 0.92)",
                  border: "1px solid rgba(15, 23, 42, 0.09)",
                  boxShadow: "0 10px 26px -10px rgba(15, 23, 42, 0.12)",
                  display: "inline-flex",
                  alignItems: "center",
                  gap: 10,
                }}
              >
                <div
                  style={{
                    width: 8,
                    height: 8,
                    borderRadius: 9999,
                    backgroundColor: "#3B82F6",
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
                  {label}
                </span>
              </div>
            );
          })}
        </div>
      </AbsoluteFill>
    </AbsoluteFill>
  );
};
