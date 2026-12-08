-- Notifications and published years in review.
-- A year in review is an activity with no book: its year and the card's snapshot (what friends see when they open
-- it). Installed apps keep reading feed() / person_activity(), whose view joins shared_books, so they never see these
-- rows; the new apps read feed_v2() / person_activity_v2(). community_news() tells a person who liked their activity
-- and who accepted their friend request. Nothing new becomes visible: the same friends-and-sharing rules apply.

alter table activities
  alter column book drop not null,
  add column year int check (year between 1900 and 9999),
  add column summary jsonb check (pg_column_size(summary) <= 65536),
  add constraint activities_year_review_shape
    check ((kind = 'year_review') = (book is null and year is not null and summary is not null));

-- One published review per person and year; publishing again replaces it.
create unique index activities_year_review on activities (actor, year) where kind = 'year_review';

-- As activity_entries, with the review's year and card appended; reviews have no book, so it is a left join.
create view activity_entries_v2 as
  select a.id, a.kind, case when a.kind = 'reviewed' then b.rating else a.rating end as rating, a.progress, a.created_at,
         p.id as actor_id, p.username, p.display_name, p.avatar_path, p.visibility,
         b.id as book_id, b.isbn, b.title, b.authors, b.cover_url,
         case when a.kind = 'reviewed' then b.review end as review,
         (select count(*)::int from likes l where l.activity = a.id) as like_count,
         exists (select 1 from likes l where l.activity = a.id and l.liker = auth.uid()) as liked_by_me,
         b.blurb, b.pages, a.current_page,
         a.year as review_year, a.summary as review_summary
  from activities a
  join profiles p on p.id = a.actor
  left join shared_books b on b.id = a.book;
revoke all on activity_entries_v2 from anon, authenticated;

create function feed_v2(scope text, before_time timestamptz default null, before_id bigint default null, max int default 20)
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

create function person_activity_v2(person uuid, before_time timestamptz default null, before_id bigint default null, max int default 20)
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
    and can_see_activity_of(person_activity_v2.person)
    and (person_activity_v2.before_time is null
         or (e.created_at, e.id) < (person_activity_v2.before_time, coalesce(person_activity_v2.before_id, 9223372036854775807)))
  order by e.created_at desc, e.id desc
  limit least(greatest(person_activity_v2.max, 1), 50);
$$;

-- Publishes (or replaces) the signed-in person's year in review; refused while they don't share their activity.
create function publish_year_review(p_year int, p_summary jsonb) returns bigint
language plpgsql security definer set search_path = public as $$
declare
  me uuid := auth.uid();
  v_id bigint;
begin
  if me is null then
    raise exception 'not signed in' using errcode = '42501';
  end if;
  if (select share_activity from profiles where id = me) is not true then
    raise exception 'sharing_off' using errcode = 'P0403';
  end if;
  if jsonb_typeof(p_summary) <> 'object' then
    raise exception 'summary must be an object' using errcode = '22023';
  end if;
  insert into activities (actor, kind, year, summary)
  values (me, 'year_review', p_year, p_summary)
  on conflict (actor, year) where kind = 'year_review'
  do update set summary = excluded.summary, created_at = now()
  returning id into v_id;
  return v_id;
end;
$$;

-- What happened to the signed-in person since [since]: likes on their activity, and their friend requests accepted.
create function community_news(since timestamptz)
returns table (kind text, person_id uuid, username text, display_name text, avatar_path text,
  activity_id bigint, activity_kind activity_kind, title text, review_year int, at timestamptz)
language sql stable security definer set search_path = public as $$
  select 'like', p.id, p.username, p.display_name, p.avatar_path, a.id, a.kind, b.title, a.year, l.created_at
  from likes l
  join activities a on a.id = l.activity
  join profiles p on p.id = l.liker
  left join shared_books b on b.id = a.book
  where a.actor = auth.uid() and l.liker <> auth.uid() and l.created_at > community_news.since
    and not is_blocked_with(p.id)
  union all
  select 'accepted', p.id, p.username, p.display_name, p.avatar_path, null, null, null, null, f.responded_at
  from friendships f
  join profiles p on p.id = f.addressee
  where f.requester = auth.uid() and f.status = 'accepted' and f.responded_at > community_news.since
    and not is_blocked_with(p.id)
  order by 10 desc
  limit 100;
$$;

revoke all on function feed_v2(text, timestamptz, bigint, int), person_activity_v2(uuid, timestamptz, bigint, int),
  publish_year_review(int, jsonb), community_news(timestamptz) from public, anon;
grant execute on function feed_v2(text, timestamptz, bigint, int), person_activity_v2(uuid, timestamptz, bigint, int),
  publish_year_review(int, jsonb), community_news(timestamptz) to authenticated;
