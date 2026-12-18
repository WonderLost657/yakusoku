"""Compare synthetic Kotlin fixtures at each supported computation boundary."""

import json
import sys
from math import isclose
from pathlib import Path

from behaviour import reading_evidence, viewing
from content import extract, registry
from contracts import Row, f, project
from fusion import rebuild, summary


def compare(actual, expected):
    for key, value in actual.items():
        ref = expected[key]
        if isinstance(value, float):
            assert isclose(value, ref, abs_tol=1e-6), (key, value, ref)
        else:
            assert value == ref, (key, value, ref)


def replay(path):
    with Path(path).open() as stream:
        cases = (json.loads(line, object_hook=Row, parse_float=lambda s: f(float(s))) for line in stream)
        taxonomy = next(cases)
        aliases = registry(taxonomy)
        tax = {t.id: t for t in taxonomy}
        for i, case in enumerate(cases, 1):
            for labels, source, expected in [(case.labels, "manga", case.genres), (case.tags, "anime", case.mapped)]:
                observations = extract(labels, aliases, source, tags=source == "anime")
                for result, ref in zip(observations, expected, strict=True):
                    compare(result, Row(ref, source=ref.provenance.sourceId, ref=ref.provenance.evidenceRef))
            compare(viewing(case.viewing), case.report)
            evidence = list(reading_evidence(case.rows))
            for result, ref in zip(evidence, case.evidence, strict=True):
                compare(result, ref)
            for rows, choices, rejected, profile in [
                (evidence, case.choices, case.reject, case.profile),
                (case.signed, {"genre.drama": "PREFERRED"}, {}, case.anime),
            ]:
                prefs, pairs = rebuild(rows, choices, rejected, case.now, tax)
                stats, unknown, titles = summary(rows, choices, prefs, pairs, tax)
                assert stats == profile.stats and unknown == set(profile.unknownFeatureIds)
                assert profile.isColdStart == (not rows)
                assert not profile.characterPreferences and not profile.archetypePreferences
                assert titles.keys() == profile.animePreferences.keys()
                for key, title in titles.items():
                    compare(title, profile.animePreferences[key])
                for actual, expected in [(prefs, profile.featurePreferences), (pairs, profile.conditionalPreferences)]:
                    assert actual.keys() == expected.keys(), (i, actual.keys(), expected.keys())
                    for k, v in actual.items():
                        compare(v, expected[k])
            projected = project(case.profile, case.anime, case.shared, tax, True)
            assert projected.featurePreferences == case.projected
            assert set(case.transfer) == case.projected.keys() - case.profile.featurePreferences.keys()
            assert project(case.profile, case.anime, case.shared, tax, False) is case.profile
        assert i == 40
        print(f"{i} unified cases matched")


if __name__ == "__main__":
    replay(sys.argv[1])
