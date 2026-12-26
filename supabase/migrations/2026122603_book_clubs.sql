-- Book clubs: friends read one book at a time together. Members come from the organiser's friends, any member suggests
-- books, the organiser starts one, and each member's progress is read from their own library. Notes stay hidden from a
-- reader who hasn't reached their point in the book.
-- Every table is closed; the apps use the functions below. Works with the apps already installed.
-- Design: docs/superpowers/specs/2026-12-26-book-clubs-design.md

create table clubs (
  id bigint generated always as identity primary key,
  name text not null check (char_length(name) between 1 and 60),
  created_at timestamptz not null default now()
);

create table club_members (
  club bigint not null references clubs (id) on delete cascade,
  person uuid not null references profiles (id) on delete cascade,
  -- A declined invitation stays here, unseen, so that it isn't repeated for 30 days.
  state text not null check (state in ('invited', 'joined', 'declined')),
  organiser boolean not null default false,
  invited_by uuid references profiles (id) on delete set null,
  invited_at timestamptz not null default now(),
  joined_at timestamptz,
  declined_at timestamptz,
  primary key (club, person),
  check ((state = 'joined') = (joined_at is not null)),
  check ((state = 'declined') = (declined_at is not null)),
  check (state = 'joined' or not organiser)
);
create unique index club_members_organiser on club_members (club) where organiser;
create index club_members_person on club_members (person, state);
create index club_members_invited_by on club_members (invited_by);

create table club_books (
  id bigint generated always as identity primary key,
  club bigint not null references clubs (id) on delete cascade,
  state text not null check (state in ('suggested', 'reading', 'earlier')),
  -- The club's own copy of the book, so it doesn't depend on anyone's library.
  book_key text not null check (char_length(book_key) between 1 and 700),
  isbn text check (char_length(isbn) <= 20),
  title text not null check (char_length(title) between 1 and 300),
  authors text not null default '' check (char_length(authors) <= 300),
  cover_url text check (char_length(cover_url) <= 500),
  pages int check (pages between 1 and 20000),
  blurb text check (char_length(blurb) <= 600),
  -- Only while it is a suggestion: when that person deletes their account, a book the club read must stay.
  suggested_by uuid references profiles (id) on delete cascade,
  finish_by date check (finish_by between '2000-01-01' and '2200-01-01'),
  added_at timestamptz not null default now(),
  started_at timestamptz,
  ended_at timestamptz,
  check ((state = 'suggested') = (suggested_by is not null))
);
create unique index club_books_reading on club_books (club) where state = 'reading';
create unique index club_books_suggested on club_books (club, book_key) where state = 'suggested';
create index club_books_club on club_books (club, state);
create index club_books_suggested_by on club_books (suggested_by);

-- What a member has with one of the club's books. A row exists from the first time they open the club during that
-- reading: before that, nobody sees their progress.
create table club_readers (
  book bigint not null references club_books (id) on delete cascade,
  person uuid not null references profiles (id) on delete cascade,
  -- Their library_books.id; the library may have lost it since.
  copy_id text,
  -- They chose to show the progress of a book marked "Don't share this book".
  show_excluded boolean not null default false,
  -- They stopped reading and asked to see every note.
  show_all_notes boolean not null default false,
  opened_at timestamptz not null default now(),
  -- When they last looked at the notes, and how far they were then.
  seen_at timestamptz,
  seen_point int,
  primary key (book, person)
);
create index club_readers_person on club_readers (person);

create table club_notes (
  id bigint generated always as identity primary key,
  book bigint not null references club_books (id) on delete cascade,
  writer uuid not null references profiles (id) on delete cascade,
  reply_to bigint references club_notes (id) on delete cascade,
  -- The percentage of the book it speaks about; a reply has its note's.
  point int check (point between 0 and 100),
  body text not null check (char_length(body) between 1 and 1000),
  created_at timestamptz not null default now(),
  edited_at timestamptz,
  check ((reply_to is null) = (point is not null))
);
create index club_notes_book on club_notes (book, point, created_at) where reply_to is null;
create index club_notes_reply_to on club_notes (reply_to, created_at);
create index club_notes_book_all on club_notes (book);
create index club_notes_writer on club_notes (writer, created_at);

