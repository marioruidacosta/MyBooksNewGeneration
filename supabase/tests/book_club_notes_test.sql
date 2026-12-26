-- pgTAP tests for the notes of book clubs: a note opens when the reader reaches its point, and until then nothing but
-- its point leaves the server.
begin;
create extension if not exists pgtap with schema extensions;
select * from no_plan();

-- Everything here is one transaction, so now() never moves: where order matters, times are set by hand.
insert into auth.users (id, email, aud, role) values
  ('11111111-1111-1111-1111-111111111111', 'ana@test.local', 'authenticated', 'authenticated'),
  ('22222222-2222-2222-2222-222222222222', 'bruno@test.local', 'authenticated', 'authenticated'),
  ('33333333-3333-3333-3333-333333333333', 'carla@test.local', 'authenticated', 'authenticated'),
  ('44444444-4444-4444-4444-444444444444', 'duarte@test.local', 'authenticated', 'authenticated'),
  ('55555555-5555-5555-5555-555555555555', 'eva@test.local', 'authenticated', 'authenticated');
insert into profiles (id, username, display_name) values
  ('11111111-1111-1111-1111-111111111111', 'ana', 'Ana'),
  ('22222222-2222-2222-2222-222222222222', 'bruno', 'Bruno'),
  ('33333333-3333-3333-3333-333333333333', 'carla', 'Carla'),
  ('44444444-4444-4444-4444-444444444444', 'duarte', 'Duarte'),
  ('55555555-5555-5555-5555-555555555555', 'eva', 'Eva');
insert into friendships (requester, addressee, status)
  select '11111111-1111-1111-1111-111111111111', id, 'accepted' from profiles where username in ('bruno', 'carla', 'duarte');

create function pg_temp.id_of(who text) returns uuid language sql security definer as $$
  select id from public.profiles where username = who;
$$;
create function pg_temp.act_as(who text) returns void language sql as $$
  select set_config('request.jwt.claims', json_build_object('sub', pg_temp.id_of(who)::text, 'role', 'authenticated')::text, true);
$$;
-- Runs [q] past the closed tables: only to prepare or look at what the apps can't.
create function pg_temp.root(q text) returns text language plpgsql security definer as $$
declare r text;
begin
  if q ~* '^\s*select' then execute q into r; else execute q; end if;
  return r;
end;
$$;
create function pg_temp.keep(name text, value text) returns void language sql as $$ select set_config('test.' || name, value, true); $$;
create function pg_temp.kept(name text) returns bigint language sql as $$ select current_setting('test.' || name)::bigint; $$;
create function pg_temp.reads(who text, status text, percent int default null, page int default null, pages int default null)
returns void language sql security definer as $$
  insert into public.library_books (owner, id, title, status, progress_percent, current_page, page_count)
  values (pg_temp.id_of(who), who || '-copy', 'Stoner', status, percent, page, pages)
  on conflict (owner, id) do update set status = excluded.status, progress_percent = excluded.progress_percent,
    current_page = excluded.current_page, page_count = excluded.page_count;
$$;
-- The notes the caller can read, as "point:body" with replies in brackets.
create function pg_temp.notes() returns text language sql as $$
  select string_agg(concat(n ->> 'point', ':', n ->> 'body',
    (select '[' || string_agg(r ->> 'body', ',' order by o) || ']' from jsonb_array_elements(n -> 'replies') with ordinality x(r, o))), ' ' order by i)
  from jsonb_array_elements(club_notes_of(pg_temp.kept('book')) -> 'notes') with ordinality y(n, i);
$$;
create function pg_temp.ahead() returns text language sql as $$ select (club_notes_of(pg_temp.kept('book')) -> 'ahead')::text; $$;
-- "kind club person title notes" for each piece of news.
create function pg_temp.news(since interval default '1 day') returns text language sql as $$
  select string_agg(concat_ws('/', kind, club_name, person_name, title, notes), ' ' order by kind) from club_news(now() - since);
$$;

set local role authenticated;
select pg_temp.act_as('ana');
select pg_temp.keep('club', start_club('Tuesday', array[pg_temp.id_of('bruno'), pg_temp.id_of('carla'), pg_temp.id_of('duarte')])::text);

