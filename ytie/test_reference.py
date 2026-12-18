import hashlib
import random
import unittest

from catalogue import dedup
from contracts import fixtures, prepare, project
from features import SCHEMA_HASH, vector
from rank import rank


class Reference(unittest.TestCase):
    def test_differential(self):
        data = fixtures()
        header = next(data)
        self.assertEqual(header.hash, SCHEMA_HASH)
        self.assertEqual(
            hashlib.sha256(("v1|64|" + ",".join(header.schema)).encode()).hexdigest()[
                :16
            ],
            header.hash,
        )
        tax = {x.id: x for x in header.taxonomy}
        cases = 0
        for case in data:
            cases += 1
            with self.subTest(case=case.id):
                rows, p, q = case.rows, case.profile, case.request
                if case.id == "scale":
                    source = p
                if case.id == "off":
                    target = p
                if case.id in ("off", "shared"):
                    self.assertEqual(
                        p,
                        project(
                            target,
                            source,
                            {"genre.fantasy": "DISLIKED"},
                            tax,
                            case.id == "shared",
                        ),
                    )
                trace = {"dedup": [], "retrieved": [], "eligible": []}
                actual, stats = rank(rows, p, q, tax, trace=trace)
                for key, values in trace.items():
                    self.assertEqual(values, case[key])
                expected = case.result.ranked
                s = case.result.poolStats
                self.assertEqual(
                    stats,
                    (
                        s.canonicalDeduplicatedCount,
                        s.channelRetrievedCount,
                        s.eligibleCount,
                    ),
                )
                self.assertEqual(len(actual), len(expected))
                for (r, b), item, v in zip(actual, expected, case.vectors, strict=True):
                    self.assertEqual(r, item.candidate)
                    for k, x in b.items():
                        if isinstance(x, (float, int)):
                            self.assertAlmostEqual(
                                x, item.breakdown[k], delta=3e-7, msg=k
                            )
                        else:
                            self.assertEqual(x, item.breakdown[k], k)
                    for x, y in zip(
                        vector(r, b, p, q, header.dimensions), v, strict=True
                    ):
                        self.assertAlmostEqual(x, y, delta=3e-7)
                if case.id == "scale":
                    for r in rows:
                        c = r.content
                        signals, vec = prepare(c.rawObservations, tax)
                        self.assertEqual(vec, c.sparseL2Vector)
                        self.assertEqual(
                            [x.normalizedWeight for x in signals],
                            [x.normalizedWeight for x in c.deduplicatedFeatures],
                        )
        self.assertEqual(cases, 24)

    def test_duplicates(self):
        data = fixtures()
        next(data)
        rows = next(data).rows
        rng = random.Random(42)
        for _ in range(100):
            sample = rng.choices(rows, k=rng.randrange(40))
            self.assertEqual(dedup(sample), dedup(sample + sample))
