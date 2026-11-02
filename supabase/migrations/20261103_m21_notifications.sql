-- Milestone 21: Smart Personalized Anime Notification System
-- Notification Devices, Notification Preferences, and Notification History with RLS and Indexes

-- 1. notification_devices table
CREATE TABLE IF NOT EXISTS public.notification_devices (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    device_token TEXT NOT NULL UNIQUE,
    platform TEXT NOT NULL DEFAULT 'android',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    last_seen_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- 2. notification_preferences table
CREATE TABLE IF NOT EXISTS public.notification_preferences (
    user_id UUID PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
    episode_notifications BOOLEAN NOT NULL DEFAULT true,
    upcoming_anime_notifications BOOLEAN NOT NULL DEFAULT true,
    personalized_discovery_notifications BOOLEAN NOT NULL DEFAULT true,
    quiet_hours_start TEXT DEFAULT '22:00',
    quiet_hours_end TEXT DEFAULT '08:00',
    timezone TEXT NOT NULL DEFAULT 'UTC',
    max_notifications_per_day INTEGER NOT NULL DEFAULT 5,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- 3. notifications table (History & Queue)
CREATE TABLE IF NOT EXISTS public.notifications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    notification_type TEXT NOT NULL, -- 'new_episode', 'upcoming_anime', 'personalized_discovery'
    title TEXT NOT NULL,
    body TEXT NOT NULL,
    anime_key TEXT,
    episode_key TEXT,
    payload JSONB NOT NULL DEFAULT '{}'::jsonb,
    deduplication_key TEXT NOT NULL,
    is_read BOOLEAN NOT NULL DEFAULT false,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    delivered_at TIMESTAMPTZ,
    CONSTRAINT uq_user_dedup UNIQUE (user_id, deduplication_key)
);

-- 4. Indexes for query and scheduling performance
CREATE INDEX IF NOT EXISTS idx_notification_devices_user ON public.notification_devices(user_id);
CREATE INDEX IF NOT EXISTS idx_notification_devices_token ON public.notification_devices(device_token);
CREATE INDEX IF NOT EXISTS idx_notifications_user_created ON public.notifications(user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_notifications_user_unread ON public.notifications(user_id, is_read) WHERE is_read = false;
CREATE INDEX IF NOT EXISTS idx_notifications_dedup ON public.notifications(deduplication_key);

-- 5. Row Level Security (RLS)
ALTER TABLE public.notification_devices ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.notification_preferences ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.notifications ENABLE ROW LEVEL SECURITY;

-- notification_devices policies
DROP POLICY IF EXISTS "notification_devices_select_own" ON public.notification_devices;
CREATE POLICY "notification_devices_select_own" ON public.notification_devices
    FOR SELECT USING (auth.uid() = user_id);

DROP POLICY IF EXISTS "notification_devices_insert_own" ON public.notification_devices;
CREATE POLICY "notification_devices_insert_own" ON public.notification_devices
    FOR INSERT WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS "notification_devices_update_own" ON public.notification_devices;
CREATE POLICY "notification_devices_update_own" ON public.notification_devices
    FOR UPDATE USING (auth.uid() = user_id) WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS "notification_devices_delete_own" ON public.notification_devices;
CREATE POLICY "notification_devices_delete_own" ON public.notification_devices
    FOR DELETE USING (auth.uid() = user_id);

-- notification_preferences policies
DROP POLICY IF EXISTS "notification_preferences_select_own" ON public.notification_preferences;
CREATE POLICY "notification_preferences_select_own" ON public.notification_preferences
    FOR SELECT USING (auth.uid() = user_id);

DROP POLICY IF EXISTS "notification_preferences_insert_own" ON public.notification_preferences;
CREATE POLICY "notification_preferences_insert_own" ON public.notification_preferences
    FOR INSERT WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS "notification_preferences_update_own" ON public.notification_preferences;
CREATE POLICY "notification_preferences_update_own" ON public.notification_preferences
    FOR UPDATE USING (auth.uid() = user_id) WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS "notification_preferences_delete_own" ON public.notification_preferences;
CREATE POLICY "notification_preferences_delete_own" ON public.notification_preferences
    FOR DELETE USING (auth.uid() = user_id);

-- notifications history policies
DROP POLICY IF EXISTS "notifications_select_own" ON public.notifications;
CREATE POLICY "notifications_select_own" ON public.notifications
    FOR SELECT USING (auth.uid() = user_id);

DROP POLICY IF EXISTS "notifications_insert_own" ON public.notifications;
CREATE POLICY "notifications_insert_own" ON public.notifications
    FOR INSERT WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS "notifications_update_own" ON public.notifications;
CREATE POLICY "notifications_update_own" ON public.notifications
    FOR UPDATE USING (auth.uid() = user_id) WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS "notifications_delete_own" ON public.notifications;
CREATE POLICY "notifications_delete_own" ON public.notifications
    FOR DELETE USING (auth.uid() = user_id);