alter table clubs enable row level security;
alter table club_members enable row level security;
alter table club_books enable row level security;
alter table club_readers enable row level security;
alter table club_notes enable row level security;
revoke all on clubs, club_members, club_books, club_readers, club_notes from public, anon, authenticated;

-- Inner functions (no app can call them) ------------------------------------------------------

-- The caller, when they are in the club (and its organiser, if asked). A club that doesn't exist and one they aren't in
-- give the same answer.
create function _require_member(p_club bigint, p_organiser boolean default false) returns uuid
language plpgsql security definer set search_path = public, pg_temp as $$
declare
  me uuid := require_user();
begin
  if not exists (
    select 1 from club_members m
    where m.club = p_club and m.person = me and m.state = 'joined' and (m.organiser or not p_organiser)
  ) then
    raise exception 'club not available' using errcode = 'P0002';
  end if;
  return me;
end;
$$;

-- Locks the club of [p_book] and returns it, or refuses as for a club that doesn't exist.
create function _club_of_book(p_book bigint) returns bigint
language plpgsql security definer set search_path = public, pg_temp as $$
declare
  v_club bigint;
begin
  select b.club into v_club from club_books b where b.id = p_book;
  perform 1 from clubs c where c.id = v_club for update;
  if not found then
    raise exception 'club not available' using errcode = 'P0002';
  end if;
  return v_club;
end;
$$;

-- The same book, whatever its edition: the key suggest_book uses (book_clubs_test.sql compares them).
create function _club_book_key(p_isbn text, p_title text, p_authors text) returns text
language sql stable security definer set search_path = public, pg_temp as $$
  select case
    when d ~ '^[0-9]{9}[0-9X]$' then 'isbn:978' || left(d, 9)
    when d ~ '^97[89][0-9]{10}$' then 'isbn:' || left(d, 12)
    when d <> '' then 'isbn:' || d
    else 'title:' || md5(btrim(_fold(p_title)) || '|' || btrim(_fold(split_part(p_authors, ',', 1))))
  end
  from (select upper(regexp_replace(coalesce(p_isbn, ''), '[-[:space:]]', '', 'g')) as d) x;
$$;

-- What an app sent as a book, checked as suggest_book checks it.
create function _club_book_from(p_book jsonb) returns club_books
language plpgsql security definer set search_path = public, pg_temp as $$
declare
  b club_books;
begin
  b.title := btrim(coalesce(p_book ->> 'title', ''));
  b.authors := btrim(coalesce(p_book ->> 'authors', ''));
  b.isbn := nullif(btrim(coalesce(p_book ->> 'isbn', '')), '');
  if char_length(b.title) not between 1 and 300 or char_length(b.authors) > 300 or char_length(b.isbn) > 20 then
    raise exception 'invalid book' using errcode = '22023';
  end if;
  b.cover_url := allowed_cover_url(p_book ->> 'cover_url');
  b.blurb := left(nullif(btrim(coalesce(p_book ->> 'blurb', '')), ''), 600);
  begin
    b.pages := (p_book ->> 'pages')::int;
  exception when others then
    b.pages := null;
  end;
  if b.pages not between 1 and 20000 then
    b.pages := null;
  end if;
  b.book_key := _club_book_key(b.isbn, b.title, b.authors);
  return b;
end;
$$;

create function _club_book_json(b club_books) returns jsonb
language sql immutable security definer set search_path = public, pg_temp as $$
  select jsonb_build_object('isbn', b.isbn, 'title', b.title, 'authors', b.authors, 'cover_url', b.cover_url,
    'pages', b.pages, 'blurb', b.blurb);
$$;

create function _club_person(p profiles) returns jsonb
language sql immutable security definer set search_path = public, pg_temp as $$
  select case when p.id is not null then
    jsonb_build_object('id', p.id, 'username', p.username, 'display_name', p.display_name, 'avatar_path', p.avatar_path)
  end;
$$;

