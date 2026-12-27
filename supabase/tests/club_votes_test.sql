-- pgTAP tests for the votes on a club's suggestions, and for the news the apps notify about.
begin;
create extension if not exists pgtap with schema extensions;
select * from no_plan();

-- Everything here is one transaction, so now() never moves: where order matters, times are set by hand.
insert into auth.users (id, email, aud, role) values
  ('11111111-1111-1111-1111-111111111111', 'ana@test.local', 'authenticated', 'authenticated'),
  ('22222222-2222-2222-2222-222222222222', 'bruno@test.local', 'authenticated', 'authenticated'),
  ('33333333-3333-3333-3333-333333333333', 'carla@test.local', 'authenticated', 'authenticated'),
  ('44444444-4444-4444-4444-444444444444', 'duarte@test.local', 'authenticated', 'authenticated');
insert into profiles (id, username, display_name, avatar_path) values
  ('11111111-1111-1111-1111-111111111111', 'ana', 'Ana', '11111111-1111-1111-1111-111111111111/a.jpg'),
  ('22222222-2222-2222-2222-222222222222', 'bruno', 'Bruno', null),
  ('33333333-3333-3333-3333-333333333333', 'carla', 'Carla', null),
  ('44444444-4444-4444-4444-444444444444', 'duarte', 'Duarte', null);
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
create function pg_temp.book(title text) returns jsonb language sql as $$
  select jsonb_build_object('title', title, 'authors', 'John Williams', 'pages', 288);
$$;
create function pg_temp.friends(variadic who text[]) returns uuid[] language sql as $$
  select array_agg(pg_temp.id_of(w)) from unnest(who) w;
$$;
-- "3-1 like" for the suggestion [title], as the caller sees it: likes, dislikes and the caller's own vote.
create function pg_temp.votes(title text) returns text language sql as $$
  select concat_ws(' ', concat(s ->> 'likes', '-', s ->> 'dislikes'), case (s ->> 'my_vote')::boolean when true then 'like' when false then 'dislike' end)
  from jsonb_array_elements(club_page(pg_temp.kept('c')) -> 'suggestions') s where s -> 'book' ->> 'title' = title;
$$;
create function pg_temp.news(since interval default '1 day') returns text language sql as $$
  select string_agg(concat_ws('/', kind, club_name, person_name, title), ' ' order by at, kind, title) from club_news(now() - since);
$$;
create function pg_temp.vote(book text, liked boolean) returns void language sql as $$ select vote_club_suggestion(pg_temp.kept(book), liked); $$;
create function pg_temp.keep_book(name text, title text) returns void language sql as $$
  select pg_temp.keep(name, pg_temp.root(format('select id from public.club_books where title = %L', title)));
$$;

set local role authenticated;

select pg_temp.act_as('ana');
select pg_temp.keep('c', start_club('Tuesdays', pg_temp.friends('bruno', 'carla', 'duarte'))::text);
select suggest_club_book(pg_temp.kept('c'), pg_temp.book('Emma'));

-- News: the invitation -------------------------------------------------------------------------------------
select is(pg_temp.news(), null, 'news: nothing about what I did myself');
select pg_temp.act_as('bruno');
select is(pg_temp.news(), 'invited/Tuesdays/Ana', 'news_invited: only the invitation, not the club''s books');
select is((select concat_ws(' ', club = pg_temp.kept('c'), person_id = pg_temp.id_of('ana'), avatar_path is not null, book is null) from club_news(now() - interval '1 day')),
  't t t t', 'news_invited: who invited, with their picture');
select answer_club_invitation(pg_temp.kept('c'), true);
select is(pg_temp.news(), null, 'news_suggested: not what was suggested before I joined');
select pg_temp.act_as('carla');
select answer_club_invitation(pg_temp.kept('c'), true);

-- News: a suggested book -----------------------------------------------------------------------------------
select pg_temp.root($$update club_members set joined_at = now() - interval '2 days'$$ || $$ where state = 'joined'$$);
select pg_temp.act_as('bruno');
select suggest_club_book(pg_temp.kept('c'), pg_temp.book('Solaris') || '{"cover_url": "https://covers.openlibrary.org/b/id/1-M.jpg"}');
select pg_temp.keep_book('solaris', 'Solaris');
select pg_temp.keep_book('emma', 'Emma');
select is(pg_temp.news(), 'suggested/Tuesdays/Ana/Emma', 'news_suggested: by someone else, never my own');
select pg_temp.act_as('ana');
select is(pg_temp.news(), 'suggested/Tuesdays/Bruno/Solaris', 'news_suggested: the organiser too');
select is((select concat_ws(' ', book = pg_temp.kept('solaris'), authors, cover_url is not null) from club_news(now() - interval '1 day')),
  't John Williams t', 'news_suggested: which book, with what its cover needs');
