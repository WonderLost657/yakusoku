-- Account-owned reaction state and atomic, idempotent taste-profile synchronization.
create table if not exists public.content_feedback (
    user_id uuid not null references auth.users(id) on delete cascade,
    target_key text not null check (length(target_key) between 1 and 512),
    target jsonb not null,
    reaction text not null check (reaction in ('LIKE','DISLIKE','NEUTRAL')),
    version bigint not null check (version between 0 and 9007199254740991),
    device_id uuid not null,
    updated_at timestamptz not null default now(),
    primary key (user_id,target_key)
);
alter table public.content_feedback enable row level security;
create table if not exists public.taste_profiles (
    user_id uuid primary key references auth.users(id) on delete cascade,
    profile_version integer not null default 1,
    algorithm_version text not null default '1.0.0',
    feature_scores jsonb not null default '{}',
    explicit_preferences jsonb not null default '{}',
    last_calculated_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);
alter table public.taste_profiles enable row level security;
do $$
begin
    if not exists (select 1 from pg_policies where schemaname='public' and tablename='content_feedback' and policyname='Feedback owner select') then
        create policy "Feedback owner select" on public.content_feedback for select to authenticated using (auth.uid()=user_id);
        create policy "Feedback owner insert" on public.content_feedback for insert to authenticated with check (auth.uid()=user_id);
        create policy "Feedback owner update" on public.content_feedback for update to authenticated using (auth.uid()=user_id) with check (auth.uid()=user_id);
    end if;
    if not exists (select 1 from pg_policies where schemaname='public' and tablename='taste_profiles' and policyname='Taste profile owner insert') then
        create policy "Taste profile owner insert" on public.taste_profiles for insert to authenticated with check (auth.uid()=user_id);
        create policy "Taste profile owner update" on public.taste_profiles for update to authenticated using (auth.uid()=user_id) with check (auth.uid()=user_id);
        create policy "Taste profile owner select" on public.taste_profiles for select to authenticated using (auth.uid()=user_id);
    end if;
end $$;
revoke all on public.content_feedback from anon,authenticated;
grant select on public.content_feedback to authenticated;
grant select,insert,update on public.taste_profiles to authenticated;

create or replace function public.sync_content_feedback(p_device_id uuid, p_changes jsonb default '[]', p_snapshot jsonb default null)
returns jsonb language plpgsql security definer set search_path = ''
as $$
declare
    owner_id uuid := auth.uid();
    change jsonb; subject jsonb; expected_anime text; expected_episode text; expected_target text;
    source_id text; catalog text; episode text; pair record;
    old_features jsonb; old_preferences jsonb; models jsonb; feedback_features jsonb;
    affected integer; changed boolean := false;
