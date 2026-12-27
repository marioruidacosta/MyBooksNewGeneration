-- Members like or don't like the books suggested to their club, and the apps get what they need to tell about
-- invitations, suggestions and readings that start. Works with the apps already installed.

-- One vote per member and suggestion. Votes only advise: the organiser chooses, and doesn't vote.
create table club_votes (
  book bigint not null references club_books (id) on delete cascade,
  person uuid not null references profiles (id) on delete cascade,
  likes boolean not null,
  primary key (book, person)
);
create index club_votes_person on club_votes (person);
alter table club_votes enable row level security;
revoke all on club_votes from public, anon, authenticated;

-- My vote on a suggestion that isn't mine; null takes it back.
create function vote_club_suggestion(p_book bigint, p_like boolean) returns void
language plpgsql security definer set search_path = public, pg_temp as $$
declare
  v_club bigint := _club_of_book(p_book);
  me uuid := _require_member(v_club);
begin
  if not exists (
    select 1 from club_books b
    join club_members m on m.club = b.club and m.person = me and not m.organiser
    where b.id = p_book and b.state = 'suggested' and b.suggested_by <> me
  ) then
    raise exception 'suggestion not available' using errcode = 'P0002';
  end if;
  if p_like is null then
    delete from club_votes v where v.book = p_book and v.person = me;
  else
    insert into club_votes (book, person, likes) values (p_book, me, p_like)
    on conflict (book, person) do update set likes = excluded.likes;
  end if;
end;
$$;

-- Who leaves takes their votes along, as they do how far they read: they start from nothing if they come back.
create or replace function club_member_gone() returns trigger
language plpgsql security definer set search_path = public, pg_temp as $$
begin
  perform 1 from clubs c where c.id = old.club for update;
  if not found then
    return null;
  end if;
  delete from club_readers r using club_books b where b.id = r.book and b.club = old.club and r.person = old.person;
  delete from club_votes v using club_books b where b.id = v.book and b.club = old.club and v.person = old.person;
  if not exists (select 1 from club_members m where m.club = old.club and m.state = 'joined') then
    delete from clubs c where c.id = old.club;
  elsif old.organiser then
    update club_members m set organiser = true
    where m.club = old.club and m.person = (
      select n.person from club_members n where n.club = old.club and n.state = 'joined' order by n.joined_at, n.person limit 1
    );
  end if;
  return null;
end;
$$;

-- 'readings' has every book being read, each with the members' progress by their id. 'current', and the progress beside
-- the members, are the newest book's, for older apps. A suggestion has its votes' totals and my own: nobody else's is named.
create or replace function club_page(p_club bigint) returns jsonb
language plpgsql stable security definer set search_path = public, pg_temp as $$
declare
  me uuid := _require_member(p_club);
  v_organiser boolean;
  v_newest bigint;
  v_readings jsonb;
begin
  select m.organiser into v_organiser from club_members m where m.club = p_club and m.person = me;
  select b.id into v_newest from club_books b where b.club = p_club and b.state = 'reading'
  order by b.started_at desc, b.id desc limit 1;
  select coalesce(jsonb_agg(jsonb_build_object('id', b.id, 'book', _club_book_json(b), 'finish_by', b.finish_by, 'started_at', b.started_at,
      'opened', r.book is not null, 'copy', l.id,
      'excluded', l.id is not null and _club_copy_private(me, l.id),
      'shown', coalesce(r.show_excluded, false), 'mine', _club_progress(b.id, me),
      'progress', (
        select jsonb_object_agg(m.person, _club_seen_progress(b.id, m.person, me))
        from club_members m where m.club = p_club and m.state = 'joined'
      )) order by b.started_at, b.id), '[]')
  into v_readings
  from club_books b
  left join club_readers r on r.book = b.id and r.person = me
  left join library_books l on l.owner = me and l.id = r.copy_id and not l.deleted
  where b.club = p_club and b.state = 'reading';
  return (
    select jsonb_build_object(
      'id', c.id,
      'name', c.name,
      'organiser', v_organiser,
      'members', (
        select jsonb_agg(jsonb_build_object(
          'person', _club_person(p),
          'state', m.state,
          'organiser', m.organiser,
          'progress', case when v_newest is not null and m.state = 'joined' then _club_seen_progress(v_newest, m.person, me) end
        ) order by m.state = 'invited', m.joined_at, m.invited_at, m.person)
        from club_members m
        join profiles p on p.id = m.person
        where m.club = c.id and (m.state = 'joined' or (m.state = 'invited' and v_organiser))
      ),
      'readings', v_readings,
      'current', (select x - 'progress' from jsonb_array_elements(v_readings) x where (x ->> 'id')::bigint = v_newest),
      'suggestions', (
        select coalesce(jsonb_agg(jsonb_build_object('id', b.id, 'book', _club_book_json(b),
          'by', case when not is_blocked_with(b.suggested_by) then _club_person(p) end,
          'likes', v.likes, 'dislikes', v.dislikes, 'my_vote', v.mine) order by b.added_at desc, b.id desc), '[]')
        from club_books b
        join profiles p on p.id = b.suggested_by
        cross join lateral (
          select count(*) filter (where o.likes) as likes, count(*) filter (where not o.likes) as dislikes,
            bool_or(o.likes) filter (where o.person = me) as mine
          from club_votes o
          join club_members m on m.club = c.id and m.person = o.person and m.state = 'joined' and not m.organiser
          where o.book = b.id
        ) v
        where b.club = c.id and b.state = 'suggested'
      ),
      'earlier', (
        select coalesce(jsonb_agg(jsonb_build_object('id', b.id, 'book', _club_book_json(b), 'ended_at', b.ended_at)
          order by b.ended_at desc, b.id desc), '[]')
        from club_books b where b.club = c.id and b.state = 'earlier'
      ))
    from clubs c where c.id = p_club
  );
