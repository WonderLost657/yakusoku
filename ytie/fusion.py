"""Rebuild direct feature and pair inputs from independent content-feature units."""

from collections import defaultdict
from itertools import combinations
from math import exp, log1p
from statistics import mean

from contracts import Row, clip, f


def horizons(time, now, explicit=False):
    days = max(0, now - time) / 86400000
    return (max(.75 if explicit else .25, 2 ** (-days / 365)),
            max(.85 if explicit and days <= 21 else 0, 2 ** (-days / 21)))


def aggregate(rows, rejected):
    groups = defaultdict(list)
    for r in rows:
        if r.granularity != "CONTENT_FEATURE" or r.direction not in ("POSITIVE", "NEGATIVE", "AMBIGUOUS"):
            raise ValueError("expected independent feature units")
        if r.latestObservedUtcMs <= int(rejected.get(r.contentFeatureId, -1)):
            continue
        groups[r.canonicalAnimeKey, r.contentFeatureId, r.direction].append(r)
    for (work, feature, direction), units in groups.items():
        def weight(r):
            return clip(r.magnitude * r.confidence) * (1.35 if r.get("isExplicit") else 1)
        ordered = sorted(units, key=weight, reverse=True)
        explicit = any(r.get("isExplicit") for r in units)
        mass = min(1.6, weight(ordered[0]) + .35 * log1p(sum(map(weight, ordered[1:]))))
        count = 1.15 if explicit else clip(ordered[0].confidence + .25 * log1p(len(units) - 1), .15, 1.25)
        yield Row(work=work, feature=feature, direction=direction, mass=mass, count=count,
                  time=max(r.latestObservedUtcMs for r in units), explicit=explicit)


def status(a, c, contradiction, polarity, count):
    if polarity:
        return "EXPLICIT"
    if count < .2 and abs(a) < .05:
        return "UNKNOWN"
    if contradiction >= .45:
        return "CONFLICTED"
    if abs(a) < .08:
        return "UNKNOWN"
    strength = "STRONG" if abs(a) >= .38 and c >= .45 else "WEAK"
    return strength + ("_POSITIVE" if a > 0 else "_NEGATIVE")


def rebuild(rows, choices, rejected, now, taxonomy):
    groups = defaultdict(list)
    works = defaultdict(list)
    for g in aggregate(rows, rejected):
        groups[g.feature].append(g)
        works[g.work].append(g)
    prefs = {}
    for feature in dict.fromkeys([*groups, *choices, *rejected]):
        items = groups[feature]
        raw = [r for r in rows if r.contentFeatureId == feature]
        n = len({g.work for g in items})
        pos = neg = recent_pos = recent_neg = ambiguous = count = 0.
        for g in items:
            long, recent = horizons(g.time, now, g.explicit)
            if g.direction == "AMBIGUOUS":
                ambiguous += g.mass * .5
                count += g.count * .4
                continue
            count += g.count
            if g.direction == "POSITIVE":
                pos += g.mass * long
                recent_pos += g.mass * recent
            else:
                neg += g.mass * long
                recent_neg += g.mass * recent
        polarity = choices.get(feature)
        if feature in rejected and n < 2 and not polarity:
            pos = neg = recent_pos = recent_neg = count = 0.
        inferred = f((pos - neg) / (pos + neg + 2.5))
        recent = f((recent_pos - recent_neg) / (recent_pos + recent_neg + 2.5))
        disagreement = (n > 0 and feature in rejected) if not polarity else (
            count >= .8 and (inferred < -.15 if polarity == "PREFERRED" else inferred > .15))
        conflict = max((2 * min(pos, neg) + ambiguous) / (pos + neg + ambiguous + 1e-6),
                       .35 if disagreement else 0,
                       .2 if abs(recent - inferred) >= .30 and min(pos + neg, recent_pos + recent_neg) >= .5 else 0)
        affinity = {"PREFERRED": max(.65, inferred), "DISLIKED": min(-.65, inferred),
                    "HARD_EXCLUDED": -1.}.get(polarity, inferred)
        diversity = [.35, .56, .78, .9, 1.][min(n, 4)]
        completeness = {"COMPLETE": 1., "PARTIAL": .78, "INCOMPLETE_PROCESS_DEATH": .6,
                        "LEGACY_ONLY": .5, "LOST_OR_UNCERTAIN": .35}
        quality = mean(.45 * completeness[r.behaviouralDataCompleteness] +
                       .35 * r.contentAnnotationConfidence + .2 * r.timelineAlignmentConfidence for r in raw) if raw else 1.
        def confidence(support, confirmed=False):
            if polarity:
                return .96
            base = (1 - exp(-support / 2.8)) * diversity * clip(quality, .25, 1.) * (1 - .55 * conflict)
            return min(.96, base * 1.15) if confirmed else min(.92, base)
        c = confidence(count, any(g.explicit for g in items))
        rc = confidence(count * (recent_pos + recent_neg) / (pos + neg + 1e-6)) if recent_pos + recent_neg else 0.
        prefs[feature] = Row(
            affinity=affinity, confidence=c, recentAffinity=recent, longTermAffinity=affinity,
            recentConfidence=rc, longTermConfidence=c, positiveEvidenceMass=pos, negativeEvidenceMass=neg,
            effectiveIndependentEvidenceCount=count, distinctAnimeCount=n, contradictionLevel=conflict,
            status=status(affinity, c, conflict, polarity, count), explicitPolarity=polarity,
            originKind=("HYBRID" if items else "EXPLICIT") if polarity else "INFERRED",
            correctionStatus="USER_REJECTED" if feature in rejected else "NONE",
            relevantEvidenceIds=list(dict.fromkeys(r.evidenceId for r in raw))[:16])
    return prefs, pairs(works, prefs, taxonomy, now)


