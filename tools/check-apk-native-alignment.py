import struct
import sys
from zipfile import ZipFile


def check(apk):
    with ZipFile(apk) as archive:
        names = [name for name in archive.namelist() if name.startswith("lib/") and name.endswith(".so")]
        if not names:
            raise ValueError(f"{apk}: no native libraries found")
        for name in names:
            with archive.open(name) as library:
                header = library.read(64)
                if header[:6] != b"\x7fELF\x02\x01":
                    raise ValueError(f"{name}: expected a 64-bit little-endian ELF")
                offset = struct.unpack_from("<Q", header, 32)[0]
                entry_size, count = struct.unpack_from("<HH", header, 54)
                library.seek(offset)
                alignments = []
                for _ in range(count):
                    kind, _, file_offset, address, _, _, _, alignment = struct.unpack_from(
                        "<IIQQQQQQ", library.read(entry_size)
                    )
                    if kind == 1:
                        alignments.append(alignment)
                        if alignment < 16384 or (address - file_offset) % 16384:
                            raise ValueError(f"{name}: LOAD segment is not aligned to 16 KB")
                if not alignments:
                    raise ValueError(f"{name}: no LOAD segments found")
                print(f"{name}: {min(alignments)} bytes")


if __name__ == "__main__":
    check(sys.argv[1])
