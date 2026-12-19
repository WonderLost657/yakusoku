"""Isolate validation and response conversion on synthetic journal data."""
from statistics import median
from timeit import repeat
from benchmark_account_sync import encode_batch
from app.api.v1.account_sync import Push, ack, fingerprint
from fastapi.encoders import jsonable_encoder
from starlette.responses import JSONResponse


def profile():
    data = encode_batch(200, 0, 200)
    items = Push.model_validate_json(data).mutations
    acks = dict(schemaVersion=1, acknowledgements=[
        ack(item.operationId, i, "applied") for i, item in enumerate(items, 1)])
    page = dict(changes=[dict(entity=m.entity, key=m.key, scope=m.scope,
                              generation=0, scopeGeneration=0, revision=i,
                              intent=m.intent, payload=m.payload)
                         for i, m in enumerate(items, 1)], schemaVersion=1,
                nextRevision=200, hasMore=True)
    print("validate", median(repeat(lambda: Push.model_validate_json(data), number=10, repeat=7))*100)
    print("digest", median(repeat(lambda: [fingerprint({"kind": "push", **m.model_dump()})
                                          for m in items], number=10, repeat=7))*100)
    for response in (acks, page):
        assert JSONResponse(jsonable_encoder(response)).body == JSONResponse(response).body
        for encode in (lambda: JSONResponse(jsonable_encoder(response)), lambda: JSONResponse(response)):
            print(len(response), median(repeat(encode, number=10, repeat=7))*100)


if __name__ == "__main__":
    profile()
