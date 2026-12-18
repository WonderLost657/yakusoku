"""Measure synthetic reference work after fixture decoding."""

import statistics
import time

from contracts import Row, fixtures, normalized, prepare, structured
from rank import rank


def catalogue(rows, aliases, tax):
    out = []
    for r in rows:
        signals, vec = prepare(structured(r.content.genres, aliases), tax)
        out.append(
            Row(
                r,
                content=Row(
                    r.content, deduplicatedFeatures=signals, sparseL2Vector=vec
                ),
            )
        )
    return out


def main():
    data = fixtures()
    tax = {x.id: x for x in next(data).taxonomy}
    aliases = {
        normalized(name): t
        for t in tax.values()
        for name in [t.id, t.displayName, *t.synonyms]
    }
    case = next(t for t in data if t.id == "scale")
    for n in [100, 240, 500, 1000, 5000]:
        rows = case.rows[:n]
        times = []
        expected = rank(rows, case.profile, case.request, tax)
        for _ in range(47):
            start = time.perf_counter_ns()
            prepared = catalogue(rows, aliases, tax)
            mid = time.perf_counter_ns()
            result = rank(prepared, case.profile, case.request, tax)
            end = time.perf_counter_ns()
            assert [r.content.candidateId for r, b in result[0]] == [
                r.content.candidateId for r, b in expected[0]
            ]
            times.append((end - start, mid - start, end - mid))
        for name, samples in zip(["total", "prepare", "rank"], zip(*times)):
            warm = sorted(samples[7:])
            print(n, name, samples[0], statistics.median(warm), warm[37], flush=True)


if __name__ == "__main__":
    main()
