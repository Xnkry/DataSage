import React from "react";
import { spring, useCurrentFrame, useVideoConfig } from "remotion";

type DataSageLogoProps = {
  readonly size?: number;
  readonly showWordmark?: boolean;
  readonly animateBars?: boolean;
  readonly delay?: number;
};

export const DataSageLogo: React.FC<DataSageLogoProps> = ({
  size = 64,
  showWordmark = true,
  animateBars = true,
  delay = 0,
}) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();

  const bar1 = animateBars
    ? spring({
        frame: Math.max(0, frame - delay - 4),
        fps,
        config: { damping: 14, stiffness: 180 },
      })
    : 1;
  const bar2 = animateBars
    ? spring({
        frame: Math.max(0, frame - delay - 9),
        fps,
        config: { damping: 14, stiffness: 180 },
      })
    : 1;
  const bar3 = animateBars
    ? spring({
        frame: Math.max(0, frame - delay - 14),
        fps,
        config: { damping: 14, stiffness: 180 },
      })
    : 1;

  return (
    <div
      style={{
        display: "inline-flex",
        alignItems: "center",
        gap: size * 0.28,
      }}
    >
      <div
        style={{
          width: size,
          height: size,
          borderRadius: size * 0.26,
          background: "linear-gradient(135deg, #3B82F6 0%, #1D4ED8 100%)",
          boxShadow:
            "0 14px 32px -8px rgba(37, 99, 235, 0.45), inset 0 1px 1px rgba(255, 255, 255, 0.35)",
          display: "flex",
          alignItems: "center",
          justifyContent: "center",
        }}
      >
        <svg
          width={size * 0.6}
          height={size * 0.6}
          viewBox="0 0 36 36"
          fill="none"
        >
          <rect
            x="5"
            y={30 - 13 * bar1}
            width="6.5"
            height={13 * bar1}
            rx="3.25"
            fill="#FFFFFF"
            opacity="0.88"
          />
          <rect
            x="14.75"
            y={30 - 20 * bar2}
            width="6.5"
            height={20 * bar2}
            rx="3.25"
            fill="#FFFFFF"
          />
          <rect
            x="24.5"
            y={30 - 25 * bar3}
            width="6.5"
            height={25 * bar3}
            rx="3.25"
            fill="#FFFFFF"
          />
        </svg>
      </div>

      {showWordmark && (
        <span
          style={{
            fontSize: size * 0.78,
            fontWeight: 700,
            letterSpacing: "-0.035em",
            color: "#0F172A",
            lineHeight: 1,
            fontFamily:
              'Inter, -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif',
          }}
        >
          DataSage
        </span>
      )}
    </div>
  );
};
