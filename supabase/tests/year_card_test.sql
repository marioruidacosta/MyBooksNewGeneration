-- pgTAP tests for the published year card (2026122601_audit_fixes.sql): what the server keeps of a card.
begin;
create extension if not exists pgtap with schema extensions;
select * from no_plan();

insert into auth.users (id, email, aud, role) values
  ('22222222-2222-2222-2222-222222222222', 'bruno@test.local', 'authenticated', 'authenticated');
insert into profiles (id, username, display_name) values
  ('22222222-2222-2222-2222-222222222222', 'bruno', 'Bruno');
select set_config('request.jwt.claims', '{"sub":"22222222-2222-2222-2222-222222222222","role":"authenticated"}', true);

create function pg_temp.published(card jsonb) returns jsonb language plpgsql as $$
begin
  perform publish_year_review(2026, card);
  return (select a.summary from activities a where a.kind = 'year_review' and a.year = 2026);
end;
$$;
create function pg_temp.a_book(title text, cover text, rating int default 5) returns jsonb language sql as $$
  select jsonb_build_object('title', title, 'cover', cover, 'rating', rating, 'pages', 300, 'bookId', null);
$$;
create function pg_temp.a_card(over jsonb default '{}') returns jsonb language sql as $$
  select jsonb_build_object('v', 1, 'year', 2026, 'books', 2, 'pages', 600, 'average', 4.5, 'goal', 10,
    'favourites', jsonb_build_array(pg_temp.a_book('Stoner', 'https://covers.openlibrary.org/b/id/1-L.jpg')),
    'longest', pg_temp.a_book('Ulysses', 'shared-covers/22222222-2222-2222-2222-222222222222/33333333-3333-3333-3333-333333333333.jpg', null),
    'shortest', null, 'busiestMonth', '{"month":12,"books":2}'::jsonb, 'topAuthor', '{"name":"José Saramago","books":2}'::jsonb,
    'first', 'Stoner', 'latest', 'Ulysses',
    'mosaic', jsonb_build_array(pg_temp.a_book('Stoner', null), pg_temp.a_book('Ulysses', 'https://books.google.com/x', null))) || over;
$$;

select is(pg_temp.published(pg_temp.a_card()), pg_temp.a_card(), 'a card the apps make is kept as it is');

select is(pg_temp.published(pg_temp.a_card('{"busiestMonth":{"month":13,"books":2}}')) -> 'busiestMonth', 'null'::jsonb, 'a 13th month is dropped');
select is(pg_temp.published(pg_temp.a_card('{"busiestMonth":{"month":0,"books":2}}')) -> 'busiestMonth', 'null'::jsonb, 'a month 0 is dropped');
select is(pg_temp.published(pg_temp.a_card('{"busiestMonth":{"month":1.5,"books":2}}')) -> 'busiestMonth', 'null'::jsonb, 'half a month is dropped');
select is(pg_temp.published(pg_temp.a_card('{"busiestMonth":"March"}')) -> 'busiestMonth', 'null'::jsonb, 'a month that is a word is dropped');
select is(pg_temp.published(pg_temp.a_card('{"goal":0}')) -> 'goal', 'null'::jsonb, 'a goal of 0 is dropped');
select is(pg_temp.published(pg_temp.a_card('{"goal":1e30}')) -> 'goal', 'null'::jsonb, 'a goal no app can read is dropped');
select is(pg_temp.published(pg_temp.a_card('{"average":99}')) -> 'average', 'null'::jsonb, 'an average over 5 is dropped');
select is(pg_temp.published(pg_temp.a_card('{"year":1999}')) -> 'year', '2026'::jsonb, 'the card is for the year it is published as');
select is(
  pg_temp.published(pg_temp.a_card(jsonb_build_object('favourites', jsonb_build_array(pg_temp.a_book('A', null, 9))))) #> '{favourites,0,rating}',
  'null'::jsonb, 'a rating over 5 is dropped');

select is(
  pg_temp.published(pg_temp.a_card(jsonb_build_object('mosaic', jsonb_build_array(
    pg_temp.a_book('A', 'https://tracker.example/a.gif'), pg_temp.a_book('B', 'https://covers.openlibrary.org.evil.example/b.jpg'),
    pg_temp.a_book('C', 'shared-covers/../avatars/c.jpg'), pg_temp.a_book('D', 'https://covers.openlibrary.org/d.jpg'))))) -> 'mosaic',
  jsonb_build_array(pg_temp.a_book('A', null), pg_temp.a_book('B', null), pg_temp.a_book('C', null), pg_temp.a_book('D', 'https://covers.openlibrary.org/d.jpg')),
  'covers from other addresses are dropped, their books stay');
select is(
  pg_temp.published(pg_temp.a_card(jsonb_build_object('longest', pg_temp.a_book('A', 'https://tracker.example/a.gif')))) #> '{longest,cover}',
  'null'::jsonb, 'also on the longest book');

create temp table many as
  select jsonb_agg(pg_temp.a_book('Book ' || n, null) order by n) as books from generate_series(1, 900) n;
select is(jsonb_array_length(pg_temp.published(pg_temp.a_card(jsonb_build_object('mosaic', (select books from many) ))) -> 'mosaic'), 24, 'at most 24 covers');
select is(pg_temp.published(pg_temp.a_card(jsonb_build_object('mosaic', (select books from many)))) #>> '{mosaic,23,title}', 'Book 24', 'the first 24, in order');
select is(jsonb_array_length(pg_temp.published(pg_temp.a_card(jsonb_build_object('favourites', (select books from many)))) -> 'favourites'), 3, 'at most 3 favourites');
select is(pg_temp.published(pg_temp.a_card('{"mosaic":[7,null,{"cover":null}],"favourites":"none"}')) -> 'mosaic', '[]'::jsonb, 'what is not a book is dropped');

select throws_ok($$select publish_year_review(2026, '{"v":2}')$$, '22023', null, 'a card of another version is refused');
select throws_ok($$select publish_year_review(2026, '[]')$$, '22023', null, 'a card that is no object is refused');

select is(has_function_privilege('authenticated', 'clean_year_card(int, jsonb)', 'execute'), false, 'the cleaning is the server''s own');
select has_index('public', 'shared_books', 'shared_books_isbn', array['isbn'], 'books are found by ISBN without reading them all');

select * from finish();
rollback;
