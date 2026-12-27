-- A club can read several books at once, up to five, and the organiser can put one off for later.
-- Apps from before this keep working: they show the newest book, from the same keys as until now.

drop index club_books_reading;
-- Any number of books, but never the same one twice.
create unique index club_books_reading on club_books (club, book_key) where state = 'reading';

-- Starts one of the suggestions, or [p_book] from the organiser's library, beside the books already being read.
-- Asking for a book being read changes nothing: a second tap must not send everyone back to the start.
create or replace function start_club_book(p_club bigint, p_suggestion bigint default null, p_book jsonb default null, p_finish date default null)
returns bigint
language plpgsql security definer set search_path = public, pg_temp as $$
declare
  b club_books;
  v_id bigint;
  v_state text;
begin
  perform 1 from clubs c where c.id = p_club for update;
  perform _require_member(p_club, true);
  if p_suggestion is not null then
    select o.id, o.state into v_id, v_state from club_books o where o.id = p_suggestion and o.club = p_club and o.state <> 'earlier';
    if v_id is null then
      raise exception 'suggestion not available' using errcode = 'P0002';
    end if;
  elsif p_book is not null then
    b := _club_book_from(p_book);
    select o.id, o.state into v_id, v_state from club_books o
    where o.club = p_club and o.book_key = b.book_key and o.state <> 'earlier'
    order by o.state = 'reading' desc limit 1;
  else
    raise exception 'which book?' using errcode = '22023';
  end if;
  if v_state = 'reading' then
    return v_id;
  end if;

  if (select count(*) from club_books o where o.club = p_club and o.state = 'reading') >= 5 then
    raise exception 'too many books at once' using errcode = 'P0429';
  end if;
  if v_id is not null then
    update club_books o set state = 'reading', suggested_by = null, started_at = now(), finish_by = p_finish where o.id = v_id;
  else
    insert into club_books (club, state, book_key, isbn, title, authors, cover_url, pages, blurb, started_at, finish_by)
    values (p_club, 'reading', b.book_key, b.isbn, b.title, b.authors, b.cover_url, b.pages, b.blurb, now(), p_finish)
    returning id into v_id;
  end if;
  return v_id;
end;
$$;

-- Puts a book being read back on the list, as the organiser's suggestion. Everyone opens it again when it starts, so
-- nobody's progress shows without them knowing. Their notes stay with the book as long as it is on the list: removing
-- the suggestion removes them too. The limit of 50 suggestions doesn't count here: it is for new ones.
create function read_club_book_later(p_book bigint) returns void
language plpgsql security definer set search_path = public, pg_temp as $$
declare
  me uuid := _require_member(_club_of_book(p_book), true);
begin
  update club_books b set state = 'suggested', suggested_by = me, added_at = now(), started_at = null, finish_by = null
  where b.id = p_book and b.state = 'reading';
  if not found then
    raise exception 'not being read' using errcode = 'P0002';
  end if;
  delete from club_readers r where r.book = p_book;
end;
$$;

-- What [p_me] may see of a member's progress in one of the club's books.
create function _club_seen_progress(p_book bigint, p_person uuid, p_me uuid) returns jsonb
language sql stable security definer set search_path = public, pg_temp as $$
  select case
    when p_person = p_me then _club_progress(p_book, p_me)
    -- The same answer for a block and for a private book, so that a block isn't given away. That needs an opened book:
    -- "hidden" for someone who hasn't opened it could only be a block.
    when r.book is null then _club_progress(p_book, p_person)
    when is_blocked_with(p_person) or (not r.show_excluded and _club_copy_private(p_person, r.copy_id))
      then jsonb_build_object('kind', 'hidden', 'percent', null)
    else _club_progress(p_book, p_person)
  end
  from (select 1) one
  left join club_readers r on r.book = p_book and r.person = p_person;
$$;

-- The caller's clubs and open invitations. Someone only invited gets the name, who invited them and how many are in.
-- 'title' and 'mine' are the newest book's, for older apps; 'books' has them all, and 'people' the first members.
create or replace function my_clubs() returns jsonb
language sql stable security definer set search_path = public, pg_temp as $$
  with me as (select require_user() as id), mine as (
    select c.id, c.name, m.state, m.joined_at, m.invited_at, m.invited_by,
      (select count(*) from club_members n where n.club = c.id and n.state = 'joined') as members
    from me
    join club_members m on m.person = me.id
    join clubs c on c.id = m.club
  )
  select jsonb_build_object(
    'clubs', (
      select coalesce(jsonb_agg(jsonb_build_object('id', c.id, 'name', c.name, 'members', c.members, 'title', newest.title,
        'mine', case when newest.id is not null then _club_progress(newest.id, me.id) end,
        'books', (
          select coalesce(jsonb_agg(jsonb_build_object('title', b.title, 'authors', b.authors, 'cover_url', b.cover_url)
            order by b.started_at, b.id), '[]')
          from club_books b where b.club = c.id and b.state = 'reading'
        ),
        'people', (
          select jsonb_agg(_club_person(p) order by n.joined_at, n.person)
          from (
            select o.person, o.joined_at from club_members o where o.club = c.id and o.state = 'joined'
            order by o.joined_at, o.person limit 5
          ) n join profiles p on p.id = n.person
        )) order by c.joined_at, c.id), '[]')
      from me join mine c on c.state = 'joined'
      left join lateral (
        select b.id, b.title from club_books b where b.club = c.id and b.state = 'reading'
        order by b.started_at desc, b.id desc limit 1
      ) newest on true
    ),
    'invitations', (
      select coalesce(jsonb_agg(jsonb_build_object('id', c.id, 'name', c.name, 'members', c.members, 'inviter', p.display_name,
        'by', _club_person(p)) order by c.invited_at desc, c.id desc), '[]')
      from mine c
      left join profiles p on p.id = c.invited_by
      where c.state = 'invited' and (c.invited_by is null or not is_blocked_with(c.invited_by))
    ))
  from me;
$$;

-- 'readings' has every book being read, each with the members' progress by their id. 'current', and the progress beside
-- the members, are the newest book's, for older apps.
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
          'by', case when not is_blocked_with(b.suggested_by) then _club_person(p) end) order by b.added_at desc, b.id desc), '[]')
        from club_books b join profiles p on p.id = b.suggested_by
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

revoke all on function _club_seen_progress(bigint, uuid, uuid) from public, anon, authenticated;
revoke all on function read_club_book_later(bigint) from public, anon;
grant execute on function read_club_book_later(bigint) to authenticated;
