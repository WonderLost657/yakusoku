"""Print a Markdown ELF/ZIP inventory for each ABI split passed on the command line."""
import re
import struct
import subprocess
import sys
import tempfile
import zipfile


def inspect(path):
    with zipfile.ZipFile(path) as apk, open(path, "rb") as raw, tempfile.NamedTemporaryFile() as elf:
        for entry in sorted(apk.namelist()):
            if not entry.startswith("lib/") or not entry.endswith(".so"):
                continue
            _, abi, name = entry.split("/")
            info = apk.getinfo(entry)
            raw.seek(info.header_offset + 26)
            offset = raw.tell() + 4 + sum(struct.unpack("<HH", raw.read(4)))
            packaging = "compressed" if info.compress_type else str(offset % 16384)
            elf.seek(0)
            elf.truncate()
            elf.write(apk.read(entry))
            elf.flush()
            report = subprocess.check_output(["readelf", "-Wld", elf.name], text=True)
            load = min(int(line.split()[-1], 16) for line in report.splitlines() if line.strip().startswith("LOAD "))
            deps = re.findall(r"Shared library: \[(.*?)\]", report)
            print(f"|{abi}|{name}|{load}|{packaging}|{', '.join(deps)}|")


if __name__ == "__main__":
    print("|ABI|Library|Minimum LOAD bytes|ZIP offset mod 16384|DT_NEEDED|")
    print("|---|---|---:|---:|---|")
    for split in sys.argv[1:]:
        inspect(split)