-- News: invitations and new readings -------------------------------------------------------------
select pg_temp.act_as('bruno');
select is(pg_temp.news(), 'invited/Tuesday/Ana', 'news_invited');
select is(pg_temp.news('0 days'), null, 'news_invited: only after the last check');
select pg_temp.root($$insert into blocks (blocker, blocked) values (pg_temp.id_of('ana'), pg_temp.id_of('bruno'))$$);
select is(pg_temp.news(), null, 'news_invited: not from someone blocked');
select pg_temp.root('delete from blocks');
select answer_club_invitation(pg_temp.kept('club'), true);
select is(pg_temp.news(), null, 'news_invited: answered');
select pg_temp.act_as('carla');
select answer_club_invitation(pg_temp.kept('club'), true);
select pg_temp.root($$update club_members set joined_at = now() - interval '10 days' where state = 'joined'$$);

select pg_temp.act_as('ana');
select pg_temp.keep('book', start_club_book(pg_temp.kept('club'), p_book => '{"title": "Stoner", "authors": "John Williams"}')::text);
select is(pg_temp.news(), null, 'news_started: not to the organiser who started it');
select pg_temp.act_as('bruno');
select is(pg_temp.news(), 'started/Tuesday/Ana/Stoner', 'news_started');
select is(pg_temp.news('0 days'), null, 'news_started: only after the last check');
select pg_temp.root($$insert into blocks (blocker, blocked) values (pg_temp.id_of('bruno'), pg_temp.id_of('ana'))$$);
select is(pg_temp.news(), null, 'news_started: not from someone blocked');
select pg_temp.root('delete from blocks');
select pg_temp.act_as('duarte');
select is(pg_temp.news(), 'invited/Tuesday/Ana', 'news_started: not to someone only invited');
-- From here on the start of the book is old news.
select pg_temp.root($$update club_books set started_at = now() - interval '9 days'$$);

-- Reading ------------------------------------------------------------------------------------------
select pg_temp.act_as('ana');
select throws_ok($$select add_club_note(pg_temp.kept('book'), 1, 'x')$$, '22023', null, 'not_ahead: nobody starts ahead of the beginning');
select lives_ok($$select delete_club_note(add_club_note(pg_temp.kept('book'), 0, 'Before starting'))$$, 'point 0: also before opening the book');
select pg_temp.reads('ana', 'READ');
select open_club_book(pg_temp.kept('book'), 'ana-copy');
select pg_temp.keep('n55', add_club_note(pg_temp.kept('book'), 55, 'SECRET')::text);
select is(pg_temp.notes(), '55:SECRET', 'own: the writer sees it');

select pg_temp.act_as('bruno');
select pg_temp.reads('bruno', 'READING', 47);
select open_club_book(pg_temp.kept('book'), 'bruno-copy');
select is(pg_temp.notes(), null, 'hidden: not in the notes');
select is(pg_temp.ahead(), '[55]', 'hidden: only its point');
select is(club_notes_of(pg_temp.kept('book')) ->> 'point', '47', 'hidden: his own point');
select ok(club_notes_of(pg_temp.kept('book'))::text not like '%SECRET%', 'hidden: not its text');
select ok(club_notes_of(pg_temp.kept('book'))::text not like '%11111111-%', 'hidden: not its writer');
select is(pg_temp.news(), null, 'news_notes: a hidden note is never counted');
select throws_ok($$select reply_to_club_note(pg_temp.kept('n55'), 'x')$$, 'P0002', null, 'reply_hidden_note');
select throws_ok($$select add_club_note(pg_temp.kept('book'), 48, 'x')$$, '22023', null, 'not_ahead: adding');
select throws_ok($$select add_club_note(pg_temp.kept('book'), -1, 'x')$$, '22023', null, 'point: below 0');
select throws_ok($$select add_club_note(pg_temp.kept('book'), null, 'x')$$, '22023', null, 'point: none');
select throws_ok($$select add_club_note(pg_temp.kept('book'), 47, ' ')$$, '22023', null, 'lengths: 0 characters');
select throws_ok($$select add_club_note(pg_temp.kept('book'), 47, repeat('x', 1001))$$, '22023', null, 'lengths: 1001 characters');
select pg_temp.keep('n47', add_club_note(pg_temp.kept('book'), 47, 'forty-seven')::text);
select throws_ok($$select edit_club_note(pg_temp.kept('n47'), 'forty-seven', 48)$$, '22023', null, 'not_ahead: moving');
select throws_ok($$select edit_club_note(pg_temp.kept('n47'), '')$$, '22023', null, 'lengths: an edit too');

