import unittest
from random import Random

from behaviour import reading_evidence, viewing
from content import extract, registry
from contracts import Row
from fusion import aggregate, horizons, rebuild


class Unified(unittest.TestCase):
    def test_provider_aliases_and_conflicts(self):
        feature = Row(id="genre.action", displayName="Action", synonyms=["battle"],
                      dimension="GENRE", isSpoilerSensitive=False)
        aliases = registry([feature])
        tag = Row(name="Battle", rank=95, isGeneralSpoiler=False, isMediaSpoiler=False)
        lower = Row(tag, name=" ACTION ", rank=10, isGeneralSpoiler=True)
        observation, = extract([lower, tag], aliases, "anime", tags=True)
        self.assertEqual(observation.ref, "tag:Battle")
        self.assertTrue(observation.hasContradiction and observation.isSpoilerSensitive)
        self.assertAlmostEqual(observation.confidence, .935 * .7, places=6)
        self.assertFalse(list(extract(["", "missing"], aliases, "manga")))

    def test_observation_identity_and_order(self):
        row = Row(work="manga:1", session="a", kind="ENGAGED", time=1, chapter=1,
                  context="", features=["genre.action"] * 2)
        self.assertFalse(list(reading_evidence([row, Row(row, chapter=2), Row(row, kind="VISIBLE")])))
        rows = [Row(row, session=str(i), time=i) for i in range(20)]
        expected = list(reading_evidence(rows))
        self.assertEqual(expected[0].supportingObservationCount, 4)
        rng = Random(4)
        for _ in range(100):
            rng.shuffle(rows)
            self.assertEqual(list(reading_evidence(rows + rows)), expected)

    def test_technical_abandonment(self):
        session = Row(errorCategory="NONE", activeWatchMs=85, bufferingMs=15,
                      isIncomplete=False, interruptionReason=None, editionKey="sub",
                      isImported=False, completionState="PARTIAL")
        self.assertTrue(viewing([], [session]).shouldWithholdNegativeContentInference)
        for change in [dict(bufferingMs=0), dict(isImported=True), dict(completionState="COMPLETED")]:
            self.assertFalse(viewing([], [Row(session, **change)]).shouldWithholdNegativeContentInference)

    def test_decay_saturation_and_rejection(self):
        self.assertEqual(horizons(1, 0), (1., 1.))
        self.assertEqual(horizons(0, 21 * 86400000, True)[1], .85)
        self.assertEqual(horizons(0, 3650 * 86400000)[0], .25)
        feature = "genre.drama"
        tax = {feature: Row(specificity=.5)}
        unit = Row(canonicalAnimeKey="a", contentFeatureId=feature, granularity="CONTENT_FEATURE",
                   direction="NEGATIVE", magnitude=1., confidence=1., latestObservedUtcMs=3,
                   behaviouralDataCompleteness="COMPLETE", contentAnnotationConfidence=1.,
                   timelineAlignmentConfidence=1.)
        rows = [Row(unit, evidenceId=str(i)) for i in range(100)]
        self.assertEqual(next(aggregate(rows, {})).mass, 1.6)
        prefs, _ = rebuild(rows, {}, {feature: "2"}, 4, tax)
        self.assertEqual(prefs[feature].affinity, 0.)
        rows.append(Row(unit, canonicalAnimeKey="b", evidenceId="new"))
        prefs, _ = rebuild(rows, {}, {feature: "2"}, 4, tax)
        self.assertLess(prefs[feature].affinity, 0.)
