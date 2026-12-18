"""Kotlin serializable test DTOs. Preserve binary32 at JVM Float boundaries."""

import json
import math
import re
import struct
from pathlib import Path


class Row(dict):
    __getattr__ = dict.__getitem__


def f(x):
    return struct.unpack("f", struct.pack("f", x))[0]


def clip(x, lo=0, hi=1):
    return min(hi, max(lo, x))


def fixtures():
    with Path(__file__).with_name("fixtures.jsonl").open() as stream:
        for line in stream:
            yield json.loads(line, object_hook=Row, parse_float=lambda s: f(float(s)))


def dot(a, b):
    return sum(f(v * b[k]) for k, v in a.items() if k in b)


def unit(a):
    norm = math.sqrt(sum(x * x for x in a.values()))
    return Row({k: f(v / norm) for k, v in a.items()}) if norm > 1e-8 else Row()


def normalized(raw):
    return re.sub(r"[-_\s]+", " ", re.sub(r"[^\w.\s-]", " ", raw.lower())).strip()


def prepare(observations, taxonomy):
    """From consolidated ContentSense observations, excluding spoilers."""
    best = {}
    for x in observations:
        if (
            x.presenceState != "PRESENT"
            or x.isSpoilerSensitive
            or min(x.confidence, x.relevance) <= 0
        ):
            continue
        old = best.get(x.featureId)
        if not old or f(x.relevance * x.confidence) > f(old.relevance * old.confidence):
            best[x.featureId] = x
    parents = set()
    edges = {k: set() for k in best}
    for k in best:
        tax = taxonomy.get(k)
        if not tax:
            continue
        for other in tax.relatedIds:
            if other in edges:
                edges[k].add(other)
                edges[other].add(k)
        while tax and tax.parentId:
            parents.add(tax.parentId)
            tax = taxonomy.get(tax.parentId)
    signals = []
    for k, x in best.items():
        seen = {k}
        todo = [k]
        while todo:
            new = edges[todo.pop()] - seen
            todo.extend(new)
            seen.update(new)
        tax = taxonomy.get(k)
        raw = f(x.relevance * f(f(0.4) + f(f(0.6) * x.confidence)))
        w = f(raw * f(0.35)) if k in parents else raw
        w = f(w * f(1 / math.sqrt(len(seen))))
        if tax:
            w = f(w * f(f(0.85) + f(f(0.3) * tax.specificity)))
        signals.append(
            Row(
                featureId=k,
                confidence=x.confidence,
                dimension=x.dimension,
                displayName=tax.displayName if tax else k,
                normalizedWeight=clip(w, f(0.01)),
            )
        )
    scale = f(5 / max(5, sum(x.normalizedWeight for x in signals)))
    for x in signals:
        x.normalizedWeight = f(x.normalizedWeight * scale)
    signals.sort(key=lambda x: -x.normalizedWeight)
    return signals, unit({x.featureId: x.normalizedWeight for x in signals})


def project(target, source, choices, tax, enabled):
    """Apply the existing MediaTaste projection to independent profiles."""
    if not enabled:
        return target
    e = target.explicitPreferences
    direct = set(
        e.preferredFeatureIds + e.dislikedFeatureIds + e.hardExcludedFeatureIds
    )

    def available(k):
        t = tax.get(k)
        return (
            k not in direct
            and t
            and not t.isSpoilerSensitive
            and t.dimension in ("GENRE", "NARRATIVE_THEME", "SETTING", "TONE_MOOD")
        )

    common = {k: v for k, v in choices.items() if available(k)}
    prefs = Row({k: v for k, v in target.featurePreferences.items() if k not in common})
    for k, v in source.featurePreferences.items():
        if (
            not available(k)
            or k in common
            or k in prefs
            or k in e.rejectedInferredFeatures
            or k in source.explicitPreferences.hardExcludedFeatureIds
        ):
            continue
        if v.status in ("CONFLICTED", "UNKNOWN") or (
            v.status != "EXPLICIT" and v.confidence < f(0.2)
        ):
            continue
        prefs[k] = Row(
            v,
            confidence=f(v.confidence * 0.25),
            longTermConfidence=f(v.longTermConfidence * 0.25),
            recentConfidence=f(v.recentConfidence * 0.25),
            confidenceCategory="LOW",
            status="WEAK_POSITIVE" if v.affinity > 0 else "WEAK_NEGATIVE",
            explicitPolarity=None,
        )
    explicit = Row(e)
    for field, polarity in [
        ("preferredFeatureIds", "PREFERRED"),
        ("dislikedFeatureIds", "DISLIKED"),
        ("hardExcludedFeatureIds", "HARD_EXCLUDED"),
    ]:
        explicit[field] = e[field] + [k for k, v in common.items() if v == polarity]
    return Row(target, featurePreferences=prefs, explicitPreferences=explicit)


def structured(genres, aliases):
    observations = []
    for raw in genres:
        t = aliases.get(normalized(raw))
        if t:
            observations.append(
                Row(
                    featureId=t.id,
                    dimension=t.dimension,
                    isSpoilerSensitive=t.isSpoilerSensitive,
                    relevance=f(0.78),
                    confidence=f(0.92),
                    presenceState="PRESENT",
                )
            )
    return observations