select pg_temp.reads('bruno', 'READING', 55);
select is(pg_temp.notes(), '47:forty-seven 55:SECRET', 'at_point: open, in the order of the book');
select is(pg_temp.ahead(), '[]', 'at_point: nothing ahead');
select is(pg_temp.news(), 'notes/Tuesday/1', 'news_notes: a note passed by reading on');
select pg_temp.reads('bruno', 'READING', 50);
select is(pg_temp.notes(), '47:forty-seven', 'at_point: hidden again after going back');
select pg_temp.reads('bruno', 'READING', 20);
select is(pg_temp.notes(), '47:forty-seven', 'own: also after going back');
select lives_ok($$select edit_club_note(pg_temp.kept('n47'), 'forty-seven')$$, 'own: its text can be edited without moving it');
select lives_ok($$select edit_club_note(pg_temp.kept('n47'), 'forty-seven', 47)$$, 'own: or sent with the point it had');

-- Finished and stopped --------------------------------------------------------------------------------
select pg_temp.reads('bruno', 'READ');
select is(pg_temp.notes(), '47:forty-seven 55:SECRET', 'finished_sees_all');
select pg_temp.reads('bruno', 'READING', 40);
select show_all_club_notes(pg_temp.kept('book'));
select is(pg_temp.ahead(), '[55]', 'show_all_limits: nothing while reading');
select pg_temp.reads('bruno', 'DID_NOT_FINISH', 40);
select is(pg_temp.notes(), '47:forty-seven 55:SECRET', 'show_all_club_notes opens every note');
select is(club_notes_of(pg_temp.kept('book')) ->> 'show_all', 'true', 'show_all_club_notes: says so');
select throws_ok($$select add_club_note(pg_temp.kept('book'), 41, 'x')$$, '22023', null, 'show_all_limits: writing keeps the real point');
select pg_temp.reads('bruno', 'READING', 40);
select is(pg_temp.ahead(), '[55]', 'show_all_limits: hidden again when reading again');
select pg_temp.act_as('carla');
select throws_ok($$select show_all_club_notes(pg_temp.kept('book'))$$, 'P0002', null, 'show_all: not before opening the book');
select pg_temp.reads('carla', 'DID_NOT_FINISH', 40);
select open_club_book(pg_temp.kept('book'), 'carla-copy');
select is(pg_temp.ahead(), '[47, 55]', 'stopped keeps 40');
select is(club_notes_of(pg_temp.kept('book')) ->> 'show_all', 'false', 'stopped: not every note');
select pg_temp.reads('carla', 'READING', null, 120, null);
select is(club_notes_of(pg_temp.kept('book')) ->> 'point', '0', 'unknown_percent: point 0');
select is(club_notes_of(pg_temp.kept('book')) ->> 'percent_known', 'false', 'unknown_percent: the app can ask for it');
select pg_temp.reads('carla', 'TO_READ');
select is(club_notes_of(pg_temp.kept('book')) ->> 'percent_known', 'true', 'unknown_percent: not when it isn''t started');
select pg_temp.reads('carla', 'READING', null, 150, 300);
select is(club_notes_of(pg_temp.kept('book')) ->> 'point', '50', 'point: from the pages');
-- A private book counts with its real progress; only the others don't see it.
select pg_temp.root($$insert into library_prefs (owner, id, value) values (pg_temp.id_of('carla'), 'share_excluded.carla-copy', '1')$$);
select is(club_notes_of(pg_temp.kept('book')) ->> 'point', '50', 'point: a private book too');

