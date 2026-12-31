-- The community shows the cover a book's owner sees, also when it came after the book was shared. The server has the
-- library of every signed-in reader, so it keeps the links right by itself, for apps already installed too. A photo still
-- needs the app: only the app can make its public copy (shared-covers), so the server lists the books that lack theirs,
-- and the copies nothing uses any more. Nothing here adds to anyone's feed.

-- A new cover in the library reaches the shared book: a link the community accepts as it is; a photo when its copy
-- comes, and until then the cover there was stays; anything else, or none, leaves the book without a cover.
create function _keep_shared_cover() returns trigger
language plpgsql security definer set search_path = public, pg_temp as $$
declare
  v_book uuid;
begin
  if new.deleted or new.cover_url = 'photo' then
    return new;
  end if;
  begin
    v_book := new.id::uuid;
  exception when invalid_text_representation then
    return new; -- Not a shared book's id, and a sync write must not fail over it.
  end;
  update shared_books s set cover_url = allowed_cover_url(new.cover_url)
  where s.id = v_book and s.owner = new.owner and s.cover_url is distinct from allowed_cover_url(new.cover_url);
  return new;
end;
$$;
revoke all on function _keep_shared_cover() from public, anon, authenticated;

create trigger library_books_shared_cover
  after update of cover_url on library_books
  for each row when (old.cover_url is distinct from new.cover_url)
  execute function _keep_shared_cover();

