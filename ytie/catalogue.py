import re
from collections import Counter

from contracts import Row, clip, dot, f

CHANNELS = [
    "LONG_TERM_TASTE",
    "RECENT_INTEREST",
    "EXPLICIT_SEED",
    "FAVORITE_AND_REWATCH_SIMILAR",
    "CONDITIONAL_MATCH",
    "CHARACTER_AFFINITY",
    "FRANCHISE_RELATED",
    "SEASONAL_FRESH",
    "PREVIOUSLY_CONSIDERED",
    "PLANNED_LIBRARY",
    "REWATCH_CANDIDATE",
    "EXPLORATION_NOVEL",
    "CATALOG_AND_FALLBACK",
]
# Budget overrides in RetrievalChannel order. The first override is the context boost.
BUDGETS = {
    "PERSONALIZED_DISCOVERY": dict(
        enumerate([110, 80, 70, 70, 50, 40, 40, 60, 30, 30, 40, 45, 80])
    ),
    "SIMILAR_ANIME": {3: 120, 6: 60, 0: 60, 12: 60},
    "RECENT_INTERESTS": {1: 140, 4: 50, 7: 60, 0: 50, 12: 50},
    "SEASONAL": {7: 180, 0: 60, 1: 60},
    "RELATED_FRANCHISE": {6: 160, 3: 60},
    "PREVIOUSLY_CONSIDERED": {8: 160, 9: 60},
    "PLANNED_LIBRARY": {9: 200},
    "REWATCH_SUGGESTIONS": {10: 200},
}


def identity(c):
    if c.canonicalAnimeKey.startswith("manga:"):
        return c.canonicalAnimeKey
    if c.anilistId is not None:
        return ("id", c.anilistId)
    adapt = c.seasonAdaptationType
    if adapt == "UNKNOWN":
        adapt = (c.format or "").upper().strip()
    return ("title", re.sub("[^a-z0-9]", "", c.title.lower()), adapt, c.seasonOrdinal)


def dedup(rows):
    result = {}

    def richness(c):
        return len(c.deduplicatedFeatures) + c.hasSynopsis

    for row in rows:
        k = identity(row.content)
        old = result.get(k)
        if (
            not old
            or richness(row.content) > richness(old.content)
            or (row.isInLibrary and not old.isInLibrary)
        ):
            result[k] = row
    return result


def retrieve(pool, p, q):
    e = p.explicitPreferences
    prefs = p.featurePreferences

    def top(a, b, x, y, n):
        valid = [
            v
            for v in prefs.values()
            if v.status != "UNKNOWN" and v[a] > f(x) and v[b] >= f(y)
        ]
        return {v.featureId for v in sorted(valid, key=lambda v: -f(v[a] * v[b]))[:n]}

    long = top("longTermAffinity", "confidence", 0.12, 0.18, 12)
    recent = top("recentAffinity", "recentConfidence", 0.15, 0.2, 10)
    chars = {
        v.characterId
        for v in p.characterPreferences.values()
        if v.affinity > f(0.15) and v.confidence >= 0.25
    }
    arches = {a.lower() for a in e.preferredCharacterArchetypes}
    known = {k for k, v in prefs.items() if v.affinity > f(0.1)}
    roots = set(p.animePreferences)
    seed = Counter()
    for r in pool.values():
        c = r.content
        key = c.canonicalAnimeKey
        explicit = key == q.seedAnimeKey
        if explicit or r.isInLibrary or r.isFavorite or r.isCompleted:
            roots.update([key, c.franchiseRoot])
        summary = p.animePreferences.get(key)
        if (
            explicit
            or r.isFavorite
            or r.isRewatched
            or (r.userRatingNormalized or 0) >= 0.75
            or (summary and (summary.isExplicitlyLiked or summary.affinity >= f(0.35)))
        ):
            w = 2 if explicit else 1.4 if r.isRewatched else 1.2 if r.isFavorite else 1
            for k, v in c.sparseL2Vector.items():
                seed[k] += v * w
    peak = max(seed.values(), default=1)
    seed = {k: f(v / peak) for k, v in seed.items()}
    buckets = [[] for _ in CHANNELS]
    for k, r in pool.items():
        c = r.content
        key = c.canonicalAnimeKey
        features = c.deduplicatedFeatures
        if (
            (c.isAdult and not q.allowAdultContent)
            or r.isDismissed
            or key in e.notInterestedAnimeKeys
            or e.explicitAnimeReactions.get(key) == "DISLIKE"
            or any(
                x.normalizedWeight >= 0.25 and x.featureId in e.hardExcludedFeatureIds
                for x in features
            )
        ):
            continue
        ids = {x.featureId for x in features}
        sim = clip(dot(c.sparseL2Vector, seed))
        quality = (
            0.5 if c.communityScoreNormalized is None else c.communityScoreNormalized
        )
        unfamiliar = sum(
            x.featureId not in known
            and x.dimension != "FORMAT_STRUCTURE"
            and x.confidence >= f(0.65)
            for x in features
        )
        scores = [
            len(ids & long),
            len(ids & recent),
            len(ids.intersection(e.preferredFeatureIds)),
            max(sim, r.seedSimilarityScore)
            if sim >= 0.18 or r.seedSimilarityScore >= f(0.2)
            else 0,
            any(
                ids.issuperset(pair.featureIds)
                for pair in p.conditionalPreferences.values()
            ),
            sum(i in chars for i in c.characterIds)
            + sum(i in arches for i in c.characterArchetypes),
            c.franchiseRoot in roots
            or any(x.targetAnimeKey in roots for x in c.franchiseRelations),
            1.2 if c.isAiring else c.year is not None and c.year >= q.referenceYear - 1,
            r.isPreviouslyConsidered and not r.isCompleted,
            r.watchStatus == "IN_LIBRARY_PLANNED",
            (1.5 if r.isRewatched else 1)
            if r.isCompleted
            and (r.isFavorite or r.isRewatched or (r.userRatingNormalized or 0) >= 0.75)
            else 0,
            quality + 0.1 * unfamiliar if unfamiliar and quality >= f(0.65) else 0,
            quality,
        ]
        for i, value in enumerate(scores):
            if value or i == 12:
                buckets[i].append((k, value))
    merged = {}
    budget = BUDGETS[q.context]
    for i, b in enumerate(buckets):
        for k, _ in sorted(b, key=lambda item: -item[1])[: budget.get(i, 40)]:
            merged.setdefault(k, []).append(i)

    def priority(k):
        ch = merged[k]
        boost = (
            4 * (2 in ch) + 3 * (0 in ch) + 3 * (1 in ch)
            if q.context == "PERSONALIZED_DISCOVERY"
            else 10 * (next(iter(budget)) in ch)
        )
        return -min(5, len(ch)) - boost

    return [
        Row(pool[k], channels=[CHANNELS[i] for i in merged[k]])
        for k in sorted(merged, key=priority)[
            : max(q.maxRetrievedPoolSize, 2 * q.limit)
        ]
    ]