-- Replies ----------------------------------------------------------------------------------------------
select pg_temp.keep('r2', reply_to_club_note(pg_temp.kept('n47'), 'second')::text);
select pg_temp.keep('r1', reply_to_club_note(pg_temp.kept('n47'), 'first')::text);
select pg_temp.root(format('update club_notes set created_at = now() - interval ''1 minute'' where id = %s', pg_temp.kept('r1')));
select is(pg_temp.notes(), '47:forty-seven[first,second]', 'replies_with_note: oldest first');
select throws_ok($$select reply_to_club_note(pg_temp.kept('r1'), 'x')$$, '22023', null, 'reply: only one level');
select throws_ok($$select edit_club_note(pg_temp.kept('r1'), 'x', 10)$$, '22023', null, 'reply: has no point of its own');
select throws_ok($$select reply_to_club_note(pg_temp.kept('n47'), repeat('x', 1001))$$, '22023', null, 'lengths: replies too');
select pg_temp.act_as('bruno');
select pg_temp.reads('bruno', 'READING', 46);
select is(pg_temp.notes(), '47:forty-seven[first,second]', 'own: with its replies');
select pg_temp.act_as('ana');
select pg_temp.keep('n47b', add_club_note(pg_temp.kept('book'), 47, 'earlier')::text);
select pg_temp.root(format('update club_notes set created_at = now() - interval ''1 hour'' where id = %s', pg_temp.kept('n47b')));
select is(pg_temp.notes(), '47:earlier 47:forty-seven[first,second] 55:SECRET', 'order: by point, then by date');
select pg_temp.act_as('bruno');
select ok(club_notes_of(pg_temp.kept('book'))::text not like '%earlier%', 'replies_with_note: at 46 he sees only his own');
select throws_ok($$select reply_to_club_note(pg_temp.kept('n47b'), 'x')$$, 'P0002', null, 'reply_hidden_note: at 46');
-- A note or reply he can't see answers exactly like one that doesn't exist.
select pg_temp.act_as('carla');
select pg_temp.keep('hidden_reply', reply_to_club_note(pg_temp.kept('n47b'), 'to a hidden note')::text);
select pg_temp.act_as('bruno');
select throws_ok(q, 'P0002', 'club not available', 'hidden_is_missing: ' || q) from unnest(array[
  $$select reply_to_club_note(-1, 'x')$$, $$select reply_to_club_note(pg_temp.kept('n47b'), 'x')$$,
  $$select reply_to_club_note(pg_temp.kept('hidden_reply'), 'x')$$, $$select edit_club_note(-1, 'x')$$,
  $$select edit_club_note(pg_temp.kept('n47b'), 'x')$$, $$select delete_club_note(pg_temp.kept('n47b'))$$]) q;
select pg_temp.act_as('carla');
select delete_club_note(pg_temp.kept('hidden_reply'));
select pg_temp.act_as('bruno');

-- News about notes ----------------------------------------------------------------------------------------
select pg_temp.reads('bruno', 'READING', 50);
select is(pg_temp.news(), 'notes/Tuesday/3', 'news_notes: a note and two replies by others');
select is((select count(*) from club_news(now()) where kind = 'notes'), 1::bigint, 'news_notes: one row, until he looks');
select mark_club_notes_seen(pg_temp.kept('book'));
select is(pg_temp.news(), null, 'news_notes: none after looking');
select pg_temp.reads('bruno', 'READING', 60);
select is(pg_temp.news(), 'notes/Tuesday/1', 'news_notes: the one passed since');
select pg_temp.root($$update club_readers set seen_at = now() - interval '1 hour' where person = pg_temp.id_of('bruno')$$);
select pg_temp.reads('bruno', 'READING', 50);
select is(pg_temp.news(), 'notes/Tuesday/2', 'news_notes: what was written since');
select mark_club_notes_seen(pg_temp.kept('book'));
select pg_temp.reads('bruno', 'DID_NOT_FINISH', 40);
select is(pg_temp.news(), 'notes/Tuesday/1', 'news_notes: with every note open, the one he hasn''t seen');
select mark_club_notes_seen(pg_temp.kept('book'));
select is(pg_temp.news(), null, 'news_notes: with every note open, none after looking');
select pg_temp.reads('bruno', 'READING', 50);
select pg_temp.act_as('ana');
select is(pg_temp.news(), 'notes/Tuesday/3', 'news_notes: never one''s own');

