import React from "react";
import { interpolate, spring, useCurrentFrame, useVideoConfig } from "remotion";

type FeaturePillProps = {
  readonly label: string;
  readonly tag?: string;
  readonly enterDelay?: number;
  readonly exitStartFrame?: number;
  readonly position?: "top" | "bottom";
};

export const FeaturePill: React.FC<FeaturePillProps> = ({
  label,
  tag,
  enterDelay = 12,
  exitStartFrame,
  position = "top",
}) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();

  const enter = spring({
    frame: Math.max(0, frame - enterDelay),
    fps,
    config: { damping: 18, stiffness: 160 },
  });

  const exit =
    exitStartFrame !== undefined
      ? interpolate(frame, [exitStartFrame, exitStartFrame + 18], [1, 0], {
          extrapolateLeft: "clamp",
          extrapolateRight: "clamp",
        })
      : 1;

  const opacity = enter * exit;
  const translateY = interpolate(enter, [0, 1], [position === "top" ? -22 : 22, 0]);

  return (
    <div
      style={{
        position: "absolute",
        left: 0,
        right: 0,
        ...(position === "top" ? { top: 44 } : { bottom: 44 }),
        display: "flex",
        justifyContent: "center",
        zIndex: 30,
        pointerEvents: "none",
        opacity,
        translate: `0px ${translateY}px`,
      }}
    >
      <div
        style={{
          display: "inline-flex",
          alignItems: "center",
          gap: 14,
          padding: "13px 26px",
          borderRadius: 9999,
          backgroundColor: "rgba(255, 255, 255, 0.94)",
          border: "1px solid rgba(15, 23, 42, 0.09)",
          boxShadow:
            "0 20px 44px -12px rgba(15, 23, 42, 0.14), 0 4px 14px -4px rgba(59, 130, 246, 0.12)",
          backdropFilter: "blur(12px)",
        }}
      >
        <div
          style={{
            width: 10,
            height: 10,
            borderRadius: 9999,
            backgroundColor: "#3B82F6",
            boxShadow: "0 0 0 5px rgba(59, 130, 246, 0.18)",
          }}
        />
        {tag && (
          <span
            style={{
              fontSize: 15,
              fontWeight: 700,
              textTransform: "uppercase",
              letterSpacing: "0.08em",
              color: "#2563EB",
              backgroundColor: "rgba(59, 130, 246, 0.1)",
              padding: "4px 10px",
              borderRadius: 9999,
              fontFamily:
                'Inter, -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif',
            }}
          >
            {tag}
          </span>
        )}
        <span
          style={{
            fontSize: 22,
            fontWeight: 600,
            letterSpacing: "-0.02em",
            color: "#0F172A",
            fontFamily:
              'Inter, -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif',
          }}
        >
          {label}
        </span>
      </div>
    </div>
  );
};
