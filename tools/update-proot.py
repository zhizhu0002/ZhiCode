import hashlib
import io
from pathlib import Path
import tarfile
from urllib.request import urlopen


BASE_URL = "https://packages.termux.dev/apt/termux-main/pool/main/"
PREFIX = "./data/data/com.termux/files/usr/"
PACKAGES = (
    (
        "p/proot/proot_5.1.107.105_aarch64.deb",
        "da329490a50b9708d3be17357013cb3cd1c20b84c1849b51d437cb19ea2b1439",
        {"bin/proot": "libproot.so", "libexec/proot/loader": "libprootloader.so"},
    ),
    (
        "libt/libtalloc/libtalloc_2.5.0_aarch64.deb",
        "556591f43bb773ad8777e1a29522640866a55f95dab71914418b94a8c58ad5a7",
        {"lib/libtalloc.so.2.5.0": "libtalloc.so"},
    ),
    (
        "liba/libandroid-shmem/libandroid-shmem_0.7_aarch64.deb",
        "0da3a24d558b93c92bcf8d611e0826a99ff96e396b148e6cdf33b47c47c57ff6",
        {"lib/libandroid-shmem.so": "libandroid-shmem.so"},
    ),
)


def data_archive(package):
    if not package.startswith(b"!<arch>\n"):
        raise ValueError("Invalid Debian package")
    offset = 8
    while offset < len(package):
        header = package[offset:offset + 60]
        size = int(header[48:58])
        if header[:16].rstrip(b" /").startswith(b"data.tar"):
            return package[offset + 60:offset + 60 + size]
        offset += 60 + size + size % 2
    raise ValueError("Missing Debian data archive")


def replace_elf_string(elf, old, new):
    if len(new) > len(old) or elf.count(old + b"\0") != 1:
        raise ValueError(f"Unexpected ELF string {old!r}")
    return elf.replace(old + b"\0", new.ljust(len(old), b"\0") + b"\0", 1)


def main():
    destination = Path(__file__).resolve().parents[1] / "app/src/main/jniLibs/arm64-v8a"
    output = {}
    for path, digest, files in PACKAGES:
        with urlopen(BASE_URL + path, timeout=60) as response:
            package = response.read()
        if hashlib.sha256(package).hexdigest() != digest:
            raise ValueError(f"Checksum mismatch for {path}")
        with tarfile.open(fileobj=io.BytesIO(data_archive(package)), mode="r:*") as archive:
            for source, filename in files.items():
                with archive.extractfile(PREFIX + source) as stream:
                    elf = stream.read()
                if filename != "libprootloader.so":
                    elf = replace_elf_string(elf, b"/data/data/com.termux/files/usr/lib", b"$ORIGIN")
                if filename in ("libproot.so", "libtalloc.so"):
                    elf = replace_elf_string(elf, b"libtalloc.so.2", b"libtalloc.so")
                output[filename] = elf
    for filename, elf in output.items():
        (destination / filename).write_bytes(elf)


if __name__ == "__main__":
    main()