-- Whether [p_person] marked this copy "Don't share this book".
create function _club_copy_private(p_person uuid, p_copy text) returns boolean
language sql stable security definer set search_path = public, pg_temp as $$
  select exists (
    select 1 from library_prefs f
    where f.owner = p_person and f.id = 'share_excluded.' || p_copy and not f.deleted and f.value = '1'
  );
$$;

-- How far [p_person] really is in the club's book, from their own linked copy: {kind, percent}. The callers decide who
-- may see it. The percentage follows progressOf in the apps; unknown is null, never 0.
create function _club_progress(p_book bigint, p_person uuid) returns jsonb
language sql stable security definer set search_path = public, pg_temp as $$
  select jsonb_build_object(
    'kind', case
      when r.book is null then 'unopened'
      when l.status = 'READING' then 'reading'
      when l.status = 'READ' then 'finished'
      when l.status = 'DID_NOT_FINISH' then 'stopped'
      else 'not_started'
    end,
    'percent', case
      when l.status = 'READ' then 100
      when l.status in ('READING', 'DID_NOT_FINISH') and x.pct is not null then least(100, greatest(0, x.pct))::int
    end)
  from (select 1) one
  left join club_readers r on r.book = p_book and r.person = p_person
  left join library_books l on l.owner = r.person and l.id = r.copy_id and not l.deleted
  left join lateral (
    select coalesce(l.progress_percent, round(l.current_page * 100.0 / nullif(greatest(l.page_count, 0), 0))) as pct
  ) x on true;
$$;

-- A member is gone (left, removed, or their account deleted). They start from nothing if they come back, and the club
-- passes to the longest-standing member, or goes when nobody is left. When the club itself is being deleted, its row is
-- gone already and there is nothing to do.
create function club_member_gone() returns trigger
language plpgsql security definer set search_path = public, pg_temp as $$
begin
  perform 1 from clubs c where c.id = old.club for update;
  if not found then
    return null;
  end if;
  delete from club_readers r using club_books b where b.id = r.book and b.club = old.club and r.person = old.person;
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
create trigger club_members_gone after delete on club_members
  for each row when (old.state = 'joined') execute function club_member_gone();

-- Clubs and members ---------------------------------------------------------------------------

-- Invites the friends among [p_friends]; how many invitations were sent. Skipped: anyone who isn't a friend, is blocked
-- either way, is already in or invited, or said no in the last 30 days.
create function invite_to_club(p_club bigint, p_friends uuid[]) returns int
language plpgsql security definer set search_path = public, pg_temp as $$
declare
  me uuid;
  v_wanted uuid[];
  v_people int;
begin
  perform 1 from clubs c where c.id = p_club for update;
  me := _require_member(p_club, true);
  if coalesce(cardinality(p_friends), 0) > 100 then
    raise exception 'too many at once' using errcode = '22023';
  end if;
  select coalesce(array_agg(distinct f), '{}') into v_wanted
  from unnest(coalesce(p_friends, '{}')) f
  where f <> me and are_friends(me, f) and not is_blocked_with(f)
    and not exists (
      select 1 from club_members m
      where m.club = p_club and m.person = f
        and (m.state <> 'declined' or m.declined_at > now() - interval '30 days')
    );
  select count(*) into v_people from club_members m where m.club = p_club and m.state <> 'declined';
  if v_people + cardinality(v_wanted) > 15 then
    raise exception 'the club is full' using errcode = 'P0429';
  end if;
  insert into club_members (club, person, state, invited_by)
  select p_club, f, 'invited', me from unnest(v_wanted) f
  on conflict (club, person) do update
    set state = 'invited', invited_by = excluded.invited_by, invited_at = now(), declined_at = null;
  return cardinality(v_wanted);
end;
$$;

-- Refuses the 21st club. One at a time per person, so that the limit holds.
create function _require_room_for_club(p_person uuid) returns void
language plpgsql security definer set search_path = public, pg_temp as $$
begin
  perform pg_advisory_xact_lock(hashtext('clubs:' || p_person::text));
  if (select count(*) from club_members m where m.person = p_person and m.state = 'joined') >= 20 then
    raise exception 'too many clubs' using errcode = 'P0429';
  end if;
