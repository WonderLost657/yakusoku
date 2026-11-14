-- Reuse profiles and its server-enforced unique username; no Android/local database migration.
-- Avatar objects are private and may only be accessed within the authenticated owner's folder.
insert into storage.buckets(id, name, public, file_size_limit, allowed_mime_types)
values ('yakusoku-avatars', 'yakusoku-avatars', false, 1048576, array['image/jpeg'])
on conflict (id) do update set public = false, file_size_limit = 1048576, allowed_mime_types = array['image/jpeg'];

drop policy if exists "Yakusoku avatar owner read" on storage.objects;
create policy "Yakusoku avatar owner read" on storage.objects for select to authenticated
using (bucket_id = 'yakusoku-avatars' and (storage.foldername(name))[1] = (select auth.uid())::text);
drop policy if exists "Yakusoku avatar owner insert" on storage.objects;
create policy "Yakusoku avatar owner insert" on storage.objects for insert to authenticated
with check (bucket_id = 'yakusoku-avatars' and (storage.foldername(name))[1] = (select auth.uid())::text and storage.extension(name) = 'jpg');
drop policy if exists "Yakusoku avatar owner delete" on storage.objects;
create policy "Yakusoku avatar owner delete" on storage.objects for delete to authenticated
using (bucket_id = 'yakusoku-avatars' and (storage.foldername(name))[1] = (select auth.uid())::text);
-- Immutable object names: replacement uploads a new object, updates the profile, then removes the old object.

-- A restrictive boundary prevents unrelated permissive policies from exposing this private bucket.
-- Other buckets retain their existing authorization behavior.
drop policy if exists "Yakusoku avatar ownership boundary" on storage.objects;
create policy "Yakusoku avatar ownership boundary" on storage.objects as restrictive for all to public
using (bucket_id <> 'yakusoku-avatars' or ((select auth.uid()) is not null and (storage.foldername(name))[1] = (select auth.uid())::text))
with check (bucket_id <> 'yakusoku-avatars' or ((select auth.uid()) is not null and (storage.foldername(name))[1] = (select auth.uid())::text));
