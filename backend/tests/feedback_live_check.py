"""Explicitly invoked live verification; credentials stay in caller memory, never logs."""
import hashlib
import json
import time
import uuid
from pathlib import Path

import asyncpg
import httpx


async def verify(credentials, config, database_url):
    base = config["SUPABASE_URL"].rstrip("/")
    key = config.get("SUPABASE_ANON_KEY") or config["SUPABSE_ANON_KEY"]
    async with httpx.AsyncClient(timeout=30) as http:
        response = await http.post(base + "/auth/v1/token?grant_type=password", headers={"apikey": key}, json=credentials)
        if response.status_code != 200:
            return {"authenticated": False, "http_status": response.status_code}
        session = response.json()
        owner = uuid.UUID(session["user"]["id"])
        headers = {"apikey": key, "Authorization": "Bearer " + session["access_token"]}
        db = await asyncpg.connect(database_url, statement_cache_size=0)
        device = str(uuid.uuid4())
        original = None
        touched = []
        try:
            async with db.transaction():
                await db.execute((Path(__file__).resolve().parents[2] / "supabase/migrations/20261113_feedback_taste_sync.sql").read_text())
            report = {"authenticated": True, "migration_applied": True}
            revision = int(time.time() * 1000) + 1
            anime = {"anime_key": "anilist:163142", "anilist_id": 163142, "features": {"genres": ["fantasy"]}}
            source = "1571236147208399860"
            catalog = "/__yakusoku_verification__/" + str(uuid.uuid4())
            episode = {**anime, "provider_id": int(source), "catalog_entry": catalog, "episode_entry": "episode/1",
                       "episode_key": "provider:" + source + ":" + hashlib.sha256((source + "\n" + catalog + "\nepisode/1").encode()).hexdigest()}
            anime_key = "anime|" + anime["anime_key"]
            episode_key = "episode|" + episode["anime_key"] + "|" + episode["episode_key"]
            original = await db.fetchrow("select target,reaction,version from public.content_feedback where user_id=$1 and target_key=$2", owner, anime_key)

            async def rpc(changes=()):
                response = await http.post(base + "/rest/v1/rpc/sync_content_feedback", headers=headers,
                                           json={"p_device_id": device, "p_changes": list(changes), "p_snapshot": None})
                if response.status_code != 200:
                    raise RuntimeError("Feedback RPC HTTP " + str(response.status_code))
                return response.json()

            async def change(target, target_key, reaction):
                nonlocal revision
                current = await db.fetchval("select version from public.content_feedback where user_id=$1 and target_key=$2", owner, target_key)
                revision = max(revision, current or 0) + 1
                record = {"target": target, "target_key": target_key, "reaction": reaction, "version": revision, "device_id": device}
                touched.append((target_key, target))
                await rpc([record])
                actual = await db.fetchval("select reaction from public.content_feedback where user_id=$1 and target_key=$2", owner, target_key)
                assert actual == reaction
                return record

            like = await change(anime, anime_key, "LIKE")
            report["anime_like_remote_row"] = True
            profile = json.loads(await db.fetchval("select feature_scores::text from public.taste_profiles where user_id=$1", owner))
            assert profile["feedback"]["genres"]["fantasy"] > 0
            report["derived_taste_profile"] = True
            await change(episode, episode_key, "DISLIKE")
            report["scoped_episode_dislike_remote_row"] = True
            await change(anime, anime_key, "NEUTRAL")
            await rpc([like])
            assert await db.fetchval("select reaction from public.content_feedback where user_id=$1 and target_key=$2", owner, anime_key) == "NEUTRAL"
            report["neutral_and_stale_retry"] = True
            # A new HTTP client/session restores persisted server state, independent of the first response.
            async with httpx.AsyncClient(timeout=30) as restored:
                response = await restored.post(base + "/rest/v1/rpc/sync_content_feedback", headers=headers,
                                               json={"p_device_id": str(uuid.uuid4()), "p_changes": [], "p_snapshot": None})
                assert response.status_code == 200
                records = {record["target_key"]: record for record in response.json()["records"]}
                assert records[anime_key]["reaction"] == "NEUTRAL" and records[episode_key]["reaction"] == "DISLIKE"
            report["fresh_client_restoration"] = True
            blocked = await http.post(base + "/rest/v1/content_feedback", headers=headers, json={
                "user_id": str(uuid.uuid4()), "target_key": anime_key, "target": anime,
                "reaction": "LIKE", "version": revision, "device_id": device})
            assert blocked.status_code in (401, 403)
            anonymous = await http.post(base + "/rest/v1/rpc/sync_content_feedback", headers={"apikey": key, "Authorization": "Bearer " + key},
                                        json={"p_device_id": device, "p_changes": []})
            assert anonymous.status_code in (401, 403)
            report["cross_account_direct_write_and_anonymous_rpc_blocked"] = True
        finally:
            # Restore only our test rows. A concurrent action from another device takes precedence.
            try:
                if touched:
                    for target_key, target in dict(touched).items():
                        current = await db.fetchrow("select device_id from public.content_feedback where user_id=$1 and target_key=$2", owner, target_key)
                        if current and str(current["device_id"]) == device:
                            prior = original if target_key == anime_key else None
                            restored_target = json.loads(prior["target"]) if prior else target
                            await change(restored_target, target_key, prior["reaction"] if prior else "NEUTRAL")
                            if prior is None:
                                await db.execute("delete from public.content_feedback where user_id=$1 and target_key=$2 and device_id=$3", owner, target_key, uuid.UUID(device))
                    report["prior_reaction_state_restored"] = True
            finally:
                await db.close()
        return report
