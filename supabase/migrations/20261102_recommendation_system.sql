-- Supabase SQL Migration: Recommendation System Infrastructure
-- Tables for persisted user interactions, taste profiles, feedback, and recommendation history.
-- Secured with Row Level Security (RLS) linked to auth.users.

-- 1. User Interaction Events Table
create table if not exists public.user_interactions (
    id uuid primary key default gen_random_uuid(),
    user_id uuid references auth.users(id) on delete cascade not null,
    anime_id text not null,
    interaction_type text not null,
    signal_type text not null,
    value double precision,
    context jsonb default '{}'::jsonb not null,
    version int default 1 not null,
    created_at timestamptz default timezone('utc'::text, now()) not null
);

create index if not exists idx_user_interactions_user_created
    on public.user_interactions(user_id, created_at desc);

create index if not exists idx_user_interactions_anime
    on public.user_interactions(anime_id);

alter table public.user_interactions enable row level security;

create policy "Users can view their own interactions"
    on public.user_interactions for select
    using (auth.uid() = user_id);

create policy "Users can insert their own interactions"
    on public.user_interactions for insert
    with check (auth.uid() = user_id);

create policy "Users can delete their own interactions"
    on public.user_interactions for delete
    using (auth.uid() = user_id);

-- 2. User Taste Profiles Table
create table if not exists public.user_taste_profiles (
    user_id uuid references auth.users(id) on delete cascade primary key,
    genres jsonb default '{}'::jsonb not null,
    tags jsonb default '{}'::jsonb not null,
    themes jsonb default '{}'::jsonb not null,
    narrative jsonb default '{}'::jsonb not null,
    formats jsonb default '{}'::jsonb not null,
    studios jsonb default '{}'::jsonb not null,
    explicit_dislikes text[] default '{}'::text[] not null,
    completed_anime_ids text[] default '{}'::text[] not null,
    already_watched_ids text[] default '{}'::text[] not null,
    dismissed_anime_ids text[] default '{}'::text[] not null,
    franchise_affinity jsonb default '{}'::jsonb not null,
    total_interactions int default 0 not null,
    version text default '1.0.0' not null,
    last_rebuilt_at timestamptz default timezone('utc'::text, now()) not null,
    updated_at timestamptz default timezone('utc'::text, now()) not null
);

alter table public.user_taste_profiles enable row level security;

create policy "Users can view their own taste profile"
    on public.user_taste_profiles for select
    using (auth.uid() = user_id);

create policy "Users can insert their own taste profile"
    on public.user_taste_profiles for insert
    with check (auth.uid() = user_id);

create policy "Users can update their own taste profile"
    on public.user_taste_profiles for update
    using (auth.uid() = user_id);

create policy "Users can delete their own taste profile"
    on public.user_taste_profiles for delete
    using (auth.uid() = user_id);

-- 3. User Recommendation Feedback Table
create table if not exists public.user_recommendation_feedback (
    id uuid primary key default gen_random_uuid(),
    user_id uuid references auth.users(id) on delete cascade not null,
    anime_id text not null,
    feedback_type text not null,
    context jsonb default '{}'::jsonb not null,
    created_at timestamptz default timezone('utc'::text, now()) not null
);

create index if not exists idx_recommendation_feedback_user
    on public.user_recommendation_feedback(user_id, created_at desc);

alter table public.user_recommendation_feedback enable row level security;

create policy "Users can view their own recommendation feedback"
    on public.user_recommendation_feedback for select
    using (auth.uid() = user_id);

create policy "Users can submit their own recommendation feedback"
    on public.user_recommendation_feedback for insert
    with check (auth.uid() = user_id);

create policy "Users can delete their own recommendation feedback"
    on public.user_recommendation_feedback for delete
    using (auth.uid() = user_id);