begin
    if owner_id is null then raise exception 'Authentication required' using errcode='28000'; end if;
    if p_device_id is null or jsonb_typeof(p_changes) is distinct from 'array' or jsonb_array_length(p_changes)>200 then
        raise exception 'Invalid feedback batch' using errcode='22023';
    end if;
    perform pg_advisory_xact_lock(hashtextextended(owner_id::text,3030));
    for change in select value from jsonb_array_elements(p_changes) loop
        subject := change->'target';
        source_id := subject->>'provider_id'; catalog := subject->>'catalog_entry'; episode := subject->>'episode_entry';
        if jsonb_typeof(subject) is distinct from 'object' or (change->>'device_id')::uuid is distinct from p_device_id or
            coalesce(change->>'reaction','') not in ('LIKE','DISLIKE','NEUTRAL') or
            coalesce((change->>'version')::bigint,-1) not between 0 and 9007199254740991 then
            raise exception 'Invalid feedback revision' using errcode='22023';
        end if;
        if coalesce((subject->>'anilist_id')::integer,0)>0 then
            expected_anime := 'anilist:'||(subject->>'anilist_id');
        elsif source_id is not null and coalesce(catalog,'')<>'' then
            perform source_id::bigint;
            expected_anime := 'provider:'||source_id||':'||encode(sha256(convert_to(source_id||E'\n'||catalog,'UTF8')),'hex');
        else raise exception 'Missing anime identity' using errcode='22023'; end if;
        expected_episode := null;
        if episode is not null or subject->>'episode_key' is not null then
            if source_id is null or coalesce(catalog,'')='' or coalesce(episode,'')='' then
                raise exception 'Missing provider episode scope' using errcode='22023';
            end if;
            perform source_id::bigint;
            expected_episode := 'provider:'||source_id||':'||encode(sha256(convert_to(source_id||E'\n'||catalog||E'\n'||episode,'UTF8')),'hex');
        end if;
        expected_target := case when expected_episode is null then 'anime|'||expected_anime else 'episode|'||expected_anime||'|'||expected_episode end;
        if subject->>'anime_key' is distinct from expected_anime or subject->>'episode_key' is distinct from expected_episode or
            change->>'target_key' is distinct from expected_target or length(coalesce(catalog,''))>4096 or length(coalesce(episode,''))>4096 then
            raise exception 'Feedback identity mismatch' using errcode='22023';
        end if;
        if jsonb_typeof(subject->'features') is distinct from 'object' then raise exception 'Invalid features' using errcode='22023'; end if;
        for pair in select key,value from jsonb_each(subject->'features') loop
            if pair.key not in ('genres','tags','themes','formats','studios') or jsonb_typeof(pair.value)<>'array' or jsonb_array_length(pair.value)>50 then
                raise exception 'Invalid feature dimension' using errcode='22023';
            end if;
            if exists (select 1 from jsonb_array_elements(pair.value) f where jsonb_typeof(f)<>'string' or length(f#>>'{}')>120) then
                raise exception 'Invalid feature label' using errcode='22023';
            end if;
        end loop;
        insert into public.content_feedback(user_id,target_key,target,reaction,version,device_id)
        values(owner_id,expected_target,subject,change->>'reaction',(change->>'version')::bigint,p_device_id)
        on conflict(user_id,target_key) do update set target=excluded.target,reaction=excluded.reaction,
            version=excluded.version,device_id=excluded.device_id,updated_at=now()
        where (excluded.version,excluded.device_id)>(content_feedback.version,content_feedback.device_id);
        get diagnostics affected = row_count;
        changed := changed or affected>0;
    end loop;
    -- Existing ORM-created profiles may have client-side defaults only.
    insert into public.taste_profiles(
        user_id, profile_version, algorithm_version, feature_scores, explicit_preferences, last_calculated_at, updated_at
    ) values(owner_id, 1, 'local-feedback-1', '{}', '{}', now(), now())
    on conflict(user_id) do nothing;
    select feature_scores,explicit_preferences into old_features,old_preferences from public.taste_profiles where user_id=owner_id for update;
    models := coalesce(old_features->'local_models','{}'::jsonb);
    if p_snapshot is not null and p_snapshot<>'null'::jsonb then
        if jsonb_typeof(p_snapshot)<>'object' or coalesce((p_snapshot->>'version')::bigint,-1) not between 0 and 9007199254740991 or
            jsonb_typeof(p_snapshot->'positiveGenres') is distinct from 'object' or jsonb_typeof(p_snapshot->'negativeGenres') is distinct from 'object' or jsonb_typeof(p_snapshot->'formats') is distinct from 'object' then
            raise exception 'Invalid taste snapshot' using errcode='22023';
        end if;
        for pair in select key,value from jsonb_each(p_snapshot->'positiveGenres') union all
            select key,value from jsonb_each(p_snapshot->'negativeGenres') union all
            select key,value from jsonb_each(p_snapshot->'formats') loop
            if length(pair.key)>120 or jsonb_typeof(pair.value)<>'number' or (pair.value::text)::numeric not between 0 and 100000 then
                raise exception 'Invalid taste weight' using errcode='22023';
            end if;
        end loop;
        if pg_column_size(p_snapshot)>65536 then raise exception 'Taste snapshot too large' using errcode='22023'; end if;
        if (p_snapshot->>'version')::bigint > coalesce((models->p_device_id::text->>'version')::bigint,-1) then
            models := models||jsonb_build_object(p_device_id::text,p_snapshot);
            changed := true;
        end if;
    end if;
    if changed then
        with signals as (
            select target->>'anime_key' anime_key, d.key dimension, label,
                sum(case when target->>'episode_key' is null then case reaction when 'LIKE' then 5.0 when 'DISLIKE' then -5.0 else 0 end else 0 end) anime_weight,
                sum(case when target->>'episode_key' is not null and reaction='LIKE' then 0.35 else 0 end) episode_positive,
                sum(case when target->>'episode_key' is not null and reaction='DISLIKE' then 0.20 else 0 end) episode_negative
            from public.content_feedback, lateral jsonb_each(target->'features') d,
                lateral (select distinct value label from jsonb_array_elements_text(d.value)) labels
            where user_id=owner_id and reaction<>'NEUTRAL'
            group by target->>'anime_key',d.key,label
        ), dimensions as (
            select dimension,label,sum(anime_weight+least(1.5,episode_positive)-least(1.0,episode_negative)) weight
            from signals group by dimension,label
        ), grouped as (
            select dimension,jsonb_object_agg(label,weight) labels from dimensions group by dimension
        ) select coalesce(jsonb_object_agg(dimension,labels),'{}'::jsonb) into feedback_features from grouped;
        update public.taste_profiles set
            feature_scores=coalesce(old_features,'{}')||jsonb_build_object('feedback',feedback_features,'local_models',models),
            explicit_preferences=coalesce(old_preferences,'{}')||jsonb_build_object('feedback_dislikes',coalesce((
                select jsonb_agg(target->>'anime_key') from public.content_feedback where user_id=owner_id and reaction='DISLIKE' and target->>'episode_key' is null
            ),'[]'::jsonb)),
            profile_version=profile_version+1,last_calculated_at=now(),updated_at=now()
        where user_id=owner_id;
    end if;
    return jsonb_build_object('records',coalesce((select jsonb_agg(jsonb_build_object(
        'target_key',target_key,'target',target,'reaction',reaction,'version',version,'device_id',device_id))
        from public.content_feedback where user_id=owner_id),'[]'::jsonb),'models',models);
end $$;
revoke all on function public.sync_content_feedback(uuid,jsonb,jsonb) from public,anon;
grant execute on function public.sync_content_feedback(uuid,jsonb,jsonb) to authenticated;

notify pgrst, 'reload schema';
