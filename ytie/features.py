from math import isfinite, log1p

from contracts import clip, f
from rank import known

SCHEMA_HASH = "85a942ec0a7f5685"


def vector(r, b, p, q, dimensions):
    c = r.content
    features = c.deduplicatedFeatures
    v = [
        b.statisticalScore,
        b.longTermAffinity,
        b.recentAffinity,
        b.explicitEffect,
        b.narrativeCompatibility,
        b.storytellingCompatibility,
        b.characterCompatibility,
        b.conditionalContribution / f(0.22),
        b.negativePenalty,
        b.semanticSimilarity,
        b.knownPreferenceCoverage,
        b.overallConfidence,
        c.meanFeatureConfidence,
        b.freshnessPrior,
        b.qualityPrior,
        b.noveltyScore,
    ]
    v.extend(
        b.languageStatus == x
        for x in ("CONFIRMED_COMPATIBLE", "CONFIRMED_INCOMPATIBLE", "UNKNOWN")
    )
    v.extend(
        [
            q.languageMode != "NO_PREFERENCE",
            q.context == "PERSONALIZED_DISCOVERY",
            q.context == "RECENT_INTERESTS",
            q.context == "SIMILAR_ANIME",
            q.context in ("SEASONAL", "RELATED_FRANCHISE"),
        ]
    )
    for d in dimensions:
        group = [x for x in features if x.dimension == d]
        count = weight = aff = 0
        for x in group:
            pref = p.featurePreferences.get(x.featureId)
            if known(pref):
                count += 1
                w = f(x.normalizedWeight * x.confidence) * (0.3 + 0.7 * pref.confidence)
                weight += w
                aff += pref.affinity * w
        v.extend([aff / (weight + 0.25), count / max(1, len(group))])
    v.extend(
        [
            p.isColdStart,
            log1p(p.stats.totalActiveEvidenceCount) / 6,
            log1p(p.stats.supportingAnimeCount) / 5,
            log1p(len(features)) / 3.5,
            c.isAiring,
            (c.format or "").upper() == "TV",
            (c.format or "").upper() == "MOVIE",
            (c.seasonOrdinal or 1) > 1,
            r.watchStatus == "IN_LIBRARY_PLANNED",
            r.isPreviouslyConsidered,
            r.isFavorite,
            r.isRewatched,
            not c.genres,
            not c.hasSynopsis,
            not c.hasStructuredTags,
            not c.characterIds,
            c.verifiedSceneCount == 0,
            c.communityScoreNormalized is None,
            c.year is None,
            c.languageMetadata.confirmedDubAvailable is None
            and c.languageMetadata.confirmedSubAvailable is None,
            c.metadataCoverage < f(0.35),
            b.knownPreferenceCoverage < f(0.35),
            b.explicitEffect > f(0.05),
            b.explicitEffect < -f(0.05),
        ]
    )
    if len(v) != 64:
        raise ValueError("dimension mismatch")
    return [f(clip(x, -1, 1)) if isfinite(x) else 0 for x in v]
