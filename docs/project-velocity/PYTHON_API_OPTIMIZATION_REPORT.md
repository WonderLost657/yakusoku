# V6D · JSON execution

The push acknowledgement and pull dictionaries contain only JSON primitives,
including validated nested payloads. Return Starlette JSONResponse through
FastAPI to avoid recursively converting the same tree first. Neither route
had a response model. Leave Pydantic input validation, error responses,
canonical sorted fingerprint bytes, erase and state unchanged.

Run tests/velocity_wire.py. Median milliseconds per 200-row call over
seven groups of ten, final isolated run. Validation took 5.504 and dump
plus digest 4.206. Generic encoding plus render versus direct render took
1.947 versus 0.235 for acknowledgements and 5.850 versus 0.636 for pull.
The script asserts byte equality. HTTP tests verify Unicode, decimal,
null and field order within the list. These are conversion microbenchmarks,
not total endpoint savings. No alternate codec or protocol.
