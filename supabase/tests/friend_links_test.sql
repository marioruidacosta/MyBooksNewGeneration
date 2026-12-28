-- pgTAP tests for the personal invitation link: whoever opens it and accepts becomes a friend at once.
begin;
create extension if not exists pgtap with schema extensions;
select * from no_plan();

insert into auth.users (id, email, aud, role) values
  ('11111111-1111-1111-1111-111111111111', 'ana@test.local', 'authenticated', 'authenticated'),
  ('22222222-2222-2222-2222-222222222222', 'bruno@test.local', 'authenticated', 'authenticated'),
  ('33333333-3333-3333-3333-333333333333', 'carla@test.local', 'authenticated', 'authenticated'),
  ('44444444-4444-4444-4444-444444444444', 'duarte@test.local', 'authenticated', 'authenticated'),
  ('55555555-5555-5555-5555-555555555555', 'eva@test.local', 'authenticated', 'authenticated');
-- Eva has an account and no profile yet.
insert into profiles (id, username, display_name, avatar_path) values
  ('11111111-1111-1111-1111-111111111111', 'ana', 'Ana', '11111111-1111-1111-1111-111111111111/a.jpg'),
  ('22222222-2222-2222-2222-222222222222', 'bruno', 'Bruno', null),
  ('33333333-3333-3333-3333-333333333333', 'carla', 'Carla', null),
  ('44444444-4444-4444-4444-444444444444', 'duarte', 'Duarte', null);

create function pg_temp.act_as(who text) returns void language sql as $$
  select set_config('request.jwt.claims', json_build_object('sub', id::text, 'role', 'authenticated')::text, true)
  from (values ('ana', '11111111-1111-1111-1111-111111111111'), ('bruno', '22222222-2222-2222-2222-222222222222'),
    ('carla', '33333333-3333-3333-3333-333333333333'), ('duarte', '44444444-4444-4444-4444-444444444444'),
    ('eva', '55555555-5555-5555-5555-555555555555')) p (name, id) where name = who;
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
create function pg_temp.kept(name text) returns text language sql as $$ select current_setting('test.' || name); $$;
create function pg_temp.seen(code text) returns text language sql as $$
  select concat_ws('/', display_name, avatar_path is not null, state) from friend_link_person(code);
$$;
-- "ana>bruno accepted link" for each friendship the caller sees.
create function pg_temp.friendships() returns text language sql as $$
  select string_agg(concat_ws(' ', pg_temp.root(format('select username from public.profiles where id = %L', requester)) || '>' ||
    pg_temp.root(format('select username from public.profiles where id = %L', addressee)), status, case when from_link then 'link' end,
    case when responded_at is not null then 'answered' end), ', ' order by addressee) from friendships;
$$;

set local role authenticated;

-- The link --------------------------------------------------------------------------------
select pg_temp.act_as('ana');
select pg_temp.keep('ana', (select code from my_friend_link()));
select ok(pg_temp.kept('ana') ~ '^[A-Za-z0-9]{12}$', 'a link has 12 letters and digits');
select is((select code from my_friend_link()), pg_temp.kept('ana'), 'asking again gives the same link');
select is((select expires_at from my_friend_link()), now() + interval '30 days', 'it works for 30 days');
select pg_temp.act_as('bruno');
select isnt((select code from my_friend_link()), pg_temp.kept('ana'), 'each person has their own');
select throws_ok($$ select * from friend_links $$, '42501', null, 'nobody reads the links directly');

-- Who it is from --------------------------------------------------------------------------
select is(pg_temp.seen(pg_temp.kept('ana')), 'Ana/t/new', 'a guest who is signed in sees who invites them');
select is(pg_temp.seen('nothing12345'), null, 'an unknown link says nothing');
select pg_temp.act_as('ana');
select is(pg_temp.seen(pg_temp.kept('ana')), 'Ana/t/mine', 'one''s own link is recognised');

set local role anon;
select set_config('request.jwt.claims', '{"role":"anon"}', true);
select is(pg_temp.seen(pg_temp.kept('ana')), 'Ana/f/new', 'without an account: the name, and not the picture');
select throws_ok(format('select accept_friend_link(%L)', pg_temp.kept('ana')), '42501', null, 'accepting needs an account');
select throws_ok($$ select * from my_friend_link() $$, '42501', null, 'and so does a link');
set local role authenticated;

