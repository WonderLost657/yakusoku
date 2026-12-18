"""Statistical v1. Inputs are one medium's prepared rows and effective TasteFusion profile."""

from collections import Counter
from math import sqrt, tanh

from catalogue import dedup, retrieve
from contracts import Row, clip, dot, f, unit


def known(p):
    return p is not None and p.status != "UNKNOWN"


def recent(p):
    return p.recentAffinity if p.recentConfidence >= f(0.2) else p.longTermAffinity


def conditional(weights, p, tax):
    matches = []
    exposed = max(p.stats.supportingAnimeCount, len(p.animePreferences))
    for cp in p.conditionalPreferences.values():
        n = cp.distinctAnimeCount
        if n < 2 or any(weights.get(k, 0) < f(0.30) for k in cp.featureIds):
            continue
        a, b = cp.featureIds[:2]

        def affinity(k):
            pref = p.featurePreferences.get(k)
            return f(pref.affinity * pref.confidence) if known(pref) else 0

        lift = clip(f(cp.affinity - f(0.5 * (affinity(a) + affinity(b)))), -0.8, 0.8)
        if abs(lift) < f(0.08):
            continue
        count = max(n, cp.effectiveIndependentEvidenceCount)
        exposure = clip(n / exposed, 0.05) if exposed else 0.5
        conf = clip(
            cp.confidence
            * count
            / (count + 4)
            * (0.65 + 0.35 * min(1, 3 * exposure))
            * (1 - 0.5 * cp.contradictionLevel),
            0.05,
            0.35 if n <= 2 else 0.8,
        )
        x, y = tax.get(a), tax.get(b)
        correlated = (
            x
            and y
            and (
                x.dimension == y.dimension
                or x.parentId == b
                or y.parentId == a
                or a in y.relatedIds
                or b in x.relatedIds
            )
        )
        value = f(
            clip(
                lift
                * conf
                * min(weights[a], weights[b])
                * (0.45 if correlated else 1)
                * 0.28,
                -0.14,
                0.14,
            )
        )
        if abs(value) >= f(0.005):
            matches.append((cp.displayName, value))
    return f(clip(sum(v for _, v in matches), -0.22, 0.22)), [
        k for k, _ in sorted(matches, key=lambda t: -abs(t[1]))[:4]
    ]


def language(m, mode):
    audio = set(m.knownAudioLanguages)
    if mode == "NO_PREFERENCE":
        return None
    if mode == "OTHER_LANGUAGE":
        return True if audio - {"ja", "japanese", "en", "english"} else None
    dub = "DUB" in mode
    confirmed = m.confirmedDubAvailable if dub else m.confirmedSubAvailable
    if confirmed is not None:
        return confirmed
    match = (
        audio & {"en", "english"}
        if dub
        else audio & {"ja", "japanese"} or m.knownSubtitleLanguages
    )
    return True if match else None


