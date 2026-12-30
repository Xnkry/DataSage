import React from "react";
import { lightLeak } from "@remotion/effects/light-leak";
import { Solid, interpolate, useCurrentFrame, useVideoConfig } from "remotion";

type BlueLightLeakProps = {
  readonly seed?: number;
  readonly hueShift?: number;
  readonly peakOpacity?: number;
};

export const BlueLightLeak: React.FC<BlueLightLeakProps> = ({
  seed = 2,
  hueShift = 240,
  peakOpacity = 0.62,
}) => {
  const frame = useCurrentFrame();
  const { durationInFrames, width, height } = useVideoConfig();

  const progress = interpolate(frame, [0, Math.max(1, durationInFrames - 1)], [0, 1], {
    extrapolateLeft: "clamp",
    extrapolateRight: "clamp",
  });

  const envelope = interpolate(
    progress,
    [0, 0.35, 0.65, 1],
    [0, peakOpacity, peakOpacity * 0.85, 0],
    {
      extrapolateLeft: "clamp",
      extrapolateRight: "clamp",
    }
  );

  return (
    <Solid
      width={width}
      height={height}
      style={{
        position: "absolute",
        inset: 0,
        opacity: envelope,
        mixBlendMode: "screen",
        pointerEvents: "none",
      }}
      effects={[
        lightLeak({
          seed,
          hueShift,
          progress,
        }),
      ]}
    />
  );
};
