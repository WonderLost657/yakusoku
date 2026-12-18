"""Synthetic experiments only. No production activation or data ingestion."""

from dataclasses import dataclass
from itertools import combinations, product
from math import exp, log2, tanh

from contracts import clip, f


@dataclass(frozen=True)
class Example:
    time: int
    query: str
    features: tuple
    label: float
    provenance: str = "synthetic"


def split(rows):
    ordered = sorted(rows, key=lambda x: x.time)
    n = len(ordered)
    if n < 20:
        raise ValueError("need chronological holdouts")
    for r in ordered:
        if (
            r.provenance != "synthetic"
            or len(r.features) != 64
            or not 0 <= r.label <= 1
            or not 0 <= r.features[0] <= 1
            or not all(-1 <= x <= 1 for x in r.features)
        ):
            raise ValueError("invalid synthetic example")
    a, b = int(n * 0.70), int(n * 0.85)
    parts = ordered[:a], ordered[a:b], ordered[b:]
    for x, y in combinations(parts, 2):
        if x[-1].time >= y[0].time or {r.query for r in x}.intersection(
            r.query for r in y
        ):
            raise ValueError("query or timestamp crosses split")
    return parts


def groups(rows):
    result = {}
    for r in rows:
        result.setdefault(r.query, []).append(r)
    return result.values()


def forward(params, x):
    w, b = params
    if len(w) == 64:
        return tanh(sum((a * v for a, v in zip(w, x, strict=True)), b[0])), []
    hidden = [
        max(0.0, sum((w[h * 64 + i] * v for i, v in enumerate(x)), b[h]))
        for h in range(32)
    ]
    return tanh(sum((w[2048 + h] * v for h, v in enumerate(hidden)), b[-1])), hidden


def train(rows, architecture="linear", epochs=None):
    train_set, val, test = split(rows)
    if architecture == "linear":
        w, b = [0.0] * 64, [0.0]
        for _ in range(40 if epochs is None else epochs):
            for group in groups(train_set):
                pos = [r for r in group if r.label >= f(0.65)]
                neg = [r for r in group if r.label <= f(0.45)]
                if pos and neg:
                    for a, z in product(pos, neg):

                        def score(r):
                            return r.features[0] + 0.15 * forward((w, b), r.features)[0]

                        grad = (
                            1 / (1 + exp(-clip(6 * (score(a) - score(z)), -20, 20))) - 1
                        )
                        for i in range(64):
                            w[i] -= 0.04 * (
                                grad * f(a.features[i] - z.features[i]) + 0.01 * w[i]
                            )
                else:
                    for r in group:
                        err = 0.5 + 0.5 * forward((w, b), r.features)[0] - r.label
                        for i, x in enumerate(r.features):
                            w[i] -= 0.04 * (err * x + 0.01 * w[i])
                        b[0] -= 0.04 * err
    elif architecture == "mlp":
        seed = 42
        w, b = [], [0.0] * 33
        for _ in range(2080):
            seed = (seed * 6364136223846793005 + 1442695040888963407) % (1 << 64)
            w.append((((seed >> 16) & 65535) / 65535 - 0.5) * 0.1)
        for _ in range(30 if epochs is None else epochs):
            for r in train_set:
                res, hidden = forward((w, b), r.features)
                grad = (
                    (clip(r.features[0] + 0.15 * res) - r.label)
                    * 0.15
                    * (1 - res * res)
                )
                for h, z in enumerate(hidden):
                    dh = grad * w[2048 + h]
                    w[2048 + h] -= 0.02 * (grad * z + 0.005 * w[2048 + h])
                    if z > 0:
                        for i, x in enumerate(r.features):
                            j = 64 * h + i
                            w[j] -= 0.02 * (dh * x + 0.005 * w[j])
                        b[h] -= 0.02 * dh
                b[-1] -= 0.02 * grad
    else:
        raise ValueError("unknown family")
    params = ([f(x) for x in w], [f(x) for x in b])
    return params, {
        name: {"baseline": evaluate(part, None), "candidate": evaluate(part, params)}
        for name, part in [("validation", val), ("test", test)]
    }


def evaluate(rows, params):
    hits = pairs = 0
    gains = []
    for group in groups(rows):
        scores = [
            clip(
                r.features[0] + (0.15 * forward(params, r.features)[0] if params else 0)
            )
            for r in group
        ]
        for i, j in combinations(range(len(group)), 2):
            diff = group[i].label - group[j].label
            if abs(f(diff)) >= f(0.15):
                hits += diff * (scores[i] - scores[j]) > 0
                pairs += 1

        def dcg(values, group=group):
            return sum(
                group[i].label / log2(rank + 2)
                for rank, i in enumerate(
                    sorted(range(len(group)), key=lambda i: -values[i])[:10]
                )
            )

        ideal = dcg([r.label for r in group])
        if ideal > 1e-8:
            gains.append(dcg(scores) / ideal)
    return {
        "pairwise": hits / pairs if pairs else 0.5,
        "ndcg10": sum(gains) / max(1, len(gains)),
    }
