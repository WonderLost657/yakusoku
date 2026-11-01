-- Yakusoku Milestone 18C: Multi-Device Synchronization Engine Migration
-- Adds versioning, tombstone flags, and idempotency tracking to canonical sync tables.

ALTER TABLE public.anime_library
    ADD COLUMN IF NOT EXISTS version bigint NOT NULL DEFAULT 1,
    ADD COLUMN IF NOT EXISTS is_deleted boolean NOT NULL DEFAULT false;

ALTER TABLE public.watch_progress
    ADD COLUMN IF NOT EXISTS version bigint NOT NULL DEFAULT 1,
    ADD COLUMN IF NOT EXISTS is_deleted boolean NOT NULL DEFAULT false;

ALTER TABLE public.user_preferences
    ADD COLUMN IF NOT EXISTS version bigint NOT NULL DEFAULT 1;

ALTER TABLE public.sync_state
    ADD COLUMN IF NOT EXISTS device_name text NULL,
    ADD COLUMN IF NOT EXISTS last_sync_id uuid NULL;

CREATE INDEX IF NOT EXISTS idx_anime_library_user_version ON public.anime_library(user_id, version);
CREATE INDEX IF NOT EXISTS idx_watch_progress_user_version ON public.watch_progress(user_id, version);
CREATE INDEX IF NOT EXISTS idx_sync_state_user ON public.sync_state(user_id);
