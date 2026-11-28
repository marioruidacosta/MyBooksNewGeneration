-- Public copies of the cover photos of shared books, so the community sees them: shared-covers/<owner uuid>/<book's
-- shared id>.jpg. The photos themselves stay in the private covers bucket; a copy is made only when the book is
-- published, and removed when it is unpublished. Public read through /object/public; at most 2 MB, JPEG only, as covers.
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('shared-covers', 'shared-covers', true, 2097152, array['image/jpeg'])
on conflict (id) do update set public = true, file_size_limit = excluded.file_size_limit,
  allowed_mime_types = excluded.allowed_mime_types;

-- Only the owner writes their folder. Owners must see their own objects: the Storage API's upload, copy and delete
-- return the affected rows (nobody can list another account's folder; the public link is enough to show a cover).
create policy shared_covers_select on storage.objects for select to authenticated
  using (bucket_id = 'shared-covers' and (storage.foldername(name))[1] = (select auth.uid())::text);
create policy shared_covers_insert on storage.objects for insert to authenticated
  with check (bucket_id = 'shared-covers' and (storage.foldername(name))[1] = (select auth.uid())::text);
create policy shared_covers_update on storage.objects for update to authenticated
  using (bucket_id = 'shared-covers' and (storage.foldername(name))[1] = (select auth.uid())::text)
  with check (bucket_id = 'shared-covers' and (storage.foldername(name))[1] = (select auth.uid())::text);
create policy shared_covers_delete on storage.objects for delete to authenticated
  using (bucket_id = 'shared-covers' and (storage.foldername(name))[1] = (select auth.uid())::text);

-- Covers only from the book catalogues the app uses, or a shared cover photo of this project, given as its path in the
-- bucket (shared-covers/<owner>/<id>.jpg): the apps make the link from their own server address, as for avatars.
create or replace function allowed_cover_url(url text) returns text
language sql immutable set search_path = public as $$
  select case
    when char_length(url) <= 500
     and (url ~ '^https://(books\.google\.com|books\.googleusercontent\.com|covers\.openlibrary\.org|rnod\.bnportugal\.gov\.pt)(/|$)'
       or url ~ '^shared-covers/[0-9a-f-]{36}/[0-9a-f-]{36}\.jpg$')
    then url
  end;
$$;