def score(r, p, q, roots, positive, blend, tax, shown):
    c = r.content
    ctx = q.context
    e = p.explicitPreferences
    lang = language(c.languageMetadata, q.languageMode)
    rewatch = ctx == "REWATCH_SUGGESTIONS"
    planned = ctx == "PLANNED_LIBRARY"
    related = ctx == "RELATED_FRANCHISE"
    seasonal = ctx == "SEASONAL"
    sequel = (c.seasonOrdinal or 1) > 1
    familiar = c.franchiseRoot in roots
    if r.userRatingNormalized is not None and r.userRatingNormalized <= f(0.4):
        return
    if rewatch and not (r.isCompleted or r.isRewatched):
        return
    if planned and r.watchStatus != "IN_LIBRARY_PLANNED":
        return
    if not (rewatch or related):
        if q.excludeCompleted and r.isCompleted:
            return
        if q.excludeLibrary and r.isInLibrary and not planned:
            return
    if ctx == "PERSONALIZED_DISCOVERY" and sequel and not familiar:
        return
    if q.languageMode.startswith("STRICT") and (
        lang is False
        or lang is None
        and q.unknownLanguagePolicy == "REQUIRE_CONFIRMED_MATCH"
    ):
        return
    weights = {}
    pos, neg, notes = [], [], []
    mass = known_mass = conf = long_sum = recent_sum = norm = narr = nw = story = sw = (
        explicit
    ) = penalty = 0.0
    count = unfamiliar = 0
    for x in c.deduplicatedFeatures:
        k = x.featureId
        weights[k] = x.normalizedWeight
        w = x.normalizedWeight * x.confidence
        mass += w
        if k not in e.hardExcludedFeatureIds:
            if k in e.dislikedFeatureIds:
                explicit -= 0.45 * w
                notes.append("Disliked: " + x.displayName)
            elif k in e.preferredFeatureIds:
                explicit += 0.35 * w
                notes.append("Preferred: " + x.displayName)
        v = p.featurePreferences.get(k)
        unfamiliar += int(
            (not known(v) or v.distinctAnimeCount <= 1) and x.confidence >= f(0.6)
        )
        if not known(v):
            continue
        count += 1
        known_mass += w
        conf += w * v.confidence
        eff = w * (0.3 + 0.7 * v.confidence)
        norm += eff
        long_sum += v.longTermAffinity * eff
        recent_sum += recent(v) * eff
        aff = (1 - blend) * v.longTermAffinity + blend * recent(v)
        fraction = (
            0.5
            if x.dimension == "CHARACTER_TRAIT"
            else int(x.dimension in ("GENRE", "NARRATIVE_THEME", "SETTING"))
        )
        narr += aff * eff * fraction
        nw += eff * fraction
        story += aff * eff * (1 - fraction)
        sw += eff * (1 - fraction)
        contribution = f(aff * v.confidence * w)
        if contribution > f(0.03):
            pos.append((x.displayName, contribution))
        elif aff < 0 and (
            contribution < -f(0.03) or v.status in ("WEAK_NEGATIVE", "STRONG_NEGATIVE")
        ):
            penalty += abs(aff) * v.confidence * w
            neg.append((x.displayName, -contribution))
    chars = []
    for k in c.characterIds:
        v = p.characterPreferences.get(k)
        if known(v):
            chars.append(f(v.affinity * v.confidence))
    for k in c.characterArchetypes:
        v = p.archetypePreferences.get(k)
        if k in e.preferredCharacterArchetypes:
            chars.append(0.7)
        elif k in e.dislikedCharacterArchetypes:
            chars.append(-0.7)
        elif known(v):
            chars.append(f(v.affinity * v.confidence))
    if rewatch and r.isFavorite:
        explicit += 0.25
        notes.append("Favorited anime")
    cond, names = conditional(weights, p, tax)
    size = len(c.deduplicatedFeatures)
    cov = f(count / max(1, size))
    novelty = f(
        f(unfamiliar / max(1, size)) * (1 if f(0.2) <= cov <= 0.75 else f(0.55))
    )
    vector = c.sparseL2Vector
    denom = sqrt(dot(vector, vector)) * sqrt(dot(positive, positive))
    sim = f(clip(dot(vector, positive) / denom)) if denom > 1e-8 else 0
    quality = (
        0.5 if c.communityScoreNormalized is None else clip(c.communityScoreNormalized)
    )
    age = q.referenceYear - c.year if c.year is not None else None
    fresh = (
        0.4
        if age is None
        else 1
        if age <= 1
        else {2: 0.85, 3: 0.7, 4: 0.55}.get(age, max(0.1, 1 / (1 + 0.15 * (age - 1))))
    )
    fresh = f(max(0.92 * c.isAiring, fresh))
    prior = f(f(f(0.65) * quality) + f(f(0.35) * fresh))
    lang_score = f({True: 0.12, False: -0.25, None: 0}[lang])
    lang_norm = clip(f(lang_score + f(0.35)) * 2)
    bonus = clip(
        {
            "PERSONALIZED_DISCOVERY": 0.1 * (sequel and familiar)
            + 0.03 * ("PREVIOUSLY_CONSIDERED" in r.channels),
            "SIMILAR_ANIME": clip(r.seedSimilarityScore * 0.2, 0, 0.2),
            "SEASONAL": 0.1 * c.isAiring
            + 0.06
            * (
                q.currentSeasonName is not None
                and (c.seasonName or "").lower() == (q.currentSeasonName or "").lower()
            ),
            "RELATED_FRANCHISE": 0.15 * familiar,
            "PREVIOUSLY_CONSIDERED": 0.12 * r.isPreviouslyConsidered,
            "PLANNED_LIBRARY": 0.12,
            "REWATCH_SUGGESTIONS": 0.14 * r.isRewatched
            + 0.1 * r.isFavorite
            + 0.08 * ((r.userRatingNormalized or 0) >= f(0.8)),
        }.get(ctx, 0),
        0,
        0.25,
    )
    long = f(long_sum / (norm + 0.6))
    short = f(recent_sum / (norm + 0.6))
    narrative = f(narr / (nw + 0.35))
    style = f(story / (sw + 0.35))
    character = f(sum(chars) / (len(chars) + 1.5))
    explicit = f(clip(explicit, -0.65, 0.55))
    penalty = f(penalty / (mass + 0.5))

    def plus(*terms):
        total = 0
        for term in terms:
            total = f(total + f(term))
        return total

    cold = p.isColdStart and not (
        p.featurePreferences
        or e.preferredFeatureIds
        or e.dislikedFeatureIds
        or e.favoriteAnimeKeys
        or e.explicitAnimeRatings
    )
    if cold:
        value = plus(
            f(0.45) * prior,
            0.25 * sim,
            f(0.15) * lang_norm,
            f(0.15) * r.seedSimilarityScore,
            bonus,
        )
    else:
        net = plus(
            (1 - blend) * long + blend * short,
            f(0.22) * narrative,
            f(0.14) * style,
            f(0.12) * character,
            cond,
            explicit,
            -f(0.3) * penalty,
        )
        rel = f(0.5 + 0.5 * tanh(1.35 * net))
        value = plus(
            f(0.62 if seasonal else 0.68) * rel,
            f(0.14) * sim,
            f(0.08) * lang_norm,
            f(0.16 if seasonal else 0.10) * prior,
            bonus,
            -0.05 * (c.canonicalAnimeKey in shown),
        )

    def top(items, n):
        return [k for k, _ in sorted(items, key=lambda t: -t[1])[:n]]

    confidence = (
        f(
            conf
            / known_mass
            * (0.35 + 0.65 * cov)
            * (0.5 + 0.5 * c.meanFeatureConfidence)
        )
        if known_mass
        else 0
    )
    limitations = []
    if c.metadataCoverage < f(0.35):
        limitations.append("Limited content metadata available")
    if c.verifiedSceneCount == 0:
        limitations.append("No verified scene-level annotations")
    if q.languageMode != "NO_PREFERENCE" and lang is None:
        limitations.append("Audio/subtitle language availability unknown")
    return Row(
        confidenceLimitations=["Limited personal viewing history available"]
        if p.isColdStart
        else ["Low preference confidence for matched features"]
        if confidence < f(0.35)
        else [],
        metadataLimitations=limitations,
        metadataCoverage=c.metadataCoverage,
        statisticalScore=clip(value),
        finalScore=clip(value),
        noveltyScore=novelty,
        semanticSimilarity=sim,
        knownPreferenceCoverage=cov,
        qualityPrior=quality,
        freshnessPrior=fresh,
        negativePenalty=penalty,
        explicitEffect=explicit,
        longTermAffinity=long,
        recentAffinity=short,
        conditionalContribution=cond,
        characterCompatibility=character,
        narrativeCompatibility=narrative,
        storytellingCompatibility=style,
        contextBonus=bonus,
        languageCompatibility=lang_score,
        languageStatus={
            None: "UNKNOWN",
            True: "CONFIRMED_COMPATIBLE",
            False: "CONFIRMED_INCOMPATIBLE",
        }[lang],
        overallConfidence=confidence,
        positiveMatches=top(pos, 4),
        negativeMatches=top(neg, 3),
        conditionalMatches=names,
        explicitEffectsApplied=notes[:3],
    )


