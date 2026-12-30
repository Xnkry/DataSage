import React from "react";
import { interpolate, spring, useCurrentFrame, useVideoConfig } from "remotion";

type DesktopWindowFrameProps = {
  readonly children: React.ReactNode;
  readonly title?: string;
  readonly statusLabel?: string;
  /** Zoom scale (1.0 = unzoomed, 1.25-1.45 = zoomed into UI) */
  readonly zoomScale?: number;
  /** Horizontal focal point percentage (0-100) for zoom */
  readonly focusX?: number;
  /** Vertical focal point percentage (0-100) for zoom */
  readonly focusY?: number;
  /** Whether to animate the 3D entrance from tilted perspective */
  readonly animateEntrance?: boolean;
  /** Subtle living 3D tilt direction */
  readonly tiltSign?: 1 | -1;
};

export const DesktopWindowFrame: React.FC<DesktopWindowFrameProps> = ({
  children,
  title = "DataSage — Local Analytics Studio",
  statusLabel = "LOCAL DUCKDB",
  zoomScale = 1,
  focusX = 50,
  focusY = 50,
  animateEntrance = true,
  tiltSign = 1,
}) => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();

  const entranceProgress = animateEntrance
    ? spring({
        frame,
        fps,
        config: { damping: 20, stiffness: 105, mass: 0.95 },
      })
    : 1;

  // Dynamic 3D perspective entrance settling into a subtle living parallax tilt
  const idleTiltY = Math.sin(frame / (fps * 2.8)) * 1.6 * tiltSign;
  const idleTiltX = Math.cos(frame / (fps * 3.2)) * 0.9;

  const rotateX = interpolate(entranceProgress, [0, 1], [13, 0]) + idleTiltX;
  const rotateY =
    interpolate(entranceProgress, [0, 1], [-8 * tiltSign, 0]) + idleTiltY;
  const translateY = interpolate(entranceProgress, [0, 1], [76, 0]);
  const frameScale = interpolate(entranceProgress, [0, 1], [0.91, 1]);

  // Glossy specular sheen sweeping diagonally across the glass screen
  const sheenProgress = interpolate(frame, [8, 65], [-40, 145], {
    extrapolateLeft: "clamp",
    extrapolateRight: "clamp",
  });
  const sheenOpacity = interpolate(frame, [8, 28, 55, 68], [0, 0.9, 0.8, 0], {
    extrapolateLeft: "clamp",
    extrapolateRight: "clamp",
  });

  // Frame dimensions matched cleanly to the cropped 1152x680 recording
  const windowWidth = 1480;
  const chromeHeight = 46;
  const contentHeight = 846;

  return (
    <div
      style={{
        position: "absolute",
        inset: 0,
        display: "flex",
        alignItems: "center",
        justifyContent: "center",
        paddingTop: 58,
        perspective: 1850,
        opacity: entranceProgress,
      }}
    >
      {/* Ambient cobalt-blue elevation glow behind bezel */}
      <div
        style={{
          position: "absolute",
          width: windowWidth * 0.86,
          height: contentHeight * 0.72,
          borderRadius: 48,
          background:
            "radial-gradient(ellipse at 50% 50%, rgba(59, 130, 246, 0.24), rgba(37, 99, 235, 0.06) 58%, transparent 78%)",
          filter: "blur(36px)",
          transform: "translateY(28px)",
          pointerEvents: "none",
        }}
      />

      {/* Outer sleek dark/glass desktop bezel */}
      <div
        style={{
          width: windowWidth + 16,
          padding: 8,
          borderRadius: 26,
          background:
            "linear-gradient(155deg, rgba(30, 41, 59, 0.94) 0%, rgba(15, 23, 42, 0.98) 55%, rgba(30, 41, 59, 0.92) 100%)",
          border: "1px solid rgba(148, 163, 184, 0.34)",
          boxShadow:
            "0 50px 110px -22px rgba(15, 23, 42, 0.36), 0 18px 42px -12px rgba(37, 99, 235, 0.22), inset 0 1px 1px rgba(255, 255, 255, 0.24)",
          transform: `translateY(${translateY}px) rotateX(${rotateX}deg) rotateY(${rotateY}deg) scale(${frameScale})`,
          transformStyle: "preserve-3d",
        }}
      >
        <div
          style={{
            width: windowWidth,
            borderRadius: 19,
            overflow: "hidden",
            backgroundColor: "#0F172A",
            border: "1px solid rgba(255, 255, 255, 0.08)",
            position: "relative",
          }}
        >
          {/* Sleek dark glass window chrome */}
          <div
            style={{
              height: chromeHeight,
              background:
                "linear-gradient(180deg, rgba(30, 41, 59, 0.98) 0%, rgba(15, 23, 42, 0.98) 100%)",
              borderBottom: "1px solid rgba(148, 163, 184, 0.16)",
              display: "flex",
              alignItems: "center",
              justifyContent: "space-between",
              padding: "0 18px",
            }}
          >
            <div style={{ display: "flex", alignItems: "center", gap: 8 }}>
              <div
                style={{
                  width: 11.5,
                  height: 11.5,
                  borderRadius: 9999,
                  backgroundColor: "rgba(148, 163, 184, 0.4)",
                }}
              />
              <div
                style={{
                  width: 11.5,
                  height: 11.5,
                  borderRadius: 9999,
                  backgroundColor: "rgba(148, 163, 184, 0.4)",
                }}
              />
              <div
                style={{
                  width: 11.5,
                  height: 11.5,
                  borderRadius: 9999,
                  backgroundColor: "rgba(148, 163, 184, 0.4)",
                }}
              />
            </div>

            <div
              style={{
                fontSize: 13.5,
                fontWeight: 500,
                color: "#CBD5E1",
                letterSpacing: "-0.01em",
                fontFamily:
                  'Inter, -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif',
              }}
            >
              {title}
            </div>

            <div
              style={{
                display: "inline-flex",
                alignItems: "center",
                gap: 6,
                padding: "3px 11px",
                borderRadius: 9999,
                backgroundColor: "rgba(16, 185, 129, 0.14)",
                border: "1px solid rgba(52, 211, 153, 0.3)",
              }}
            >
              <div
                style={{
                  width: 6,
                  height: 6,
                  borderRadius: 9999,
                  backgroundColor: "#34D399",
                  boxShadow: "0 0 8px rgba(52, 211, 153, 0.8)",
                }}
              />
              <span
                style={{
                  fontSize: 11,
                  fontWeight: 700,
                  letterSpacing: "0.07em",
                  color: "#6EE7B7",
                  fontFamily:
                    'Inter, -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif',
                }}
              >
                {statusLabel}
              </span>
            </div>
          </div>

          {/* Video viewport with smooth camera zoom & bottom-dock crop */}
          <div
            style={{
              width: windowWidth,
              height: contentHeight,
              overflow: "hidden",
              position: "relative",
              backgroundColor: "#FFFFFF",
            }}
          >
            <div
              style={{
                width: "100%",
                height: "100%",
                transformOrigin: `${focusX}% ${focusY}%`,
                transform: `scale(${zoomScale})`,
              }}
            >
              {/* Crop out the ~38px bottom Linux bar and ~6px window edge cleanly */}
              <div
                style={{
                  position: "absolute",
                  top: -4,
                  left: -6,
                  right: -6,
                  bottom: -52,
                }}
              >
                {children}
              </div>
            </div>

            {/* Glossy specular glass sheen sweeping across screen */}
            <div
              style={{
                position: "absolute",
                inset: 0,
                pointerEvents: "none",
                opacity: sheenOpacity,
                background: `linear-gradient(112deg, transparent ${sheenProgress - 18}%, rgba(255, 255, 255, 0.24) ${sheenProgress}%, rgba(191, 219, 254, 0.1) ${sheenProgress + 7}%, transparent ${sheenProgress + 20}%)`,
              }}
            />
          </div>
        </div>
      </div>
    </div>
  );
};