select is(pg_temp.news('0'), null, 'news_suggested: only since the asked time');
select pg_temp.act_as('duarte');
select is(pg_temp.news(), 'invited/Tuesdays/Ana', 'news_suggested: not to someone only invited');
select pg_temp.act_as('carla');
select is(pg_temp.news(), 'suggested/Tuesdays/Ana/Emma suggested/Tuesdays/Bruno/Solaris', 'news_suggested: every one');
select pg_temp.root(format('insert into blocks (blocker, blocked) values (%L, %L)', pg_temp.id_of('bruno'), pg_temp.id_of('carla')));
select is(pg_temp.news(), 'suggested/Tuesdays/Ana/Emma', 'news_suggested: not from someone blocked');
select pg_temp.root('delete from blocks');

-- Votes ----------------------------------------------------------------------------------------------------
select is(pg_temp.votes('Solaris'), '0-0', 'votes: none yet');
select pg_temp.vote('solaris', true);
select is(pg_temp.votes('Solaris'), '1-0 like', 'votes: a like');
select pg_temp.vote('solaris', true);
select is(pg_temp.votes('Solaris'), '1-0 like', 'votes: the same one twice counts once');
select pg_temp.vote('solaris', false);
select is(pg_temp.votes('Solaris'), '0-1 dislike', 'votes: changed');
select pg_temp.vote('solaris', null);
select is(pg_temp.votes('Solaris'), '0-0', 'votes: taken back');
select pg_temp.vote('solaris', null);
select is(pg_temp.votes('Solaris'), '0-0', 'votes: nothing to take back');
select pg_temp.vote('solaris', true);
select pg_temp.vote('emma', false);
select pg_temp.act_as('bruno');
select is(pg_temp.votes('Solaris'), '1-0', 'votes: others see the total, not whose it is');
select is((select string_agg(k, ',' order by k) from jsonb_object_keys(club_page(pg_temp.kept('c')) -> 'suggestions' -> 0) k), 'book,by,dislikes,id,likes,my_vote', 'votes: nobody is named');
select throws_ok($$select pg_temp.vote('solaris', true)$$, 'P0002', null, 'votes_refused: on my own suggestion');
select pg_temp.vote('emma', true);
select is(pg_temp.votes('Emma'), '1-1 like', 'votes: both kinds');
select pg_temp.act_as('ana');
select is(pg_temp.votes('Emma'), '1-1', 'votes: the organiser sees the totals');
select throws_ok($$select pg_temp.vote('solaris', true)$$, 'P0002', null, 'votes_refused: the organiser, who chooses');
select pg_temp.act_as('duarte');
select throws_ok($$select pg_temp.vote('solaris', true)$$, 'P0002', null, 'votes_refused: someone only invited');
select throws_ok($$select vote_club_suggestion(0, true)$$, 'P0002', null, 'votes_refused: no such book');

-- Someone who left no longer counts.
select pg_temp.act_as('carla');
select leave_club(pg_temp.kept('c'));
select pg_temp.act_as('ana');
select is(pg_temp.votes('Emma'), '1-0', 'votes: without those who left');
select is(pg_temp.root(format('select count(*) from club_votes where person = %L', pg_temp.id_of('carla'))), '0', 'votes: who comes back starts from nothing');
-- Someone who became the organiser chooses, and no longer votes.
select pg_temp.root(format('update club_members set organiser = false where person = %L', pg_temp.id_of('ana')));
select pg_temp.root(format('update club_members set organiser = true where person = %L', pg_temp.id_of('bruno')));
select is(pg_temp.votes('Emma'), '0-0', 'votes: without the organiser''s');
select pg_temp.root(format('update club_members set organiser = false where person = %L', pg_temp.id_of('bruno')));
select pg_temp.root(format('update club_members set organiser = true where person = %L', pg_temp.id_of('ana')));

-- News: a reading starts ------------------------------------------------------------------------------------
select start_club_book(pg_temp.kept('c'), pg_temp.kept('solaris'));
select is(pg_temp.news(), null, 'news_started: not to who started it, and the suggestion is over');
select pg_temp.act_as('bruno');
select throws_ok($$select pg_temp.vote('solaris', true)$$, 'P0002', null, 'votes_refused: a book being read');
select is(pg_temp.news(), 'started/Tuesdays/Ana/Solaris suggested/Tuesdays/Ana/Emma', 'news_started: to the others');
select is((select concat_ws(' ', book = pg_temp.kept('solaris'), authors, cover_url is not null) from club_news(now() - interval '1 day') where kind = 'started'),
  't John Williams t', 'news_started: which book, with what its cover needs');

-- Closed ----------------------------------------------------------------------------------------------------
select throws_ok($$select * from club_votes$$, '42501', null, 'closed: the table');
reset role;
set local role anon;
select throws_ok($$select vote_club_suggestion(1, true)$$, '42501', null, 'anon_refused: a vote');
select throws_ok($$select * from club_news(now())$$, '42501', null, 'anon_refused: news');

reset role;
select * from finish();
rollback;