def rerank(scored, q):
    def tie(pair):
        c = pair[0].content
        return (c.canonicalAnimeKey.encode("utf-16-be"), c.title.encode("utf-16-be"))

    pool = sorted(scored, key=lambda pair: (-pair[1].finalScore, tie(pair)))[:120]
    relevant = any(b.finalScore >= q.minRelevanceFloor for _, b in pool)
    lam = clip(q.diversityLambda, f(0.55), f(0.95))
    result = []
    counts = Counter()
    similarities = [0.0] * len(pool)
    while pool and len(result) < q.limit:
        best = None
        high = -float("inf")
        for i, (r, b) in enumerate(pool):
            c = r.content
            if counts[c.franchiseRoot] >= q.maxPerFranchise:
                continue
            if result:
                prev = result[-1][0].content
                sim = 0.65 * clip(
                    dot(c.sparseL2Vector, prev.sparseL2Vector)
                ) + 0.35 * bool(
                    c.franchiseRoot.strip() and c.franchiseRoot == prev.franchiseRoot
                )
                similarities[i] = max(similarities[i], sim)
            above = b.finalScore >= q.minRelevanceFloor
            boost = 0.05 * b.noveltyScore if above else 0
            loss = (1 - lam) * similarities[i]
            mmr = lam * (b.finalScore + boost) - loss - 0.25 * (relevant and not above)
            if mmr > high + 1e-9 or (
                abs(mmr - high) <= 1e-9 and tie(pool[i]) < tie(pool[best])
            ):
                best, high, adjust = i, mmr, boost - loss
        if best is None:
            result.extend(
                (r, Row(b, rerankDiversityAdjustment=f(-0.1)))
                for r, b in pool[: q.limit - len(result)]
            )
            break
        r, b = pool.pop(best)
        similarities.pop(best)
        counts[r.content.franchiseRoot] += 1
        result.append((r, Row(b, rerankDiversityAdjustment=f(adjust))))
    return result


