"""Structured provider evidence for both media. No unstructured extraction."""

from contracts import Row, clip, f, normalized, structured


def registry(taxonomy):
    return {normalized(label): t for t in taxonomy for label in (t.id, t.displayName, *t.synonyms)}


def extract(labels, aliases, source, *, tags=False):
    groups = {}
    for item in labels:
        name = item.name if tags else item.strip()
        feature = aliases.get(normalized(name))
        if not feature:
            continue
        row = structured([name], aliases)[0]
        row["source"] = source
        row["ref"] = ("tag:" if tags else "genre:") + name
        if tags:
            row["isSpoilerSensitive"] |= item.isGeneralSpoiler or item.isMediaSpoiler
            rank = item.rank
            if rank is not None and type(rank) is not int:
                raise ValueError("non-integral tag rank")
            row["relevance"] = f(.65 if rank is None else clip(f(rank / 100), .15, 1))
            row["confidence"] = f(.8 if rank is None else clip(f(f(.65) + f(f(.3) * f(rank / 100))), .6, .95))
        groups.setdefault(feature.id, []).append(row)

    for group in groups.values():
        primary = max(group, key=lambda x: (x.confidence, x.relevance))
        values = [x.relevance for x in group]
        conflict = f(max(values) - min(values)) >= f(.45)
        yield Row(primary, isSpoilerSensitive=any(x.isSpoilerSensitive for x in group),
                  hasContradiction=conflict,
                  confidence=f(primary.confidence * f(.7)) if conflict else primary.confidence)