end;
$$;

create function _club_name(p_name text) returns text
language plpgsql immutable set search_path = public, pg_temp as $$
begin
  if char_length(btrim(coalesce(p_name, ''))) not between 1 and 60 then
    raise exception 'invalid name' using errcode = '22023';
  end if;
  return btrim(p_name);
end;
$$;

create function start_club(p_name text, p_friends uuid[] default '{}') returns bigint
language plpgsql security definer set search_path = public, pg_temp as $$
declare
  me uuid := require_user();
  v_name text := _club_name(p_name);
  v_club bigint;
begin
  if not exists (select 1 from profiles p where p.id = me) then
    raise exception 'no profile' using errcode = 'P0002';
  end if;
  perform _require_room_for_club(me);
  insert into clubs (name) values (v_name) returning id into v_club;
  insert into club_members (club, person, state, organiser, joined_at) values (v_club, me, 'joined', true, now());
  perform invite_to_club(v_club, p_friends);
  return v_club;
end;
$$;

create function answer_club_invitation(p_club bigint, p_join boolean) returns void
language plpgsql security definer set search_path = public, pg_temp as $$
declare
  me uuid := require_user();
begin
  perform 1 from clubs c where c.id = p_club for update;
  if not exists (
    select 1 from club_members m
    where m.club = p_club and m.person = me and m.state = 'invited'
      and (m.invited_by is null or not is_blocked_with(m.invited_by))
  ) then
    raise exception 'club not available' using errcode = 'P0002';
  end if;
  if p_join then
    perform _require_room_for_club(me);
    update club_members m set state = 'joined', joined_at = now() where m.club = p_club and m.person = me;
  else
    update club_members m set state = 'declined', declined_at = now() where m.club = p_club and m.person = me;
  end if;
end;
$$;

create function rename_club(p_club bigint, p_name text) returns void
language plpgsql security definer set search_path = public, pg_temp as $$
begin
  perform _require_member(p_club, true);
  update clubs c set name = _club_name(p_name) where c.id = p_club;
end;
$$;

-- Removes a member, or takes back an open invitation. (The organiser leaves with leave_club.)
create function remove_from_club(p_club bigint, p_person uuid) returns void
language plpgsql security definer set search_path = public, pg_temp as $$
declare
  me uuid;
begin
  perform 1 from clubs c where c.id = p_club for update;
  me := _require_member(p_club, true);
  delete from club_members m where m.club = p_club and m.person = p_person and m.person <> me and m.state <> 'declined';
  if not found then
    raise exception 'not in the club' using errcode = 'P0002';
  end if;
end;
$$;

create function leave_club(p_club bigint, p_delete_notes boolean default false) returns void
language plpgsql security definer set search_path = public, pg_temp as $$
declare
  me uuid;
begin
  perform 1 from clubs c where c.id = p_club for update;
  me := _require_member(p_club);
  if p_delete_notes then
    delete from club_notes n using club_books b where b.id = n.book and b.club = p_club and n.writer = me;
  end if;
  delete from club_members m where m.club = p_club and m.person = me;
end;
$$;

-- Deletes the club, its books and its notes for everyone.
create function close_club(p_club bigint) returns void
language plpgsql security definer set search_path = public, pg_temp as $$
begin
  perform 1 from clubs c where c.id = p_club for update;
  perform _require_member(p_club, true);
  delete from clubs c where c.id = p_club;
end;
$$;

-- Books ---------------------------------------------------------------------------------------

-- False when the club is reading the book or already has it on its list.
create function suggest_club_book(p_club bigint, p_book jsonb) returns boolean
language plpgsql security definer set search_path = public, pg_temp as $$
declare
  me uuid;
  b club_books;