def pairs(works, prefs, taxonomy, now):
    masses = defaultdict(lambda: ({}, {}))
    for work, items in works.items():
        for side, direction in enumerate(("POSITIVE", "NEGATIVE")):
            ranked = sorted((g for g in items if g.direction == direction),
                            key=lambda g: -g.mass * taxonomy[g.feature].specificity)
            for a, b in combinations(ranked[:5], 2):
                x, y = taxonomy[a.feature], taxonomy[b.feature]
                if x.dimension == y.dimension or x.parentId == y.id or y.parentId == x.id:
                    continue
                weight = horizons(max(a.time, b.time), now, a.explicit or b.explicit)[0]
                masses[tuple(sorted((x.id, y.id)))][side][work] = min(a.mass, b.mass) * weight
    result = {}
    for (x, y), (positive, negative) in masses.items():
        n = len(positive.keys() | negative.keys())
        p, q = sum(positive.values()), sum(negative.values())
        if n < 2 or p + q <= .15:
            continue
        affinity = (p - q) / (p + q + 3)
        lift = affinity - (prefs[x].affinity + prefs[y].affinity) / 2
        if abs(affinity) < .1 and abs(lift) < .12:
            continue
        conflict = 2 * min(p, q) / (p + q + 1e-6)
        c = (1 - exp(-n / 3.5)) * (.55 + .45 * min(1, abs(lift) / .35)) * (1 - .55 * conflict) * .85
        result[f"cond:{x}+{y}"] = Row(affinity=affinity, interactionLift=lift, confidence=clip(c, .1, .48 if n <= 2 else .84))
    return result


def summary(rows, choices, prefs, conditions, taxonomy):
    """Feature-only observations supply no title-level preference or scene coverage."""
    titles = defaultdict(list)
    for row in rows:
        titles[row.canonicalAnimeKey].append(row.evidenceId)
    unknown = {k for k, t in taxonomy.items() if not t.isSpoilerSensitive and
               (k not in prefs or prefs[k].status == "UNKNOWN")}
    stats = Row(
        totalFeatureCount=len(prefs),
        positiveFeatureCount=sum(p.status.endswith("_POSITIVE") or
                                 (p.status == "EXPLICIT" and p.affinity > 0) for p in prefs.values()),
        negativeFeatureCount=sum(p.status.endswith("_NEGATIVE") or
                                 (p.status == "EXPLICIT" and p.affinity < 0) for p in prefs.values()),
        conflictedFeatureCount=sum(p.status == "CONFLICTED" for p in prefs.values()),
        unknownFeatureCount=len(unknown), conditionalPreferenceCount=len(conditions),
        characterPreferenceCount=0, explicitPreferenceCount=len(choices),
        supportingAnimeCount=len(titles), totalActiveEvidenceCount=len(rows), sceneAnnotatedEvidenceCount=0)
    return stats, unknown, {work: Row(status="UNKNOWN", affinity=0., confidence=0.,
                                     relevantEvidenceIds=ids[:12]) for work, ids in titles.items()}
