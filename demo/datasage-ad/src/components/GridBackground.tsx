import React from "react";
import { AbsoluteFill, interpolate, useCurrentFrame } from "remotion";

type GridBackgroundProps = {
  readonly accentX?: number;
  readonly accentY?: number;
  readonly accentOpacity?: number;
};

export const GridBackground: React.FC<GridBackgroundProps> = ({
  accentX = 50,
  accentY = 38,
  accentOpacity = 0.14,
}) => {
  const frame = useCurrentFrame();
  const driftX = interpolate(frame, [0, 1800], [0, 48]);
  const driftY = interpolate(frame, [0, 1800], [0, 28]);

  return (
    <AbsoluteFill
      style={{
        backgroundColor: "#F8FAFC",
        overflow: "hidden",
      }}
    >
      {/* Subtle architectural grid */}
      <div
        style={{
          position: "absolute",
          inset: -64,
          backgroundImage:
            "linear-gradient(to right, rgba(15, 23, 42, 0.045) 1px, transparent 1px), linear-gradient(to bottom, rgba(15, 23, 42, 0.045) 1px, transparent 1px)",
          backgroundSize: "56px 56px",
          translate: `${-driftX % 56}px ${-driftY % 56}px`,
        }}
      />

      {/* Soft radial blue studio glow */}
      <div
        style={{
          position: "absolute",
          inset: 0,
          background: `radial-gradient(ellipse 68% 58% at ${accentX}% ${accentY}%, rgba(59, 130, 246, ${accentOpacity}), rgba(59, 130, 246, 0.03) 50%, transparent 78%)`,
        }}
      />

      {/* Subtle top-edge vignette for depth */}
      <div
        style={{
          position: "absolute",
          inset: 0,
          background:
            "radial-gradient(ellipse 100% 100% at 50% 50%, transparent 62%, rgba(15, 23, 42, 0.04) 100%)",
        }}
      />
    </AbsoluteFill>
  );
};