-- Blocks -----------------------------------------------------------------------------------------------------
select pg_temp.act_as('carla');
select block_user(pg_temp.id_of('ana'));
select is(pg_temp.notes(), '47:forty-seven[first,second]', 'blocked: notes hidden');
select is(pg_temp.ahead(), '[]', 'blocked: and not counted');
select throws_ok($$select reply_to_club_note(pg_temp.kept('n47b'), 'x')$$, 'P0002', null, 'blocked: no replies to them');
select pg_temp.act_as('ana');
select throws_ok($$select reply_to_club_note(pg_temp.kept('r1'), 'x')$$, 'P0002', 'club not available', 'blocked: their reply answers like none');
select is(pg_temp.notes(), '47:earlier 47:forty-seven 55:SECRET', 'blocked: replies hidden, the other way too');
select is(pg_temp.news(), 'notes/Tuesday/1', 'blocked: no news of them');
select pg_temp.act_as('bruno');
select is(pg_temp.notes(), '47:earlier 47:forty-seven[first,second]', 'blocked: the others see both');
select pg_temp.root('delete from blocks');

-- Editing and deleting ------------------------------------------------------------------------------------------
select edit_club_note(pg_temp.kept('n47'), '  forty-five  ', 45);
select is(pg_temp.notes(), '45:forty-five[first,second] 47:earlier', 'edit: the text and the point');
select is(club_notes_of(pg_temp.kept('book')) -> 'notes' -> 0 ->> 'edited', 'true', 'edit: says edited');
select is(club_notes_of(pg_temp.kept('book')) -> 'notes' -> 1 ->> 'edited', 'false', 'edit: the others don''t');
select is(club_notes_of(pg_temp.kept('book')) -> 'notes' -> 0 -> 'writer' ->> 'username', 'bruno', 'notes: who wrote it');
select throws_ok($$select edit_club_note(pg_temp.kept('n47b'), 'mine now')$$, 'P0002', null, 'edit: only one''s own');
select throws_ok($$select delete_club_note(pg_temp.kept('r1'))$$, 'P0002', null, 'delete: only one''s own');
select pg_temp.act_as('carla');
select edit_club_note(pg_temp.kept('r2'), 'second, again');
select delete_club_note(pg_temp.kept('r1'));
select is(pg_temp.notes(), '45:forty-five[second, again] 47:earlier', 'edit_delete: replies');
select pg_temp.act_as('ana');
select throws_ok($$select edit_club_note(pg_temp.kept('n47'), 'mine now')$$, 'P0002', null, 'edit: the organiser edits none of the others');
select delete_club_note(pg_temp.kept('n47'));
select is(pg_temp.notes(), '47:earlier 55:SECRET', 'delete: the organiser deletes any');
select is(pg_temp.root('select count(*) from club_notes where reply_to is not null'), '0', 'delete: with its replies');

-- Reports ----------------------------------------------------------------------------------------------------------
select pg_temp.keep('long', add_club_note(pg_temp.kept('book'), 1, repeat('y', 1000))::text);
select pg_temp.act_as('bruno');
insert into reports (reporter, reported, reason, club_note) values
  (pg_temp.id_of('bruno'), pg_temp.id_of('ana'), 'other', pg_temp.kept('long')),
  (pg_temp.id_of('bruno'), pg_temp.id_of('carla'), 'other', pg_temp.kept('long'));
insert into reports (reporter, reported, reason, details) values (pg_temp.id_of('bruno'), pg_temp.id_of('ana'), 'spam', 'no note');
select pg_temp.act_as('ana');
select delete_club_note(pg_temp.kept('long'));
select is(pg_temp.root($$select concat_ws(' ', char_length(reported_note), club_note is null, reported_username) from reports where reported = pg_temp.id_of('ana') and reason = 'other'$$),
  '1000 t ana', 'report: the whole note is kept, also after it is deleted');
select is(pg_temp.root($$select concat_ws(' ', reported_note is null, reported_username) from reports where reported = pg_temp.id_of('carla')$$),
  't carla', 'report: not a note by someone else');
select is(pg_temp.root($$select concat_ws(' ', reported_note is null, reported_username, details) from reports where reason = 'spam'$$),
  't ana no note', 'report: without a note, as before');