-- Accepting ------------------------------------------------------------------------------
select pg_temp.act_as('bruno');
select is(accept_friend_link(pg_temp.kept('ana')), '11111111-1111-1111-1111-111111111111'::uuid, 'accepting says whose friend one is');
select is(pg_temp.friendships(), 'ana>bruno accepted link answered', 'friends at once');
select is(pg_temp.seen(pg_temp.kept('ana')), 'Ana/t/friends', 'then the link says they are friends');
select lives_ok(format('select accept_friend_link(%L)', pg_temp.kept('ana')), 'accepting twice is harmless');
select is(pg_temp.friendships(), 'ana>bruno accepted link answered', 'and changes nothing');

select pg_temp.act_as('ana');
select throws_ok(format('select accept_friend_link(%L)', pg_temp.kept('ana')), '22023', null, 'not with one''s own link');
select throws_ok($$ select accept_friend_link('nothing12345') $$, 'P0002', null, 'nor with an unknown one');

-- A request already waiting, in either direction, becomes the friendship.
select pg_temp.act_as('carla');
select send_friend_request('11111111-1111-1111-1111-111111111111');
select accept_friend_link(pg_temp.kept('ana'));
select is(pg_temp.friendships(), 'ana>carla accepted link answered', 'one''s own request is answered by the link');
select pg_temp.act_as('ana');
select send_friend_request('44444444-4444-4444-4444-444444444444');
select pg_temp.act_as('duarte');
select accept_friend_link(pg_temp.kept('ana'));
select is(pg_temp.friendships(), 'ana>duarte accepted link answered', 'and so is theirs');

-- Friends from before the link keep how and when it began.
select pg_temp.root($$ update public.friendships set from_link = false, responded_at = now() - interval '1 year' where addressee = '44444444-4444-4444-4444-444444444444' $$);
select accept_friend_link(pg_temp.kept('ana'));
select is(pg_temp.friendships(), 'ana>duarte accepted answered', 'an older friendship is left as it was');

select pg_temp.act_as('eva');
select is(pg_temp.seen(pg_temp.kept('ana')), 'Ana/t/new', 'without a profile the link still says who invites');
select throws_ok(format('select accept_friend_link(%L)', pg_temp.kept('ana')), 'P0409', null, 'accepting waits for the profile');
select throws_ok($$ select * from my_friend_link() $$, 'P0409', null, 'and so does a link of one''s own');

-- What the inviter hears -----------------------------------------------------------------
select pg_temp.act_as('ana');
select is((select string_agg(concat_ws('/', kind, username, from_link), ' ' order by username) from community_news(now() - interval '1 day')),
  'accepted/bruno/t accepted/carla/t', 'the news says who came through the link');

-- A new link, an old one, a blocked person -------------------------------------------------
select pg_temp.keep('new', (select code from my_friend_link(true)));
select isnt(pg_temp.kept('new'), pg_temp.kept('ana'), 'a new link is another one');
select pg_temp.act_as('duarte');
delete from friendships;
select is(pg_temp.seen(pg_temp.kept('ana')), null, 'the old link stops working');
select throws_ok(format('select accept_friend_link(%L)', pg_temp.kept('ana')), 'P0002', null, 'for accepting too');
select is(pg_temp.seen(pg_temp.kept('new')), 'Ana/t/new', 'the new one works');

select pg_temp.root($$ update public.friend_links set expires_at = now() - interval '1 minute' where code = '$$ || pg_temp.kept('new') || $$' $$);
select is(pg_temp.seen(pg_temp.kept('new')), null, 'after 30 days a link says nothing');
select throws_ok(format('select accept_friend_link(%L)', pg_temp.kept('new')), 'P0002', null, 'and makes no friends');
select pg_temp.act_as('ana');
select pg_temp.keep('newer', (select code from my_friend_link()));
select isnt(pg_temp.kept('newer'), pg_temp.kept('new'), 'asking after that gives a fresh one');
select is((select expires_at from my_friend_link()), now() + interval '30 days', 'for another 30 days');

select block_user('44444444-4444-4444-4444-444444444444');
select pg_temp.act_as('duarte');
select is(pg_temp.seen(pg_temp.kept('newer')), null, 'someone blocked learns nothing from the link');
select throws_ok(format('select accept_friend_link(%L)', pg_temp.kept('newer')), 'P0002', null, 'and can''t use it');

select pg_temp.root($$ delete from auth.users where email = 'ana@test.local' $$);
select is(pg_temp.root('select count(*)::text from public.friend_links where person = ''11111111-1111-1111-1111-111111111111'''), '0', 'the link goes with the account');

select * from finish();
rollback;