begin
  perform 1 from clubs c where c.id = p_club for update;
  me := _require_member(p_club);
  b := _club_book_from(p_book);
  if exists (select 1 from club_books o where o.club = p_club and o.book_key = b.book_key and o.state <> 'earlier') then
    return false;
  end if;
  if (select count(*) from club_books o where o.club = p_club and o.state = 'suggested') >= 50 then
    raise exception 'too many suggestions' using errcode = 'P0429';
  end if;
  insert into club_books (club, state, book_key, isbn, title, authors, cover_url, pages, blurb, suggested_by)
  values (p_club, 'suggested', b.book_key, b.isbn, b.title, b.authors, b.cover_url, b.pages, b.blurb, me)
  on conflict (club, book_key) where state = 'suggested' do nothing;
  return found;
end;
$$;

-- By whoever suggested it, or the organiser.
create function remove_club_suggestion(p_book bigint) returns void
language plpgsql security definer set search_path = public, pg_temp as $$
declare
  v_club bigint := _club_of_book(p_book);
  me uuid := _require_member(v_club);
begin
  delete from club_books b
  where b.id = p_book and b.state = 'suggested'
    and (b.suggested_by = me
      or exists (select 1 from club_members m where m.club = v_club and m.person = me and m.organiser));
  if not found then
    raise exception 'suggestion not available' using errcode = 'P0002';
  end if;
end;
$$;

-- Starts one of the suggestions, or [p_book] from the organiser's library. The book being read becomes an earlier one.
-- Asking for the book being read changes nothing: a second tap must not send everyone back to the start.
create function start_club_book(p_club bigint, p_suggestion bigint default null, p_book jsonb default null, p_finish date default null)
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

  update club_books o set state = 'earlier', ended_at = now() where o.club = p_club and o.state = 'reading';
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

create function finish_club_book(p_book bigint) returns void
language plpgsql security definer set search_path = public, pg_temp as $$
begin
  perform _require_member(_club_of_book(p_book), true);
  update club_books b set state = 'earlier', ended_at = now() where b.id = p_book and b.state = 'reading';
  if not found then
    raise exception 'not being read' using errcode = 'P0002';
  end if;
end;
$$;

-- Null clears the date. It is only shown: nothing happens when it passes.
create function set_club_finish_date(p_book bigint, p_finish date) returns void
language plpgsql security definer set search_path = public, pg_temp as $$
begin
  perform _require_member(_club_of_book(p_book), true);
  update club_books b set finish_by = p_finish where b.id = p_book and b.state = 'reading';
  if not found then
    raise exception 'not being read' using errcode = 'P0002';
  end if;
end;
$$;

-- Progress ------------------------------------------------------------------------------------

-- The caller has opened the club during this reading and seen that members see their progress. [p_copy] links their
-- copy of the book; without it an earlier link stays.
create function open_club_book(p_book bigint, p_copy text default null) returns void
language plpgsql security definer set search_path = public, pg_temp as $$
declare
  me uuid := _require_member(_club_of_book(p_book));
begin
  if not exists (select 1 from club_books b where b.id = p_book and b.state <> 'suggested') then
    raise exception 'not started' using errcode = 'P0002';
  end if;
  if p_copy is not null
     and not exists (select 1 from library_books l where l.owner = me and l.id = p_copy and not l.deleted) then
    raise exception 'not in your library' using errcode = '22023';
  end if;
  insert into club_readers as r (book, person, copy_id) values (p_book, me, p_copy)
  on conflict (book, person) do update set
    copy_id = coalesce(excluded.copy_id, r.copy_id),
    -- Showing a private book was a choice about that copy.
    show_excluded = r.show_excluded and (excluded.copy_id is null or excluded.copy_id is not distinct from r.copy_id);
end;
$$;

-- Shows (or hides again) the progress of a book marked "Don't share this book", in this club only.
create function show_club_progress(p_book bigint, p_show boolean) returns void
language plpgsql security definer set search_path = public, pg_temp as $$
declare
  me uuid := _require_member(_club_of_book(p_book));
begin
  update club_readers r set show_excluded = coalesce(p_show, false) where r.book = p_book and r.person = me;
  if not found then
    raise exception 'not opened' using errcode = 'P0002';
  end if;
end;
$$;

-- Pages ---------------------------------------------------------------------------------------

