"""Research envelope only. Never a loadable Android artifact."""

import hashlib
import json
import math

from contracts import f
from features import SCHEMA_HASH


def metadata(kind):
    if kind not in ("linear", "mlp"):
        raise ValueError("architecture")
    return {
        "version": 1,
        "model": "research-" + kind + "-v1",
        "architecture": kind,
        "schema": 1,
        "schemaHash": SCHEMA_HASH,
        "algorithm": "tasterank-ml-v1",
        "layers": [64, 1] if kind == "linear" else [64, 32, 1],
        "scope": "single-medium",
        "numeric": "binary32",
        "requires": "ytie-python-v1",
        "provenance": "synthetic",
        "validation": "mechanics-only",
    }


def encode(x):
    return json.dumps(x, sort_keys=True, separators=(",", ":"), allow_nan=False)


def export(kind, params):
    payload = dict(metadata(kind), weights=params[0], biases=params[1])
    raw = encode(
        dict(payload, checksum=hashlib.sha256(encode(payload).encode()).hexdigest())
    )
    load(raw)
    return raw


def load(raw):
    if not isinstance(raw, str) or len(raw) > 131072:
        raise ValueError("size")
    try:
        data = json.loads(raw)
        if encode(data) != raw:
            raise ValueError("noncanonical")
        checksum = data.pop("checksum")
        if checksum != hashlib.sha256(encode(data).encode()).hexdigest():
            raise ValueError("checksum")
        w, b = data.pop("weights"), data.pop("biases")
        kind = data["architecture"]
        if encode(data) != encode(metadata(kind)):
            raise ValueError("metadata")
        if (
            type(w) != list
            or type(b) != list
            or (len(w), len(b)) != ((64, 1) if kind == "linear" else (2080, 33))
        ):
            raise ValueError("shape")
        if any(type(x) != float or not math.isfinite(x) or f(x) != x for x in w + b):
            raise ValueError("numeric")
        return w, b
    except (
        AttributeError,
        TypeError,
        KeyError,
        OverflowError,
        RecursionError,
    ) as error:
        raise ValueError("invalid artifact") from error
