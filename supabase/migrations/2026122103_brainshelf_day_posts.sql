-- Brainshelf day posts. A post is an activity with no book and no year; its summary is built here from the player's
-- own attempts (never sent by the client): {"date","number","marks","score","streak"}. Installed apps decode feed
-- kinds strictly and would fail on this one, so the _v2 feed functions leave it out; the new apps read the _v3 ones,
-- which return the same columns and include it. Visibility is unchanged: the same friends-and-sharing rules apply.

alter table activities
  add constraint activities_brainshelf_day_shape
    check (kind <> 'brainshelf_day' or (book is null and year is null and summary is not null));

-- One post per person and day; posting again replaces it.
create unique index activities_brainshelf_day on activities (actor, (summary->>'date')) where kind = 'brainshelf_day';

-- Posts (or replaces) the signed-in player's result for p_date. Refused while they don't share their activity, and
-- unless every puzzle stored for that date has a finished, non-practice attempt by them.
create function publish_brainshelf_day(p_date date) returns bigint
language plpgsql security definer set search_path = public as $$
declare
  me uuid := auth.uid();
  v_summary jsonb;
  v_id bigint;
begin
  if me is null then
    raise exception 'not signed in' using errcode = '42501';
  end if;
  if (select share_activity from profiles where id = me) is not true then
    raise exception 'sharing_off' using errcode = 'P0403';
  end if;
  if not exists (select 1 from brainshelf.puzzles p where p.date = p_date)
     or exists (
       select 1 from brainshelf.puzzles p
       where p.date = p_date
         and not exists (
           select 1 from brainshelf.attempts a
           where a.user_id = me and a.date = p.date and a.kind = p.kind and not a.practice
             and a.status in ('solved', 'failed', 'gave_up'))) then
    raise exception 'not_finished';
  end if;
  select jsonb_build_object(
      'date', to_char(p_date, 'YYYY-MM-DD'),
      'number', p_date - date '2026-12-12' + 1,
      'marks', jsonb_agg(a.status order by array_position(
        array['secret_rule', 'glyph', 'bridge', 'first_line', 'shelf_order', 'books_quiz'], a.kind)),
      'score', sum(a.score),
      'streak', coalesce((select s.current_streak from brainshelf.streaks_for(array[me]) s), 0))
    into v_summary
  from brainshelf.attempts a
  join brainshelf.puzzles p on p.date = a.date and p.kind = a.kind
  where a.user_id = me and a.date = p_date and not a.practice;
  insert into activities (actor, kind, summary)
  values (me, 'brainshelf_day', v_summary)
  on conflict (actor, (summary->>'date')) where kind = 'brainshelf_day'
  do update set summary = excluded.summary, created_at = now()
  returning id into v_id;
  return v_id;
end;
$$;

-- The _v2 functions, unchanged except that they leave Brainshelf posts out.
create or replace function feed_v2(scope text, before_time timestamptz default null, before_id bigint default null, max int default 20)
returns table (id bigint, kind activity_kind, rating int, progress int, created_at timestamptz,
  actor_id uuid, username text, display_name text, avatar_path text,
  book_id uuid, isbn text, title text, authors text, cover_url text, review text,
  like_count int, liked_by_me boolean, book_blurb text, book_pages int, book_current_page int,
  review_year int, review_summary jsonb)
language sql stable security definer set search_path = public as $$
  select e.id, e.kind, e.rating, e.progress, e.created_at, e.actor_id, e.username, e.display_name, e.avatar_path,
         e.book_id, e.isbn, e.title, e.authors, e.cover_url, e.review, e.like_count, e.liked_by_me,
         e.blurb, e.pages, e.current_page, e.review_year, e.review_summary
  from activity_entries_v2 e
  where auth.uid() is not null
    and e.kind <> 'brainshelf_day'
    and case feed_v2.scope
          when 'friends' then e.actor_id = auth.uid() or are_friends(auth.uid(), e.actor_id)
          when 'everyone' then e.visibility = 'public'
          else false
        end
    and not is_blocked_with(e.actor_id)
    and (feed_v2.before_time is null
         or (e.created_at, e.id) < (feed_v2.before_time, coalesce(feed_v2.before_id, 9223372036854775807)))
  order by e.created_at desc, e.id desc
  limit least(greatest(feed_v2.max, 1), 50);
$$;

create or replace function person_activity_v2(person uuid, before_time timestamptz default null, before_id bigint default null, max int default 20)
returns table (id bigint, kind activity_kind, rating int, progress int, created_at timestamptz,
  actor_id uuid, username text, display_name text, avatar_path text,
  book_id uuid, isbn text, title text, authors text, cover_url text, review text,
  like_count int, liked_by_me boolean, book_blurb text, book_pages int, book_current_page int,
  review_year int, review_summary jsonb)
language sql stable security definer set search_path = public as $$
  select e.id, e.kind, e.rating, e.progress, e.created_at, e.actor_id, e.username, e.display_name, e.avatar_path,
         e.book_id, e.isbn, e.title, e.authors, e.cover_url, e.review, e.like_count, e.liked_by_me,
         e.blurb, e.pages, e.current_page, e.review_year, e.review_summary
  from activity_entries_v2 e
  where e.actor_id = person_activity_v2.person
    and e.kind <> 'brainshelf_day'
    and can_see_activity_of(person_activity_v2.person)
    and (person_activity_v2.before_time is null
         or (e.created_at, e.id) < (person_activity_v2.before_time, coalesce(person_activity_v2.before_id, 9223372036854775807)))
  order by e.created_at desc, e.id desc
  limit least(greatest(person_activity_v2.max, 1), 50);
