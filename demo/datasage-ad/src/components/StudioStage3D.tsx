import React, { useMemo } from "react";
import { ThreeCanvas } from "@remotion/three";
import { interpolate, useCurrentFrame, useVideoConfig } from "remotion";

type StudioStage3DProps = {
  readonly variant?: "intro" | "outro";
  readonly opacity?: number;
};

type GridNode = {
  readonly id: number;
  readonly baseX: number;
  readonly baseZ: number;
  readonly phase: number;
  readonly size: number;
  readonly accent: boolean;
};

const COLS = 9;
const ROWS = 5;

export const StudioStage3D: React.FC<StudioStage3DProps> = ({
  variant = "intro",
  opacity = 0.85,
}) => {
  const frame = useCurrentFrame();
  const { width, height, fps } = useVideoConfig();

  const t = frame / fps;

  const nodes = useMemo<readonly GridNode[]>(() => {
    const list: GridNode[] = [];
    let id = 0;
    for (let r = 0; r < ROWS; r++) {
      for (let c = 0; c < COLS; c++) {
        const baseX = (c - (COLS - 1) / 2) * 1.35;
        const baseZ = (r - (ROWS - 1) / 2) * 1.25 - 1.5;
        const phase = c * 0.55 + r * 0.72;
        const accent = (c + r) % 3 === 0;
        list.push({
          id: id++,
          baseX,
          baseZ,
          phase,
          size: accent ? 0.085 : 0.055,
          accent,
        });
      }
    }
    return list;
  }, []);

  const speed = variant === "intro" ? 1.15 : 0.75;
  const ringRotX = 0.55 + t * 0.18 * speed;
  const ringRotY = t * 0.25 * speed;
  const fadeIn = interpolate(frame, [0, 12], [0, 1], {
    extrapolateLeft: "clamp",
    extrapolateRight: "clamp",
  });

  return (
    <div
      style={{
        position: "absolute",
        inset: 0,
        pointerEvents: "none",
        opacity: opacity * fadeIn,
      }}
    >
      <ThreeCanvas
        width={width}
        height={height}
        dpr={1}
        camera={{ position: [0, 0.9, 7.2], fov: 42 }}
        gl={{ alpha: true, antialias: false, powerPreference: "high-performance" }}
      >
        <ambientLight intensity={0.9} />
        <directionalLight position={[4, 6, 5]} intensity={1.3} color="#DBEAFE" />
        <pointLight position={[-4, 2, 3]} intensity={1.4} color="#3B82F6" />
        <pointLight position={[4, -2, 2]} intensity={1.0} color="#60A5FA" />

        {/* Gently undulating cobalt-blue data node wave */}
        <group position={[0, -1.35, -0.4]} rotation={[0.24, Math.sin(t * 0.22) * 0.08, 0]}>
          {nodes.map((node) => {
            const y =
              Math.sin(t * 1.45 * speed + node.phase) * 0.28 +
              Math.cos(t * 0.9 * speed + node.baseX * 0.45) * 0.12;
            return (
              <mesh key={node.id} position={[node.baseX, y, node.baseZ]}>
                <icosahedronGeometry args={[node.size, 0]} />
                <meshStandardMaterial
                  color={node.accent ? "#2563EB" : "#60A5FA"}
                  emissive={node.accent ? "#3B82F6" : "#93C5FD"}
                  emissiveIntensity={node.accent ? 0.55 : 0.25}
                  roughness={0.25}
                  metalness={0.35}
                  transparent
                  opacity={node.accent ? 0.78 : 0.48}
                />
              </mesh>
            );
          })}
        </group>

        {/* Subtle geometric orbital rings in peripheral depth */}
        <mesh position={[-4.2, 1.35, -2.4]} rotation={[ringRotX, ringRotY, 0.2]}>
          <torusGeometry args={[1.35, 0.018, 8, 36]} />
          <meshStandardMaterial
            color="#3B82F6"
            emissive="#3B82F6"
            emissiveIntensity={0.45}
            transparent
            opacity={0.32}
          />
        </mesh>

        <mesh position={[4.3, -0.95, -2.8]} rotation={[-ringRotX * 0.8, -ringRotY * 0.9, 0.4]}>
          <torusGeometry args={[1.65, 0.016, 8, 36]} />
          <meshStandardMaterial
            color="#60A5FA"
            emissive="#2563EB"
            emissiveIntensity={0.35}
            transparent
            opacity={0.26}
          />
        </mesh>

        {/* Floating crystalline accents */}
        <mesh
          position={[3.9, 1.65, -1.6]}
          rotation={[t * 0.45, t * 0.65, 0.2]}
        >
          <octahedronGeometry args={[0.22, 0]} />
          <meshStandardMaterial
            color="#3B82F6"
            emissive="#60A5FA"
            emissiveIntensity={0.5}
            wireframe
            transparent
            opacity={0.42}
          />
        </mesh>

        <mesh
          position={[-3.85, -1.25, -1.4]}
          rotation={[-t * 0.38, t * 0.52, -0.3]}
        >
          <octahedronGeometry args={[0.18, 0]} />
          <meshStandardMaterial
            color="#2563EB"
            emissive="#3B82F6"
            emissiveIntensity={0.5}
            wireframe
            transparent
            opacity={0.36}
          />
        </mesh>
      </ThreeCanvas>
    </div>
  );
};