-- The caller's clubs and open invitations. Someone only invited gets the name, who invited them and how many are in.
create function my_clubs() returns jsonb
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
      select coalesce(jsonb_agg(jsonb_build_object('id', c.id, 'name', c.name, 'members', c.members, 'title', b.title,
        'mine', case when b.id is not null then _club_progress(b.id, me.id) end) order by c.joined_at, c.id), '[]')
      from me join mine c on c.state = 'joined'
      left join club_books b on b.club = c.id and b.state = 'reading'
    ),
    'invitations', (
      select coalesce(jsonb_agg(jsonb_build_object('id', c.id, 'name', c.name, 'members', c.members, 'inviter', p.display_name)
        order by c.invited_at desc, c.id desc), '[]')
      from mine c
      left join profiles p on p.id = c.invited_by
      where c.state = 'invited' and (c.invited_by is null or not is_blocked_with(c.invited_by))
    ))
  from me;
$$;

create function club_page(p_club bigint) returns jsonb
language plpgsql stable security definer set search_path = public, pg_temp as $$
declare
  me uuid := _require_member(p_club);
  v_organiser boolean;
  v_reading bigint;
begin
  select m.organiser into v_organiser from club_members m where m.club = p_club and m.person = me;
  select b.id into v_reading from club_books b where b.club = p_club and b.state = 'reading';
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
          'progress', case
            when v_reading is null or m.state <> 'joined' then null
            when m.person = me then _club_progress(v_reading, me)
            -- The same answer for a block and for a private book, so that a block isn't given away.
            when is_blocked_with(m.person) or (not r.show_excluded and _club_copy_private(m.person, r.copy_id))
              then jsonb_build_object('kind', 'hidden', 'percent', null)
            else _club_progress(v_reading, m.person)
          end
        ) order by m.state = 'invited', m.joined_at, m.invited_at, m.person)
        from club_members m
        join profiles p on p.id = m.person
        left join club_readers r on r.book = v_reading and r.person = m.person
        where m.club = c.id and (m.state = 'joined' or (m.state = 'invited' and v_organiser))
      ),
      'current', (
        select jsonb_build_object('id', b.id, 'book', _club_book_json(b), 'finish_by', b.finish_by,
          'opened', r.book is not null, 'copy', l.id,
          'excluded', l.id is not null and _club_copy_private(me, l.id),
          'shown', coalesce(r.show_excluded, false), 'mine', _club_progress(b.id, me))
        from club_books b
        left join club_readers r on r.book = b.id and r.person = me
        left join library_books l on l.owner = me and l.id = r.copy_id and not l.deleted
        where b.id = v_reading
      ),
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

revoke all on function _require_member(bigint, boolean), _club_of_book(bigint), _club_book_key(text, text, text),
  _club_book_from(jsonb), _club_book_json(club_books), _club_person(profiles), _club_copy_private(uuid, text),
  _club_progress(bigint, uuid), club_member_gone(), _require_room_for_club(uuid), _club_name(text)
  from public, anon, authenticated;
revoke all on function start_club(text, uuid[]), invite_to_club(bigint, uuid[]), answer_club_invitation(bigint, boolean),
  rename_club(bigint, text), remove_from_club(bigint, uuid), leave_club(bigint, boolean), close_club(bigint),
  suggest_club_book(bigint, jsonb), remove_club_suggestion(bigint), start_club_book(bigint, bigint, jsonb, date),
  finish_club_book(bigint), set_club_finish_date(bigint, date), open_club_book(bigint, text),
  show_club_progress(bigint, boolean), my_clubs(), club_page(bigint) from public, anon;
grant execute on function start_club(text, uuid[]), invite_to_club(bigint, uuid[]), answer_club_invitation(bigint, boolean),
  rename_club(bigint, text), remove_from_club(bigint, uuid), leave_club(bigint, boolean), close_club(bigint),
  suggest_club_book(bigint, jsonb), remove_club_suggestion(bigint), start_club_book(bigint, bigint, jsonb, date),
  finish_club_book(bigint), set_club_finish_date(bigint, date), open_club_book(bigint, text),
  show_club_progress(bigint, boolean), my_clubs(), club_page(bigint) to authenticated;