-- As before, with one addition: a book whose cover is a photo, published without its copy (the upload failed, or the
-- photo isn't on that device), keeps the cover it had.
create or replace function publish_book(book jsonb, before jsonb default null) returns void
language plpgsql security definer set search_path = public as $$
declare
  me uuid := require_user();
  v_id uuid;
  v_status book_status;
  v_rating int;
  v_progress int;
  v_pages int;
  v_current_page int;
  v_title text := trim(coalesce(book ->> 'title', ''));
  v_authors text := coalesce(book ->> 'authors', '');
  v_isbn text := nullif(book ->> 'isbn', '');
  v_review text := coalesce(book ->> 'review', '');
  v_cover text := allowed_cover_url(book ->> 'cover_url');
  v_blurb text := left(nullif(trim(coalesce(book ->> 'blurb', '')), ''), 600);
  stored shared_books%rowtype;
  p_status book_status;
  p_rating int;
  p_progress int;
  p_review text := '';
  status_added boolean := false;
  v_quiet boolean;
  v_finished timestamptz;
  v_old_finish boolean;
begin
  if (select share_activity from profiles where id = me) is not true then
    return;
  end if;

  begin
    v_id := (book ->> 'id')::uuid;
    v_status := (book ->> 'status')::book_status;
    v_rating := (book ->> 'rating')::int;
    v_progress := (book ->> 'progress')::int;
    v_pages := (book ->> 'pages')::int;
    v_current_page := (book ->> 'current_page')::int;
    v_finished := to_timestamp((book ->> 'finished_on')::bigint / 1000.0);
  exception when others then
    raise exception 'invalid book' using errcode = '22023';
  end;
  if v_id is null or v_status is null
     or char_length(v_title) not between 1 and 300 or char_length(v_authors) > 300 or char_length(v_isbn) > 20
     or v_rating not between 1 and 5 or v_progress not between 0 and 100 or char_length(v_review) > 2000 then
    raise exception 'invalid book' using errcode = '22023';
  end if;
  v_quiet := v_status::text = 'did_not_finish';
  -- The lock sync_push holds, so a publish can't slip in between an exclusion and its removal of the public copy.
  perform pg_advisory_xact_lock(hashtext('library:' || me::text));
  if _is_share_excluded(me, v_id) then
    return;
  end if;
  if v_pages not between 1 and 20000 then
    v_pages := null;
  end if;
  if v_current_page < 0 or v_current_page > v_pages then
    v_current_page := null;
  end if;

  select * into stored from shared_books s where s.id = v_id for update;
  if found then
    if stored.owner <> me then
      raise exception 'book not available' using errcode = 'P0002';
    end if;
    p_status := stored.status;
    p_rating := stored.rating;
    p_progress := stored.progress;
    p_review := stored.review;
    if v_cover is null and stored.cover_url is not null and exists (
      select 1 from library_books l
      where l.owner = me and l.id = v_id::text and not l.deleted and l.cover_url = 'photo') then
      v_cover := stored.cover_url;
    end if;
  elsif before is not null then
    begin
      p_status := (before ->> 'status')::book_status;
      p_rating := (before ->> 'rating')::int;
      p_progress := (before ->> 'progress')::int;
    exception when others then
      raise exception 'invalid before' using errcode = '22023';
    end;
    p_review := coalesce(before ->> 'review', '');
  end if;

  insert into shared_books as s (id, owner, isbn, title, authors, cover_url, status, rating, progress, review,
                                 blurb, pages, current_page, updated_at)
  values (v_id, me, v_isbn, v_title, v_authors, v_cover, v_status, v_rating, v_progress, v_review,
          v_blurb, v_pages, v_current_page, now())
  on conflict (id) do update set
    isbn = excluded.isbn, title = excluded.title, authors = excluded.authors, cover_url = excluded.cover_url,
    status = excluded.status, rating = excluded.rating, progress = excluded.progress, review = excluded.review,
    blurb = excluded.blurb, pages = excluded.pages, current_page = excluded.current_page,
    -- Only reading changes count as "updated" (it orders "Friends are reading"); a new blurb or title doesn't.
    updated_at = case
      when (s.status, s.rating, s.progress, s.review, s.current_page)
           is distinct from (excluded.status, excluded.rating, excluded.progress, excluded.review, excluded.current_page)
      then now() else s.updated_at end
  where s.owner = me;

  -- Stopped reading it again: back to Read with the date it was finished before, which isn't news. A day's room, since a
  -- date chosen in a calendar is that day's midnight.
  v_old_finish := v_status = 'read' and v_finished < (
    select max(a.created_at) from activities a where a.book = v_id and a.kind = 'started') - interval '1 day';
  if not v_quiet and v_old_finish is not true and v_status is distinct from p_status then
    insert into activities (actor, book, kind) values (me, v_id, case v_status
      when 'reading' then 'started' when 'read' then 'finished' when 'to_read' then 'want_to_read' else 'want_to_buy'
    end::activity_kind);
    status_added := true;
  end if;
  if not v_quiet and v_rating is not null and v_rating is distinct from p_rating then
    perform record_collapsible(me, v_id, 'rated', v_rating, null);
  end if;
  if v_progress is not null and v_progress is distinct from p_progress and v_status = 'reading' and not status_added then
    perform record_collapsible(me, v_id, 'progress', null, v_progress);
    -- The entry just added (or collapsed into) keeps the page it was made at.
    update activities set current_page = v_current_page
    where id = (select a.id from activities a where a.book = v_id and a.kind = 'progress'
                order by a.created_at desc, a.id desc limit 1);
  end if;
  if not v_quiet and p_review = '' and v_review <> '' then
    insert into activities (actor, book, kind) values (me, v_id, 'reviewed');
  elsif p_review <> '' and v_review = '' then
    delete from activities a where a.book = v_id and a.kind = 'reviewed';
  end if;
end;
$$;

-- Once: the links that were found after sharing and never sent.
update shared_books s set cover_url = allowed_cover_url(l.cover_url)
from library_books l
where s.cover_url is null and l.owner = s.owner and l.id = s.id::text and not l.deleted
  and allowed_cover_url(l.cover_url) is not null;

-- My shared books whose cover is a photo others can't see yet. In a random order, so that one whose photo can't be
-- copied doesn't keep the others waiting.
create function my_shared_books_missing_photo() returns setof uuid
language sql volatile security definer set search_path = public, pg_temp as $$
  select s.id
  from shared_books s
  join library_books l on l.owner = s.owner and l.id = s.id::text
  where s.owner = auth.uid() and l.cover_url = 'photo' and not l.deleted
    and (s.cover_url is null or not starts_with(s.cover_url, 'shared-covers/' || s.owner || '/'))
    and not _is_share_excluded(s.owner, s.id)
  order by random()
  limit 20;
$$;

-- The public copies of my photos that nothing shows, as names in the shared-covers bucket. A copy is made before the
-- book, club or year card that shows it is saved, so a recent one may still be on its way: a day while sharing is on.
-- A club keeps the copies of its members only. With sharing off only clubs show copies, the rest should go at once, and
-- a minute is enough.
create function my_unused_shared_covers() returns setof text
language sql stable security definer set search_path = public, pg_temp as $$
  select o.name
  from storage.objects o
  join profiles p on p.id = auth.uid()
  where o.bucket_id = 'shared-covers' and starts_with(o.name, p.id || '/')
    and greatest(o.created_at, o.updated_at) < now() - case when p.share_activity then interval '1 day' else interval '1 minute' end
    and not exists (
      select 1 from club_books b join club_members m on m.club = b.club and m.person = p.id and m.state = 'joined'
      where b.cover_url = 'shared-covers/' || o.name)
    and not (p.share_activity and (
      exists (select 1 from shared_books s where s.owner = p.id and s.cover_url = 'shared-covers/' || o.name)
      or exists (select 1 from activities a where a.actor = p.id and a.kind = 'year_review'
                 and strpos(a.summary::text, '"shared-covers/' || o.name || '"') > 0)));
$$;

revoke all on function my_shared_books_missing_photo(), my_unused_shared_covers() from public, anon;
grant execute on function my_shared_books_missing_photo(), my_unused_shared_covers() to authenticated;
