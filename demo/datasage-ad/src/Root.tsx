import "./index.css";
import {
  CalculateMetadataFunction,
  Composition,
  getStaticFiles,
} from "remotion";
import { DataSageAd, DataSageAdProps } from "./DataSageAd";
import { FPS, TOTAL_DURATION_IN_FRAMES } from "./timeline";

const calculateMetadata: CalculateMetadataFunction<DataSageAdProps> = ({
  props,
}) => {
  const staticFiles = getStaticFiles();
  const hasVoiceover = staticFiles.some((f) => f.name === "voiceover.mp3");
  const hasMusic = staticFiles.some((f) => f.name === "music.mp3");

  return {
    durationInFrames: TOTAL_DURATION_IN_FRAMES,
    props: {
      ...props,
      hasVoiceover,
      hasMusic,
    },
  };
};

export const RemotionRoot: React.FC = () => {
  return (
    <>
      <Composition
        id="DataSageAd"
        component={DataSageAd}
        durationInFrames={TOTAL_DURATION_IN_FRAMES}
        fps={FPS}
        width={1920}
        height={1080}
        defaultProps={{
          hasVoiceover: true,
          hasMusic: false,
        }}
        calculateMetadata={calculateMetadata}
      />
    </>
  );
};
