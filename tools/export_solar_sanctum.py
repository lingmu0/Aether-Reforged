"""Rebuild the Solar Sanctum resources from a BossRush 1.21.3 save (Python 3 + NumPy).

    python tools/export_solar_sanctum.py PATH_TO_REFERENCE_SAVE

Only region/ and entities/ are read. The ARS3 runs use signed, origin-relative X/Z
and absolute Y. Display NBT uses the same coordinate system and retains its types.
"""

import argparse
import gzip
import io
import struct
import zlib
from pathlib import Path

import numpy as np


ORIGIN_X, ORIGIN_Z = 118, 23
RESOURCE_DIR = Path(__file__).resolve().parents[1] / "src/main/resources/data/aether_reforged/solar_sanctum"
DISPLAY_IDS = {"minecraft:item_display", "minecraft:block_display", "minecraft:text_display"}
# Chunk-aligned volume around the isolated caldera, including its outer stone shell.
MIN_X, MIN_Y, MIN_Z = 16, -16, -80
SIZE_X, SIZE_Y, SIZE_Z = 208, 224, 208


def read_number(stream, fmt):
    return struct.unpack(">" + fmt, stream.read(struct.calcsize(">" + fmt)))[0]


def read_string(stream):
    raw = stream.read(read_number(stream, "H"))
    return raw.replace(b"\xc0\x80", b"\0").decode("utf-8", errors="surrogatepass")


class Display(dict):
    """Keep the exact field encodings, including quaternion float and position double lists."""

    def __init__(self, fields, payload):
        super().__init__(fields)
        self.payload = payload


def compound_fields(stream):
    while (kind := read_number(stream, "B")) != 0:
        start = stream.tell() - 1
        name = read_string(stream)
        value = read_payload(stream, kind)
        yield name, value, start, stream.tell()


def read_payload(stream, kind):
    if 1 <= kind <= 6:
        return read_number(stream, "bhiqfd"[kind - 1])
    if kind == 8:
        return read_string(stream)
    if kind == 9:
        element = read_number(stream, "B")
        return [read_payload(stream, element) for _ in range(read_number(stream, "i"))]
    if kind == 10:
        start = stream.tell()
        fields = {key: value for key, value, _, _ in compound_fields(stream)}
        if fields.get("id") in DISPLAY_IDS:
            return Display(fields, stream.getbuffer()[start:stream.tell()].tobytes())
        return fields
    if kind in (7, 11, 12):
        dtype = np.dtype({7: "i1", 11: ">i4", 12: ">i8"}[kind])
        size = read_number(stream, "i") * dtype.itemsize
        return np.frombuffer(stream.read(size), dtype=dtype)
    raise ValueError(f"Bad NBT tag {kind}")