def rank(rows, p, q, tax, shown=(), trace=None):
    if not rows or q.limit <= 0:
        return [], (0, 0, 0)
    pool = dedup(rows)
    candidates = retrieve(pool, p, q)
    blend = {"RECENT_INTERESTS": 0.75, "REWATCH_SUGGESTIONS": 0.15}.get(q.context, 0.30)
    raw = {}
    for k, v in p.featurePreferences.items():
        if known(v):
            aff = f(f(f(1 - f(blend)) * v.longTermAffinity) + f(f(blend) * recent(v)))
            if aff > 0:
                raw[k] = f(aff * v.confidence)
    for k in p.explicitPreferences.preferredFeatureIds:
        raw[k] = max(0.85, raw.get(k, 0))
    positive = unit(raw)
    roots = {
        r.content.franchiseRoot
        for r in rows
        if r.isInLibrary or r.isFavorite or r.isCompleted
    }
    scored = [
        (r, b)
        for r in candidates
        if (b := score(r, p, q, roots, positive, blend, tax, shown))
    ]
    if trace is not None:
        trace.update(
            dedup=[r.content.candidateId for r in pool.values()],
            retrieved=[r.content.candidateId for r in candidates],
            eligible=[r.content.candidateId for r, b in scored],
        )
    return rerank(scored, q), (len(pool), len(candidates), len(scored))
