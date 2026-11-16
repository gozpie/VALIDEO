'use client';

import type { SceneNode } from '@ass/scene-schema';
import { SparkRenderer, SplatFileType, SplatMesh } from '@sparkjsdev/spark';
import { useThree, type ThreeEvent } from '@react-three/fiber';
import { useEffect, useState } from 'react';
import { useEditor } from './context';

/**
 * Décors en Gaussian Splatting (Spark, de World Labs). Chaque vue (3D libre, caméra) a son propre
 * moteur de rendu de splats, mais le fichier n'est téléchargé qu'une fois.
 */
const fichiers = new Map<string, Promise<{ octets: ArrayBuffer; type: SplatFileType }>>();

/** Le format se lit dans les premiers octets : gzip = .spz, « ply » = .ply, sinon .splat. */
export function formatSplat(debut: Uint8Array): SplatFileType {
  if (debut[0] === 0x1f && debut[1] === 0x8b) return SplatFileType.SPZ;
  if (debut[0] === 0x70 && debut[1] === 0x6c && debut[2] === 0x79) return SplatFileType.PLY;
  return SplatFileType.SPLAT;
}

function telecharger(url: string) {
  let fichier = fichiers.get(url);
  if (!fichier) {
    fichier = fetch(url, { credentials: 'include' }).then(async (reponse) => {
      if (!reponse.ok) throw new Error(`Décor 3D introuvable (${reponse.status})`);
      const octets = await reponse.arrayBuffer();
      return {
        octets,
        type: formatSplat(new Uint8Array(octets, 0, Math.min(4, octets.byteLength))),
      };
    });
    fichier.catch(() => fichiers.delete(url));
    fichiers.set(url, fichier);
  }
  return fichier;
}

/** Moteur de rendu des splats de la vue, présent seulement si la scène a un décor 3D. */
export function SparkDeLaVue() {
  const avecDecor = useEditor((state) => state.scene.nodes.some((n) => n.type === 'splat'));
  const gl = useThree((state) => state.gl);
  const scene = useThree((state) => state.scene);
  useEffect(() => {
    if (!avecDecor) return undefined;
    const spark = new SparkRenderer({ renderer: gl });
    scene.add(spark);
    return () => {
      scene.remove(spark);
      spark.dispose();
    };
  }, [avecDecor, gl, scene]);
  return null;
}

/** Un décor 3DGS : il apparaît une fois chargé, une boîte filaire en attendant. */
export function SplatDecor({
  node,
  url,
  onClick,
}: {
  node: SceneNode;
  url: string;
  onClick: (event: ThreeEvent<MouseEvent>) => void;
}) {
  const [mesh, setMesh] = useState<SplatMesh | null>(null);
  const [erreur, setErreur] = useState(false);
  useEffect(() => {
    let vivant = true;
    let cree: SplatMesh | null = null;
    telecharger(url)
      .then(({ octets, type }) => {
        if (!vivant) return;
        cree = new SplatMesh({ fileBytes: octets.slice(0), fileType: type });
        setMesh(cree);
      })
      .catch(() => vivant && setErreur(true));
    return () => {
      vivant = false;
      cree?.dispose();
    };
  }, [url]);
  if (!mesh) {
    return (
      <mesh>
        <boxGeometry args={[1, 1, 1]} />
        <meshBasicMaterial color={erreur ? '#f85149' : '#9aa3b2'} wireframe />
      </mesh>
    );
  }
  return <primitive object={mesh} onClick={onClick} name={`${node.name} — splats`} />;
}
