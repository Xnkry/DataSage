import React from "react";
import { Video } from "@remotion/media";
import {
  AbsoluteFill,
  Easing,
  interpolate,
  spring,
  staticFile,
  useCurrentFrame,
  useVideoConfig,
} from "remotion";
import { DesktopWindowFrame } from "../components/DesktopWindowFrame";
import { FeaturePill } from "../components/FeaturePill";
import { GridBackground } from "../components/GridBackground";

export const CsvImportScene: React.FC = () => {
  const frame = useCurrentFrame();
  const { fps } = useVideoConfig();

  // Stage 1: File picker selecting ecommerce_customer_reviews.csv -> zoom 1.0 -> 1.25
  const zoomInPicker = spring({
    frame: Math.max(0, frame - 10),
    fps,
    config: { damping: 24, stiffness: 82 },
  });

  // Stage 2: Instant KPI cards & local DuckDB profiling -> zoom 1.25 -> 1.38 on KPI row
  const zoomToKpis = spring({
    frame: Math.max(0, frame - 61),
    fps,
    config: { damping: 24, stiffness: 76 },
  });

  // Stage 3: Scrolling into colorful auto-generated charts -> ease back to 1.28 focused on charts
  const panToCharts = interpolate(frame, [148, 188], [0, 1], {
    extrapolateLeft: "clamp",
    extrapolateRight: "clamp",
    easing: Easing.bezier(0.22, 1, 0.36, 1),
  });

  const zoomScale =
    1 + zoomInPicker * 0.25 + zoomToKpis * 0.13 - panToCharts * 0.1;

  const focusX = interpolate(zoomToKpis, [0, 1], [48, 55]) + panToCharts * 3;
  const focusY = interpolate(zoomToKpis, [0, 1], [34, 66]) - panToCharts * 6;

  return (
    <AbsoluteFill style={{ backgroundColor: "#F8FAFC" }}>
      <GridBackground accentX={48} accentY={46} accentOpacity={0.14} />

      <FeaturePill
        tag="Step 01"
        label="Drop any CSV → Instant local analysis"
        enterDelay={5}
        position="top"
      />

      <DesktopWindowFrame
        title="DataSage — ecommerce_customer_reviews.csv"
        statusLabel="LOCAL DUCKDB"
        zoomScale={zoomScale}
        focusX={focusX}
        focusY={focusY}
        animateEntrance
        tiltSign={1}
      >
        <Video
          src={staticFile("demo.mp4")}
          trimBefore={Math.round(49.5 * fps)}
          playbackRate={1.1}
          muted
          objectFit="cover"
          style={{
            width: "100%",
            height: "100%",
          }}
        />
      </DesktopWindowFrame>
    </AbsoluteFill>
  );
};
