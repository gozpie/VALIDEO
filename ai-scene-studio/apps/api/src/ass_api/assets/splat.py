"""Décors en Gaussian Splatting : vérification légère des fichiers .spz, .ply et .splat.

On ne décode pas le nuage : on vérifie que le fichier est bien du format annoncé et on en tire le
nombre de points, affiché à l'utilisateur. Le rendu se fait dans le navigateur.
"""

import struct
import zlib
from typing import Any, BinaryIO, Final

SPZ_MAGIC: Final = b"NGSP"
SPLAT_RECORD: Final = 32  # .splat : position, échelle, couleur, rotation par point
MIME: Final = {"spz": "model/x-spz", "ply": "model/x-ply", "splat": "model/x-splat"}
# Propriétés qui distinguent un nuage de gaussiennes d'un nuage de points ordinaire.
PLY_GAUSSIAN: Final = (b"property float scale_0", b"property float rot_0")


class InvalidSplatError(ValueError):
    pass


def splat_format(filename: str | None) -> str | None:
    """Format d'après l'extension du fichier envoyé, ou None si ce n'est pas un décor 3DGS."""
    extension = (filename or "").rsplit(".", 1)[-1].lower()
    return extension if extension in MIME else None


def inspect_splat(stream: BinaryIO, size: int, fmt: str) -> dict[str, Any]:
    stream.seek(0)
    if fmt == "spz":
        start = stream.read(64 * 1024)
        if start[:2] != b"\x1f\x8b":
            raise InvalidSplatError("Ce fichier n'est pas un .spz (compression gzip absente)")
        try:
            # Seul le début compte : l'en-tête tient dans les premiers octets décompressés.
            header = zlib.decompressobj(16 + zlib.MAX_WBITS).decompress(start, 16)
        except zlib.error as exc:
            raise InvalidSplatError("Fichier .spz illisible") from exc
        if len(header) < 16 or header[:4] != SPZ_MAGIC:
            raise InvalidSplatError("Ce fichier n'est pas un .spz (en-tête NGSP absent)")
        version, points = struct.unpack("<II", header[4:12])
        return {"format": "spz", "version": version, "points": points}
    if fmt == "ply":
        header = stream.read(64 * 1024)
        end = header.find(b"end_header")
        if not header.startswith(b"ply") or end < 0:
            raise InvalidSplatError("Ce fichier n'est pas un .ply (en-tête absent)")
        text = header[:end]
        if not all(prop in text for prop in PLY_GAUSSIAN):
            raise InvalidSplatError(
                "Ce .ply est un nuage de points ordinaire, pas un décor en Gaussian Splatting"
            )
        points = 0
        for line in text.splitlines():
            if line.startswith(b"element vertex"):
                points = int(line.split()[-1])
        return {"format": "ply", "points": points}
    if size % SPLAT_RECORD != 0:
        raise InvalidSplatError("Taille incohérente pour un fichier .splat")
    return {"format": "splat", "points": size // SPLAT_RECORD}