end;
$$;

-- What happened in my clubs since [p_since] that I didn't do myself: 'invited', 'suggested', 'started', and 'notes'
-- (one row per club; the apps don't show notes yet). No app used it before, so its columns can change.
drop function club_news(timestamptz);
create function club_news(p_since timestamptz)
returns table (kind text, club bigint, club_name text, person_id uuid, person_name text, avatar_path text,
  book bigint, title text, authors text, cover_url text, notes int, at timestamptz)
language sql stable security definer set search_path = public, pg_temp as $$
  with me as materialized (select require_user() as id)
  select 'invited', c.id, c.name, p.id, p.display_name, p.avatar_path, null::bigint, null::text, null::text, null::text, null::int, m.invited_at
  from me
  join club_members m on m.person = me.id and m.state = 'invited' and m.invited_at > p_since
  join clubs c on c.id = m.club
  left join profiles p on p.id = m.invited_by
  where m.invited_by is null or not is_blocked_with(m.invited_by)
  union all
  select 'suggested', c.id, c.name, p.id, p.display_name, p.avatar_path, b.id, b.title, b.authors, b.cover_url, null, b.added_at
  from me
  join club_members m on m.person = me.id and m.state = 'joined'
  join clubs c on c.id = m.club
  join club_books b on b.club = c.id and b.state = 'suggested' and b.suggested_by <> me.id and b.added_at > greatest(p_since, m.joined_at)
  join profiles p on p.id = b.suggested_by
  where not is_blocked_with(b.suggested_by)
  union all
  select 'started', c.id, c.name, p.id, p.display_name, p.avatar_path, b.id, b.title, b.authors, b.cover_url, null, b.started_at
  from me
  join club_members m on m.person = me.id and m.state = 'joined' and not m.organiser
  join clubs c on c.id = m.club
  join club_books b on b.club = c.id and b.state = 'reading' and b.started_at > greatest(p_since, m.joined_at)
  join club_members o on o.club = c.id and o.organiser
  join profiles p on p.id = o.person
  where not is_blocked_with(o.person)
  union all
  select 'notes', c.id, c.name, null, null, null, null, null, null, null, count(*)::int, max(n.created_at)
  from me
  join club_members m on m.person = me.id and m.state = 'joined'
  join clubs c on c.id = m.club
  join club_books b on b.club = c.id and b.state <> 'suggested'
  left join club_readers r on r.book = b.id and r.person = me.id
  cross join lateral (select _club_open_to(b.id, me.id) as point) reach
  join club_notes n on n.book = b.id and n.writer <> me.id
  join club_notes top on top.id = coalesce(n.reply_to, n.id)
  where (top.writer = me.id or (top.point <= reach.point and not is_blocked_with(top.writer)))
    and not is_blocked_with(n.writer)
    and (n.created_at > coalesce(r.seen_at, m.joined_at)
      or (top.writer <> me.id and top.point > coalesce(r.seen_point, 0)))
  group by c.id, c.name;
$$;

revoke all on function vote_club_suggestion(bigint, boolean), club_news(timestamptz) from public, anon;
grant execute on function vote_club_suggestion(bigint, boolean), club_news(timestamptz) to authenticated;
