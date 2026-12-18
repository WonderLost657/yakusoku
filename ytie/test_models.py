from dataclasses import replace
from unittest import TestCase

from artifacts import export, load
from models import Example, split, train


class Mechanics(TestCase):
    rows = [
        Example(i, str(i // 2), (0.5, float(i % 2)) + (0.0,) * 62, float(i % 2))
        for i in range(40)
    ]

    def test_round_trip(self):
        for family in ("linear", "mlp"):
            params, report = train(self.rows, family)
            self.assertEqual((params, report), train(self.rows, family))
            raw = export(family, params)
            self.assertEqual(load(raw), params)
            for invalid in ("{}", "[]", raw[:-1], raw.replace("synthetic", "private")):
                self.assertRaises(ValueError, load, invalid)
            self.assertRaises(ValueError, export, family, ([0.0], []))

    def test_leakage(self):
        for change in [
            dict(time=28),
            dict(query="14"),
            dict(provenance="heuristic"),
            dict(label=float("nan")),
        ]:
            self.assertRaises(
                ValueError, split, [replace(self.rows[0], **change)] + self.rows[1:]
            )