def chunks(folder, *, required):
    regions = {}
    for cx in range(MIN_X // 16, (MIN_X + SIZE_X) // 16):
        for cz in range(MIN_Z // 16, (MIN_Z + SIZE_Z) // 16):
            path = folder / f"r.{cx // 32}.{cz // 32}.mca"
            if path not in regions:
                regions[path] = path.read_bytes() if path.exists() else b""
            data = regions[path]
            index = 4 * ((cx % 32) + (cz % 32) * 32)
            start = int.from_bytes(data[index:index + 3], "big") * 4096
            if not start:
                if required:
                    raise ValueError(f"Missing arena chunk {cx}, {cz} in {path}")
                continue
            length = struct.unpack_from(">I", data, start)[0]
            if data[start + 4] != 2:
                raise ValueError(f"Expected a zlib BossRush chunk in {path}")
            stream = io.BytesIO(zlib.decompress(data[start + 5:start + 4 + length]))
            if read_number(stream, "B") != 10:
                raise ValueError("Expected a compound chunk root")
            read_string(stream)
            yield cx, cz, read_payload(stream, 10)


def state_string(entry):
    props = entry.get("Properties", {})
    if not props:
        return entry["Name"]
    return entry["Name"] + "[" + ",".join(f"{k}={v}" for k, v in sorted(props.items())) + "]"


def arena_selection():
    y, z, x = np.ogrid[MIN_Y:MIN_Y + SIZE_Y, MIN_Z:MIN_Z + SIZE_Z, MIN_X:MIN_X + SIZE_X]
    horizontal = (x - ORIGIN_X) ** 2 + (z - ORIGIN_Z) ** 2
    # At -7 an unrelated map-wide construction plane cuts through the lower stone globe.
    # Keep that cross section of the globe, whose center is Y76 and outer radius is 89.5.
    base = (y != -7) | (horizontal + (y - 76) ** 2 <= 89.5 ** 2)
    # The upper shaft joins the separate BossRush lobby. Include its walls through the
    # transfer headroom at Y192, up to the south edge of the shaft, before the lobby.
    upper_sphere = horizontal + (y - 92) ** 2 <= 100.5 ** 2
    shaft = (x >= 100) & (x <= 137) & (z >= 27) & (z <= 51)
    volume = (y >= -13) & (y <= 192) & base & ((y < 176) | upper_sphere | shaft)
    # Explicit source air removes the old export's synthetic retaining walls and cap
    # on upgrade. Everywhere else missing runs denote air in a freshly generated slot.
    walls = shaft & (z >= 47) & (y >= 180) & (y <= 187)
    cap = (abs(x - 118) <= 4) & (abs(z - 43) <= 4) & (y >= 191) & (y <= 192)
    return volume, walls | cap


def terrain(world, volume):
    indices = {"minecraft:air": 0}
    grid = np.zeros(volume.shape, dtype=np.int16)
    for cx, cz, chunk in chunks(world / "region", required=True):
        for entity in chunk.get("block_entities", []):
            x, y, z = entity["x"] - MIN_X, entity["y"] - MIN_Y, entity["z"] - MIN_Z
            if 0 <= y < SIZE_Y and volume[y, z, x]:
                raise ValueError(f"Unexpected arena block entity {entity['id']} at {x + MIN_X}, {y + MIN_Y}, {z + MIN_Z}")
        for section in chunk["sections"]:
            y = 16 * section["Y"] - MIN_Y
            if not 0 <= y < SIZE_Y or "block_states" not in section:
                continue
            states = section["block_states"]
            palette = [indices.setdefault(state_string(s), len(indices)) for s in states["palette"]]
            if len(palette) == 1:
                blocks = palette[0]
            else:
                # Anvil pads each long independently; values never cross a long boundary.
                bits = max(4, (len(palette) - 1).bit_length())
                shifts = np.arange(64 // bits, dtype=np.uint64) * bits
                packed = states["data"].astype(np.uint64)
                local = ((packed[:, None] >> shifts) & ((1 << bits) - 1)).ravel()[:4096]
                blocks = np.asarray(palette)[local].reshape(16, 16, 16)
            x, z = 16 * cx - MIN_X, 16 * cz - MIN_Z
            grid[y:y + 16, z:z + 16, x:x + 16] = blocks
    return grid, list(indices)


def encode_runs(grid, states, volume, explicit_air):
    grid[~volume | ((grid == 0) & ~explicit_air)] = -1
    used = np.unique(grid[grid >= 0])
    indices = {state: index for index, state in enumerate(used)}
    header = bytearray(struct.pack(">4sH", b"ARS3", len(used)))
    for state in used:
        encoded = states[state].encode()
        header.extend(struct.pack(">H", len(encoded)) + encoded)
    runs = bytearray()
    record = struct.Struct(">hhhHH")
    for y, layer in enumerate(grid, MIN_Y):
        for z, row in enumerate(layer, MIN_Z - ORIGIN_Z):
            if row.max() < 0:
                continue
            ends = np.flatnonzero(row[:-1] != row[1:]) + 1
            start = 0
            for end in (*ends, SIZE_X):
                state = row[start]
                if state >= 0:
                    runs.extend(record.pack(MIN_X + start - ORIGIN_X, y, z, indices[state], end - start))
                start = end
    return header + struct.pack(">I", len(runs) // record.size) + runs


def encode_displays(world, volume):
    displays = []
    for _, _, chunk in chunks(world / "entities", required=False):
        for entity in chunk["Entities"]:
            x, y, z = entity["Pos"]
            ix, iy, iz = np.floor([x - MIN_X, y - MIN_Y, z - MIN_Z]).astype(int)
            if not (0 <= iy < SIZE_Y and 0 <= iz < SIZE_Z and 0 <= ix < SIZE_X and volume[iy, iz, ix]):
                continue
            if not isinstance(entity, Display):
                raise ValueError(f"Unexpected arena entity {entity['id']} at {x}, {y}, {z}")
            compound = bytearray()
            for name, _, start, end in compound_fields(io.BytesIO(entity.payload)):
                if name == "Pos":
                    compound.extend(b"\x09\0\x03Pos" + struct.pack(">BIddd", 6, 3, x - ORIGIN_X, y, z - ORIGIN_Z))
                elif name != "UUID":
                    compound.extend(entity.payload[start:end])
            displays.append(((x, y, z), compound + b"\0"))
    # An unnamed compound with one list of entity compounds, sorted for stable slot-local IDs.
    return (b"\x0a\0\0\x09\0\x08Entities" + struct.pack(">BI", 10, len(displays))
            + b"".join(record for _, record in sorted(displays)) + b"\0")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("world", type=Path)
    parser.add_argument("--output", type=Path, default=RESOURCE_DIR)
    args = parser.parse_args()
    volume, explicit_air = arena_selection()
    grid, states = terrain(args.world, volume)
    blocks = encode_runs(grid, states, volume, explicit_air)
    displays = encode_displays(args.world, volume)
    args.output.mkdir(parents=True, exist_ok=True)
    for name, payload in (("arena.bin.gz", blocks), ("displays.nbt", displays)):
        (args.output / name).write_bytes(gzip.compress(payload, mtime=0))


if __name__ == "__main__":
    main()
