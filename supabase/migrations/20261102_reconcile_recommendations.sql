-- Yakusoku Milestone 18B: Supabase Recommendation Schema Reconciliation
-- Reconciles canonical recommendation tables (interaction_events, taste_profiles,
-- recommendation_history, recommendation_items) with backend persistence requirements.

-- 1. Extend event_type constraint on interaction_events to accept search_select and raw event types
ALTER TABLE public.interaction_events
    DROP CONSTRAINT IF EXISTS interaction_events_event_type_check;

ALTER TABLE public.interaction_events
    ADD CONSTRAINT interaction_events_event_type_check
    CHECK (event_type = ANY (ARRAY[
        'favorite_added'::text, 'favorite_removed'::text, 'rating_submitted'::text,
        'watchlist_added'::text, 'watch_started'::text, 'anime_completed'::text,
        'anime_dropped'::text, 'recommendation_dismissed'::text,
        'recommendation_more_like_this'::text, 'recommendation_not_my_type'::text,
        'recommendation_already_watched'::text, 'preference_updated'::text,
        'search_select'::text, 'feedback_not_interested'::text
    ]));

-- 2. Add missing RLS policies on taste_profiles for full user ownership lifecycle
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'taste_profiles' AND policyname = 'Users can insert own taste profile'
    ) THEN
        CREATE POLICY "Users can insert own taste profile"
            ON public.taste_profiles FOR INSERT
            WITH CHECK (auth.uid() = user_id);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'taste_profiles' AND policyname = 'Users can update own taste profile'
    ) THEN
        CREATE POLICY "Users can update own taste profile"
            ON public.taste_profiles FOR UPDATE
            USING (auth.uid() = user_id);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'taste_profiles' AND policyname = 'Users can delete own taste profile'
    ) THEN
        CREATE POLICY "Users can delete own taste profile"
            ON public.taste_profiles FOR DELETE
            USING (auth.uid() = user_id);
    END IF;
END $$;

-- 3. Add missing RLS policies on recommendation_history
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'recommendation_history' AND policyname = 'Users can insert own recommendation history'
    ) THEN
        CREATE POLICY "Users can insert own recommendation history"
            ON public.recommendation_history FOR INSERT
            WITH CHECK (auth.uid() = user_id);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'recommendation_history' AND policyname = 'Users can delete own recommendation history'
    ) THEN
        CREATE POLICY "Users can delete own recommendation history"
            ON public.recommendation_history FOR DELETE
            USING (auth.uid() = user_id);
    END IF;
END $$;

-- 4. Add missing RLS policies on recommendation_items
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'recommendation_items' AND policyname = 'Users can insert own recommendation items'
    ) THEN
        CREATE POLICY "Users can insert own recommendation items"
            ON public.recommendation_items FOR INSERT
            WITH CHECK (EXISTS (
                SELECT 1 FROM public.recommendation_history h
                WHERE h.id = recommendation_items.recommendation_id AND h.user_id = auth.uid()
            ));
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'recommendation_items' AND policyname = 'Users can delete own recommendation items'
    ) THEN
        CREATE POLICY "Users can delete own recommendation items"
            ON public.recommendation_items FOR DELETE
            USING (EXISTS (
                SELECT 1 FROM public.recommendation_history h
                WHERE h.id = recommendation_items.recommendation_id AND h.user_id = auth.uid()
            ));
    END IF;
END $$;

-- 5. Safe cleanup of redundant/overlapping table drafts if present
DROP TABLE IF EXISTS public.user_interactions CASCADE;
DROP TABLE IF EXISTS public.user_taste_profiles CASCADE;
DROP TABLE IF EXISTS public.user_recommendation_feedback CASCADE;
