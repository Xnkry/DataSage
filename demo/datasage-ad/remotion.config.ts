/**
 * Note: When using the Node.JS APIs, the config file
 * doesn't apply. Instead, pass options directly to the APIs.
 *
 * All configuration options: https://remotion.dev/docs/config
 */

import { Config } from "@remotion/cli/config";
import { enableTailwind } from "@remotion/tailwind-v4";

Config.setRspack(true);
Config.setVideoImageFormat("jpeg");
Config.setJpegQuality(85);
Config.setOverwriteOutput(true);
Config.setDefaultPremountInSeconds(1);
Config.setConcurrency(2);
Config.setChromiumOpenGlRenderer("swangle");
Config.overrideBundlerConfig(enableTailwind);