select throws_ok($$insert into reports (reporter, reported, reason, reported_note) values (pg_temp.id_of('ana'), pg_temp.id_of('bruno'), 'other', 'made up')$$,
  '42501', null, 'report: the text comes from the server');

-- Earlier books, the daily limit, leaving ----------------------------------------------------------------------------
select finish_club_book(pg_temp.kept('book'));
select pg_temp.act_as('bruno');
select is(pg_temp.notes(), '47:earlier', 'earlier_book: reading');
select pg_temp.keep('late', add_club_note(pg_temp.kept('book'), 50, 'late')::text);
select is(pg_temp.notes(), '47:earlier 50:late', 'earlier_book: writing');
select pg_temp.act_as('carla');
select reply_to_club_note(pg_temp.kept('late'), 'from Carla');
select suggest_club_book(pg_temp.kept('club'), '{"title": "Emma"}');
select pg_temp.keep('emma', club_page(pg_temp.kept('club')) -> 'suggestions' -> 0 ->> 'id');
select throws_ok($$select add_club_note(pg_temp.kept('emma'), 0, 'x')$$, 'P0002', null, 'suggestion: has no notes');
select throws_ok($$select club_notes_of(pg_temp.kept('emma'))$$, 'P0002', null, 'suggestion: has no notes to read');
select pg_temp.root(format($$insert into club_notes (book, writer, point, body) select %s, %L, 0, 'n' from generate_series(1, 98)$$, pg_temp.kept('book'), pg_temp.id_of('carla')));
select lives_ok($$select add_club_note(pg_temp.kept('book'), 0, 'the 100th')$$, 'hundred: the 100th');
select throws_ok($$select add_club_note(pg_temp.kept('book'), 0, 'x')$$, 'P0429', null, 'hundred: the 101st note');
select throws_ok($$select reply_to_club_note(pg_temp.kept('late'), 'x')$$, 'P0429', null, 'hundred: the 101st reply');
select pg_temp.root($$update club_notes set created_at = now() - interval '25 hours' where body = 'n'$$);
select lives_ok($$select delete_club_note(add_club_note(pg_temp.kept('book'), 0, 'x'))$$, 'hundred: a day later');
select leave_club(pg_temp.kept('club'), true);
select is(pg_temp.root('select count(*) from club_notes where writer = pg_temp.id_of(''carla'')'), '0', 'leave_delete: her notes and replies go');
select pg_temp.act_as('bruno');
select leave_club(pg_temp.kept('club'));
select is(pg_temp.news(), null, 'leave: no more news');
select pg_temp.act_as('ana');
select is(pg_temp.notes(), '47:earlier 50:late 55:SECRET', 'leave_keep: his notes stay');

-- Outsiders: someone who left, someone only invited, a stranger ----------------------------------------------------------
-- One column: the test reader doesn't see a result that follows another column.
select concat(pg_temp.act_as(who), throws_ok(q, 'P0002', null, 'outsiders: ' || who || ': ' || q))
from unnest(array['bruno', 'duarte', 'eva']) who, unnest(array[
  $$select club_notes_of(pg_temp.kept('book'))$$, $$select club_notes_of(-1)$$,
  $$select add_club_note(pg_temp.kept('book'), 0, 'x')$$, $$select reply_to_club_note(pg_temp.kept('late'), 'x')$$,
  $$select edit_club_note(pg_temp.kept('late'), 'x')$$, $$select delete_club_note(pg_temp.kept('late'))$$, $$select delete_club_note(-1)$$,
  $$select show_all_club_notes(pg_temp.kept('book'))$$, $$select mark_club_notes_seen(pg_temp.kept('book'))$$]) q;
select throws_ok(format('select _club_point(%s, %L)', pg_temp.kept('book'), pg_temp.id_of('ana')), '42501', null, 'closed: the inner functions');

reset role;
set local role anon;
select throws_ok($$select club_notes_of(1)$$, '42501', null, 'anon_refused: notes');
select throws_ok($$select * from club_news(now())$$, '42501', null, 'anon_refused: news');

reset role;
select * from finish();
rollback;