$$;

create or replace function activity_entry_v2(p_id bigint)
returns table (id bigint, kind activity_kind, rating int, progress int, created_at timestamptz,
  actor_id uuid, username text, display_name text, avatar_path text,
  book_id uuid, isbn text, title text, authors text, cover_url text, review text,
  like_count int, liked_by_me boolean, book_blurb text, book_pages int, book_current_page int,
  review_year int, review_summary jsonb)
language sql stable security definer set search_path = public as $$
  select e.id, e.kind, e.rating, e.progress, e.created_at, e.actor_id, e.username, e.display_name, e.avatar_path,
         e.book_id, e.isbn, e.title, e.authors, e.cover_url, e.review, e.like_count, e.liked_by_me,
         e.blurb, e.pages, e.current_page, e.review_year, e.review_summary
  from activity_entries_v2 e
  where e.id = activity_entry_v2.p_id
    and e.kind <> 'brainshelf_day'
    and can_see_activity_of(e.actor_id);
$$;

-- The _v3 functions: as _v2, Brainshelf posts included.
create function feed_v3(scope text, before_time timestamptz default null, before_id bigint default null, max int default 20)
returns table (id bigint, kind activity_kind, rating int, progress int, created_at timestamptz,
  actor_id uuid, username text, display_name text, avatar_path text,
  book_id uuid, isbn text, title text, authors text, cover_url text, review text,
  like_count int, liked_by_me boolean, book_blurb text, book_pages int, book_current_page int,
  review_year int, review_summary jsonb)
language sql stable security definer set search_path = public as $$
  select e.id, e.kind, e.rating, e.progress, e.created_at, e.actor_id, e.username, e.display_name, e.avatar_path,
         e.book_id, e.isbn, e.title, e.authors, e.cover_url, e.review, e.like_count, e.liked_by_me,
         e.blurb, e.pages, e.current_page, e.review_year, e.review_summary
  from activity_entries_v2 e
  where auth.uid() is not null
    and case feed_v3.scope
          when 'friends' then e.actor_id = auth.uid() or are_friends(auth.uid(), e.actor_id)
          when 'everyone' then e.visibility = 'public'
          else false
        end
    and not is_blocked_with(e.actor_id)
    and (feed_v3.before_time is null
         or (e.created_at, e.id) < (feed_v3.before_time, coalesce(feed_v3.before_id, 9223372036854775807)))
  order by e.created_at desc, e.id desc
  limit least(greatest(feed_v3.max, 1), 50);
$$;

create function person_activity_v3(person uuid, before_time timestamptz default null, before_id bigint default null, max int default 20)
returns table (id bigint, kind activity_kind, rating int, progress int, created_at timestamptz,
  actor_id uuid, username text, display_name text, avatar_path text,
  book_id uuid, isbn text, title text, authors text, cover_url text, review text,
  like_count int, liked_by_me boolean, book_blurb text, book_pages int, book_current_page int,
  review_year int, review_summary jsonb)
language sql stable security definer set search_path = public as $$
  select e.id, e.kind, e.rating, e.progress, e.created_at, e.actor_id, e.username, e.display_name, e.avatar_path,
         e.book_id, e.isbn, e.title, e.authors, e.cover_url, e.review, e.like_count, e.liked_by_me,
         e.blurb, e.pages, e.current_page, e.review_year, e.review_summary
  from activity_entries_v2 e
  where e.actor_id = person_activity_v3.person
    and can_see_activity_of(person_activity_v3.person)
    and (person_activity_v3.before_time is null
         or (e.created_at, e.id) < (person_activity_v3.before_time, coalesce(person_activity_v3.before_id, 9223372036854775807)))
  order by e.created_at desc, e.id desc
  limit least(greatest(person_activity_v3.max, 1), 50);
$$;

create function activity_entry_v3(p_id bigint)
returns table (id bigint, kind activity_kind, rating int, progress int, created_at timestamptz,
  actor_id uuid, username text, display_name text, avatar_path text,
  book_id uuid, isbn text, title text, authors text, cover_url text, review text,
  like_count int, liked_by_me boolean, book_blurb text, book_pages int, book_current_page int,
  review_year int, review_summary jsonb)
language sql stable security definer set search_path = public as $$
  select e.id, e.kind, e.rating, e.progress, e.created_at, e.actor_id, e.username, e.display_name, e.avatar_path,
         e.book_id, e.isbn, e.title, e.authors, e.cover_url, e.review, e.like_count, e.liked_by_me,
         e.blurb, e.pages, e.current_page, e.review_year, e.review_summary
  from activity_entries_v2 e
  where e.id = activity_entry_v3.p_id
    and can_see_activity_of(e.actor_id);
$$;

revoke all on function publish_brainshelf_day(date), feed_v3(text, timestamptz, bigint, int),
  person_activity_v3(uuid, timestamptz, bigint, int), activity_entry_v3(bigint) from public, anon;
grant execute on function publish_brainshelf_day(date), feed_v3(text, timestamptz, bigint, int),
  person_activity_v3(uuid, timestamptz, bigint, int), activity_entry_v3(bigint) to authenticated;
