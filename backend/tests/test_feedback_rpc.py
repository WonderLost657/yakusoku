"""Opt-in PostgreSQL contract tests. Every schema/data change is rolled back."""
import hashlib
import json
import os
from pathlib import Path
import unittest
import uuid

import asyncpg


@unittest.skipUnless(os.getenv("FEEDBACK_TEST_DATABASE_URL"), "PostgreSQL test connection unavailable")
class FeedbackRpcTest(unittest.IsolatedAsyncioTestCase):
    async def asyncSetUp(self):
        self.db = await asyncpg.connect(os.environ["FEEDBACK_TEST_DATABASE_URL"], statement_cache_size=0)
        self.transaction = self.db.transaction()
        await self.transaction.start()
        self.addAsyncCleanup(self.db.close)
        async def rollback():
            await self.transaction.rollback()
        self.addAsyncCleanup(rollback)
        migration = Path(__file__).resolve().parents[2] / "supabase/migrations/20261113_feedback_taste_sync.sql"
        await self.db.execute(migration.read_text())
        self.owner, self.other, self.device = uuid.uuid4(), uuid.uuid4(), uuid.uuid4()
        for owner in (self.owner, self.other):
            await self.db.execute("insert into auth.users(id) values($1)", owner)
        await self.db.execute("set local role authenticated")
        await self.identity(self.owner)

    async def identity(self, owner):
        await self.db.execute("select set_config('request.jwt.claim.sub',$1,true)", str(owner) if owner else "")
        await self.db.execute("select set_config('request.jwt.claims',$1,true)", json.dumps({"sub": str(owner)}) if owner else '{}')

    def record(self, reaction="LIKE", version=1, episode=None):
        target = {"anime_key": "anilist:154274", "anilist_id": 154274,
                  "features": {"genres": ["fantasy"]}}
        if episode:
            target.update(provider_id=17, catalog_entry="/catalog/a", episode_entry=episode,
                          episode_key="provider:17:" + hashlib.sha256(f"17\n/catalog/a\n{episode}".encode()).hexdigest())
        key = "anime|" + target["anime_key"] if not episode else f"episode|{target['anime_key']}|{target['episode_key']}"
        return {"target_key": key, "target": target, "reaction": reaction, "version": version, "device_id": str(self.device)}

    async def sync(self, records=(), snapshot=None):
        return json.loads(await self.db.fetchval("select public.sync_content_feedback($1,$2::jsonb,$3::jsonb)",
                                                self.device, json.dumps(records), json.dumps(snapshot)))

    async def test_anime_like_is_persisted_with_derived_profile(self):
        response = await self.sync([self.record()])
        self.assertEqual(response["records"][0]["reaction"], "LIKE")
        self.assertEqual(await self.db.fetchval("select feature_scores->'feedback'->'genres'->>'fantasy' from public.taste_profiles where user_id=$1", self.owner), "5.0")

    async def test_episode_dislike_does_not_dislike_anime(self):
        response = await self.sync([self.record("DISLIKE", episode="/episode/1")])
        self.assertEqual(len(response["records"]), 1)
        self.assertEqual(await self.db.fetchval("select explicit_preferences->>'feedback_dislikes' from public.taste_profiles where user_id=$1", self.owner), "[]")

    async def test_neutral_tombstone_survives_stale_retry_and_pull(self):
        await self.sync([self.record()])
        await self.sync([self.record("NEUTRAL", 2)])
        await self.sync([self.record()])
        self.assertEqual((await self.sync())["records"][0]["reaction"], "NEUTRAL")

    async def test_repeated_write_is_idempotent(self):
        await self.sync([self.record()])
        version = await self.db.fetchval("select profile_version from public.taste_profiles where user_id=$1", self.owner)
        await self.sync([self.record()])
        self.assertEqual(await self.db.fetchval("select profile_version from public.taste_profiles where user_id=$1", self.owner), version)

    async def test_owner_isolation_for_pull_and_rls_read(self):
        await self.sync([self.record()])
        await self.identity(self.other)
        self.assertEqual((await self.sync())["records"], [])
        self.assertEqual(await self.db.fetchval("select count(*) from public.content_feedback"), 0)
        self.assertEqual(await self.db.fetchval("select count(*) from public.taste_profiles where user_id=$1", self.owner), 0)

    async def test_invalid_episode_scope_is_rejected(self):
        record = self.record(episode="/episode/1")
        record["target"]["catalog_entry"] = "/other-franchise"
        with self.assertRaises(asyncpg.PostgresError):
            async with self.db.transaction():
                await self.sync([record])

    async def test_no_authenticated_identity_is_rejected(self):
        await self.identity(None)
        with self.assertRaises(asyncpg.PostgresError):
            async with self.db.transaction():
                await self.sync([self.record()])

    async def test_per_device_models_keep_newer_version(self):
        snapshot = {"version": 4, "positiveGenres": {"fantasy": 2.0}, "negativeGenres": {}, "formats": {}}
        await self.sync(snapshot=snapshot)
        snapshot["version"] = 3
        snapshot["positiveGenres"] = {}
        self.assertEqual((await self.sync(snapshot=snapshot))["models"][str(self.device)]["version"], 4)

    async def test_episode_signal_is_capped(self):
        await self.sync([self.record(episode=f"/episode/{i}") for i in range(30)])
        value = await self.db.fetchval("select feature_scores->'feedback'->'genres'->>'fantasy' from public.taste_profiles where user_id=$1", self.owner)
        self.assertEqual(float(value), 1.5)

    async def test_cross_account_write_is_not_granted(self):
        with self.assertRaises(asyncpg.PostgresError):
            async with self.db.transaction():
                await self.db.execute("update public.content_feedback set user_id=$1", self.other)
