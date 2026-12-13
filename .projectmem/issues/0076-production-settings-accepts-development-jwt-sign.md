# #0076 Production Settings accepts development JWT signing default when JWT_SECRET_KEY is omitted

- 2026-12-13T16:21:44Z `issue`: Production Settings accepts development JWT signing default when JWT_SECRET_KEY is omitted
- 2026-12-13T16:23:18Z `attempt`: Reject the development default in production and hide Pydantic validation inputs. test_security.py passed. (worked)
- 2026-12-13T16:23:27Z `fix`: Production missing-key regression passes with 9/9 security tests. No deployed configuration changed.
