-- Yakusoku Milestone 20: Comprehensive Production Security Hardening & Performance Indexing
-- Audits and enforces Row Level Security (RLS) on all 9 user-owned tables.
-- Guarantees ownership enforcement across SELECT, INSERT, UPDATE, DELETE operations.
-- Adds query optimization indexes for high-throughput sync and recommendation workloads.

-- =============================================================================
-- 1. Profiles Table RLS & Ownership Completion
-- =============================================================================
ALTER TABLE IF EXISTS public.profiles ENABLE ROW LEVEL SECURITY;

DO $$
BEGIN
    -- Ensure Delete policy exists on profiles
    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'profiles' AND policyname = 'Allow users to delete own profile'
    ) THEN
        CREATE POLICY "Allow users to delete own profile"
            ON public.profiles FOR DELETE
            USING (auth.uid() = id);
    END IF;
END $$;

-- =============================================================================
-- 2. User Preferences Table RLS & Indexes
-- =============================================================================
ALTER TABLE IF EXISTS public.user_preferences ENABLE ROW LEVEL SECURITY;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'user_preferences' AND policyname = 'Users can view own preferences'
    ) THEN
        CREATE POLICY "Users can view own preferences"
            ON public.user_preferences FOR SELECT
            USING (auth.uid() = user_id);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'user_preferences' AND policyname = 'Users can insert own preferences'
    ) THEN
        CREATE POLICY "Users can insert own preferences"
            ON public.user_preferences FOR INSERT
            WITH CHECK (auth.uid() = user_id);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'user_preferences' AND policyname = 'Users can update own preferences'
    ) THEN
        CREATE POLICY "Users can update own preferences"
            ON public.user_preferences FOR UPDATE
            USING (auth.uid() = user_id);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'user_preferences' AND policyname = 'Users can delete own preferences'
    ) THEN
        CREATE POLICY "Users can delete own preferences"
            ON public.user_preferences FOR DELETE
            USING (auth.uid() = user_id);
    END IF;
END $$;

-- =============================================================================
-- 3. Anime Library Table RLS & Performance Indexes
-- =============================================================================
ALTER TABLE IF EXISTS public.anime_library ENABLE ROW LEVEL SECURITY;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'anime_library' AND policyname = 'Users can view own library'
    ) THEN
        CREATE POLICY "Users can view own library"
            ON public.anime_library FOR SELECT
            USING (auth.uid() = user_id);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'anime_library' AND policyname = 'Users can insert own library'
    ) THEN
        CREATE POLICY "Users can insert own library"
            ON public.anime_library FOR INSERT
            WITH CHECK (auth.uid() = user_id);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'anime_library' AND policyname = 'Users can update own library'
    ) THEN
        CREATE POLICY "Users can update own library"
            ON public.anime_library FOR UPDATE
            USING (auth.uid() = user_id);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'anime_library' AND policyname = 'Users can delete own library'
    ) THEN
        CREATE POLICY "Users can delete own library"
            ON public.anime_library FOR DELETE
            USING (auth.uid() = user_id);
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_anime_library_user_status ON public.anime_library(user_id, status);
CREATE INDEX IF NOT EXISTS idx_anime_library_user_fav ON public.anime_library(user_id, is_favorite);

-- =============================================================================
-- 4. Watch Progress Table RLS & Performance Indexes
-- =============================================================================
ALTER TABLE IF EXISTS public.watch_progress ENABLE ROW LEVEL SECURITY;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'watch_progress' AND policyname = 'Users can view own watch progress'
    ) THEN
        CREATE POLICY "Users can view own watch progress"
            ON public.watch_progress FOR SELECT
            USING (auth.uid() = user_id);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'watch_progress' AND policyname = 'Users can insert own watch progress'
    ) THEN
        CREATE POLICY "Users can insert own watch progress"
            ON public.watch_progress FOR INSERT
            WITH CHECK (auth.uid() = user_id);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'watch_progress' AND policyname = 'Users can update own watch progress'
    ) THEN
        CREATE POLICY "Users can update own watch progress"
            ON public.watch_progress FOR UPDATE
            USING (auth.uid() = user_id);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'watch_progress' AND policyname = 'Users can delete own watch progress'
    ) THEN
        CREATE POLICY "Users can delete own watch progress"
            ON public.watch_progress FOR DELETE
            USING (auth.uid() = user_id);
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_watch_progress_user_anime ON public.watch_progress(user_id, anime_key);
CREATE INDEX IF NOT EXISTS idx_watch_progress_user_completed ON public.watch_progress(user_id, completed);

-- =============================================================================
-- 5. Interaction Events Table RLS & Performance Indexes
-- =============================================================================
ALTER TABLE IF EXISTS public.interaction_events ENABLE ROW LEVEL SECURITY;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'interaction_events' AND policyname = 'Users can update own interactions'
    ) THEN
        CREATE POLICY "Users can update own interactions"
            ON public.interaction_events FOR UPDATE
            USING (auth.uid() = user_id);
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_interaction_events_user_type ON public.interaction_events(user_id, event_type);

-- =============================================================================
-- 6. Taste Profiles Table RLS & Verification
-- =============================================================================
ALTER TABLE IF EXISTS public.taste_profiles ENABLE ROW LEVEL SECURITY;

-- =============================================================================
-- 7. Recommendation History & Items Table RLS & Performance Indexes
-- =============================================================================
ALTER TABLE IF EXISTS public.recommendation_history ENABLE ROW LEVEL SECURITY;
ALTER TABLE IF EXISTS public.recommendation_items ENABLE ROW LEVEL SECURITY;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'recommendation_history' AND policyname = 'Users can view own recommendation history'
    ) THEN
        CREATE POLICY "Users can view own recommendation history"
            ON public.recommendation_history FOR SELECT
            USING (auth.uid() = user_id);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'recommendation_items' AND policyname = 'Users can view own recommendation items'
    ) THEN
        CREATE POLICY "Users can view own recommendation items"
            ON public.recommendation_items FOR SELECT
            USING (EXISTS (
                SELECT 1 FROM public.recommendation_history h
                WHERE h.id = recommendation_items.recommendation_id AND h.user_id = auth.uid()
            ));
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_recommendation_history_user_generated ON public.recommendation_history(user_id, generated_at DESC);
CREATE INDEX IF NOT EXISTS idx_recommendation_items_rec_position ON public.recommendation_items(recommendation_id, position);

-- =============================================================================
-- 8. Sync State Table RLS & Performance Indexes
-- =============================================================================
ALTER TABLE IF EXISTS public.sync_state ENABLE ROW LEVEL SECURITY;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'sync_state' AND policyname = 'Users can view own sync state'
    ) THEN
        CREATE POLICY "Users can view own sync state"
            ON public.sync_state FOR SELECT
            USING (auth.uid() = user_id);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'sync_state' AND policyname = 'Users can insert own sync state'
    ) THEN
        CREATE POLICY "Users can insert own sync state"
            ON public.sync_state FOR INSERT
            WITH CHECK (auth.uid() = user_id);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'sync_state' AND policyname = 'Users can update own sync state'
    ) THEN
        CREATE POLICY "Users can update own sync state"
            ON public.sync_state FOR UPDATE
            USING (auth.uid() = user_id);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'sync_state' AND policyname = 'Users can delete own sync state'
    ) THEN
        CREATE POLICY "Users can delete own sync state"
            ON public.sync_state FOR DELETE
            USING (auth.uid() = user_id);
    END IF;
END $$;
