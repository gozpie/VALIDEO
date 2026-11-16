"""Décors en Gaussian Splatting : formats acceptés et refusés, sans service externe."""

import gzip
import io
import struct

import pytest

from ass_api.assets.splat import InvalidSplatError, inspect_splat, splat_format


def spz(points: int) -> bytes:
    return gzip.compress(b"NGSP" + struct.pack("<II", 2, points) + b"\x00" * 8 + b"x" * 64)


def ply(gaussian: bool = True) -> bytes:
    props = ["x", "y", "z"] + (["f_dc_0", "scale_0", "rot_0"] if gaussian else ["red"])
    header = "ply\nformat binary_little_endian 1.0\nelement vertex 3\n"
    header += "".join(f"property float {p}\n" for p in props) + "end_header\n"
    return header.encode() + b"\x00" * 64


def test_format_by_extension() -> None:
    assert splat_format("Décor.SPZ") == "spz"
    assert splat_format("scene.ply") == "ply"
    assert splat_format("nuage.splat") == "splat"
    assert splat_format("cube.glb") is None
    assert splat_format(None) is None


def test_reads_point_counts() -> None:
    data = spz(123456)
    assert inspect_splat(io.BytesIO(data), len(data), "spz") == {
        "format": "spz",
        "version": 2,
        "points": 123456,
    }
    data = ply()
    assert inspect_splat(io.BytesIO(data), len(data), "ply")["points"] == 3
    assert inspect_splat(io.BytesIO(b"\x00" * 320), 320, "splat")["points"] == 10


@pytest.mark.parametrize(
    ("data", "fmt", "message"),
    [
        (b"NGSP not compressed", "spz", "gzip"),
        (gzip.compress(b"GLTF" + b"\x00" * 20), "spz", "NGSP"),
        (b"solid cube", "ply", "en-tête"),
        (ply(gaussian=False), "ply", "nuage de points ordinaire"),
        (b"\x00" * 33, "splat", "incohérente"),
    ],
)
def test_refuses_what_is_not_a_splat(data: bytes, fmt: str, message: str) -> None:
    with pytest.raises(InvalidSplatError, match=message):
        inspect_splat(io.BytesIO(data), len(data), fmt)
