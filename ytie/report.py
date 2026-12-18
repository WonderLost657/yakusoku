"""Summarize the five isolated ComparisonTest XML outputs from compare.py."""

import itertools
import math
import statistics
import sys
import xml.etree.ElementTree as ET
from pathlib import Path


def summarize(path):
    files = sorted(path.glob("TEST-*.Run*ComparisonTest.xml"))
    if len(files) != 5:
        raise ValueError("run compare.py first")
    runs = []
    for file in files:
        root = ET.parse(file).getroot()
        if any(int(root.get(k, 0)) for k in ("errors", "failures", "skipped")):
            raise ValueError(file)
        runs.append(
            [
                list(map(int, line.split()[1:]))
                for line in root.findtext("system-out").splitlines()
                if line.startswith("V3 ")
            ]
        )
    for n in [100, 240, 500, 1000, 5000]:
        samples = []
        for run in runs:
            rows = [[r[3:] for r in run if r[0] == n and r[2] == i] for i in range(3)]
            if any(len(g) != 51 for g in rows):
                raise ValueError("missing round")
            samples.append([[x[0] for x in g] for g in rows] + list(zip(*rows[2]))[1:])
        medians = []
        print(n)
        for name, groups in zip(
            ["original", "optimized", "hybrid", "pack", "rust", "jni", "unpack"],
            zip(*samples),
            strict=True,
        ):
            cold = statistics.median(g[0] for g in groups)
            warm = [v for g in groups for v in g[1:]]
            med = [statistics.median(g[1:]) for g in groups]
            medians.append(med)
            print(
                name,
                "/".join(
                    f"{v / 1e6:.3f}"
                    for v in (
                        cold,
                        statistics.median(med),
                        sorted(warm)[math.ceil(0.95 * len(warm)) - 1],
                        min(med),
                        max(med),
                    )
                ),
            )
        for a, b in itertools.pairwise(medians[:3]):

            def gain(indices, a=a, b=b):
                return 100 * (
                    1
                    - statistics.median(b[i] for i in indices)
                    / statistics.median(a[i] for i in indices)
                )

            boot = sorted(gain(idx) for idx in itertools.product(range(5), repeat=5))
            print(
                f"median reduction {gain(range(5)):.1f}% [{boot[78]:.1f}, {boot[3046]:.1f}]"
            )


if __name__ == "__main__":
    summarize(
        Path(
            sys.argv[1]
            if len(sys.argv) > 1
            else "domain/build/test-results/testDebugUnitTest"
        )
    )
