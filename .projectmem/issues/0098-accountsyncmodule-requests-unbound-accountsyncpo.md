# #0098 AccountSyncModule requests unbound AccountSyncPolicy when opening Firebase AccountJournalSection

- 2026-12-17T13:06:28Z `issue`: AccountSyncModule requests unbound AccountSyncPolicy when opening Firebase AccountJournalSection
- 2026-12-17T13:11:20Z `attempt`: Reproduced InjektionException for AccountSyncPolicy via production journal DI and restored Firebase route in AccountRouteTest (2/2 failed before repair). (partial)
- 2026-12-17T13:12:52Z `attempt`: Resolved registered FirebaseAccountSyncPolicy explicitly. AccountRouteTest 4/4 passed including both You entries. (worked)
- 2026-12-17T13:12:55Z `fix`: AccountSyncModule injects the registered Firebase policy into AccountSyncCoordinator. Four route and DI checks pass after two reproduced failures.
