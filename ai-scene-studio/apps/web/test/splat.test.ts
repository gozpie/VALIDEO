import { SplatFileType } from '@sparkjsdev/spark';
import { describe, expect, it } from 'vitest';
import { formatSplat } from '@/editor/SplatDecor';

describe('décor 3D', () => {
  it('reconnaît le format aux premiers octets', () => {
    expect(formatSplat(new Uint8Array([0x1f, 0x8b, 8, 0]))).toBe(SplatFileType.SPZ);
    expect(formatSplat(new TextEncoder().encode('ply\n'))).toBe(SplatFileType.PLY);
    expect(formatSplat(new Uint8Array([0, 0, 128, 63]))).toBe(SplatFileType.SPLAT);
  });
});
