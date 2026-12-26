-- Security and speed fixes from the audit of 2026-12-26. Works with the apps already installed.

-- 1. People search: an email now matches only when it is typed in full (owner's decision, 2026-12-26; since 2026-12-19
-- any part of it matched, so typing a domain listed its users and an address could be guessed letter by letter).
-- Names and @usernames still match in part.
create or replace function search_profiles(query text, max int default 20) returns setof profiles
-- unaccent is given its dictionary by name: with this function's search_path it couldn't find it by itself.
language sql stable security definer set search_path = public as $$
  with q as (
    select ltrim(trim(search_profiles.query), '@') as text
  ), p as (
    select q.text,
           '%' || replace(replace(replace(extensions.unaccent('extensions.unaccent'::regdictionary, lower(q.text)), '\', '\\'), '%', '\%'), '_', '\_') || '%'
             as pattern
    from q
  )
  select pr.* from profiles pr
  cross join p
  left join auth.users u on u.id = pr.id
  where char_length(p.text) >= 2
    and pr.id <> auth.uid()
    and not is_blocked_with(pr.id)
    and (extensions.unaccent('extensions.unaccent'::regdictionary, lower(pr.username)) like p.pattern
      or extensions.unaccent('extensions.unaccent'::regdictionary, lower(pr.display_name)) like p.pattern
      or lower(u.email) = lower(p.text))
  order by (pr.username ilike p.text || '%') desc, pr.username
  limit least(greatest(search_profiles.max, 1), 50);
$$;

-- 2. The published year card is made by the app and drawn on other people's screens, so the server keeps only what a
-- card can hold: covers from the addresses allowed_cover_url() knows, 3 favourites, 24 covers, and numbers an app can
-- draw (a 13th month or a goal of 0 stopped the Android app). A value that doesn't fit is dropped, not the card.

-- [value] when it is a whole number from [low] to [high].
create function card_number(value jsonb, low int, high int) returns int
language sql immutable set search_path = public as $$
  select case when jsonb_typeof(value) = 'number' then
    case when value::numeric between low and high and value::numeric = trunc(value::numeric) then value::int end
  end;
$$;

create function card_text(value jsonb) returns text
language sql immutable set search_path = public as $$
  select case when jsonb_typeof(value) = 'string' then left(value #>> '{}', 500) end;
$$;

-- A book of the card; null when it has no title.
create function card_book(book jsonb) returns jsonb
language sql immutable set search_path = public as $$
  select case when card_text(book -> 'title') is not null then jsonb_build_object(
    'title', card_text(book -> 'title'),
    'cover', allowed_cover_url(book ->> 'cover'),
    'rating', card_number(book -> 'rating', 1, 5),
    'pages', card_number(book -> 'pages', 0, 1000000),
    'bookId', null)
  end;
$$;

-- The first [max] books of a list, in their order.
create function card_books(books jsonb, max int) returns jsonb
language sql immutable set search_path = public as $$
  select coalesce(jsonb_agg(b.book order by b.n), '[]'::jsonb)
  from (
    select card_book(e.value) as book, e.n
    from jsonb_array_elements(case when jsonb_typeof(books) = 'array' then books else '[]'::jsonb end) with ordinality e(value, n)
    where e.n <= card_books.max
  ) b
  where b.book is not null;
$$;

create function clean_year_card(card_year int, card jsonb) returns jsonb
language sql immutable set search_path = public as $$
  select jsonb_build_object(
    'v', 1,
    'year', card_year,
    'books', coalesce(card_number(card -> 'books', 0, 1000000), 0),
    'pages', coalesce(card_number(card -> 'pages', 0, 1000000000), 0),
    'average', case when jsonb_typeof(card -> 'average') = 'number' then
      case when (card -> 'average')::numeric between 0 and 5 then card -> 'average' end end,
    'goal', card_number(card -> 'goal', 1, 1000000),
    'favourites', card_books(card -> 'favourites', 3),
    'longest', card_book(card -> 'longest'),
    'shortest', card_book(card -> 'shortest'),
    'busiestMonth', case when card_number(card #> '{busiestMonth,month}', 1, 12) is not null then jsonb_build_object(
      'month', card_number(card #> '{busiestMonth,month}', 1, 12),
      'books', coalesce(card_number(card #> '{busiestMonth,books}', 0, 1000000), 0)) end,
    'topAuthor', case when card_text(card #> '{topAuthor,name}') is not null then jsonb_build_object(
      'name', card_text(card #> '{topAuthor,name}'),
      'books', coalesce(card_number(card #> '{topAuthor,books}', 0, 1000000), 0)) end,
    'first', card_text(card -> 'first'),
    'latest', card_text(card -> 'latest'),
    'mosaic', card_books(card -> 'mosaic', 24));
$$;

revoke all on function card_number(jsonb, int, int), card_text(jsonb), card_book(jsonb), card_books(jsonb, int),
  clean_year_card(int, jsonb) from public, anon, authenticated;

create or replace function publish_year_review(p_year int, p_summary jsonb) returns bigint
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
  if jsonb_typeof(p_summary) is distinct from 'object' then
    raise exception 'summary must be an object' using errcode = '22023';
  end if;
  -- A card of a later version has fields this function doesn't know: it needs its own migration.
  if p_summary -> 'v' is distinct from '1'::jsonb then
    raise exception 'unknown card version' using errcode = '22023';
  end if;
  insert into activities (actor, kind, year, summary)
  values (me, 'year_review', p_year, clean_year_card(p_year, p_summary))
  on conflict (actor, year) where kind = 'year_review'
  do update set summary = excluded.summary, created_at = now()
  returning id into v_id;
  return v_id;
end;
$$;

-- The cards already published.
update activities set summary = clean_year_card(year, summary)
where kind = 'year_review' and summary is distinct from clean_year_card(year, summary);

-- 3. The scores, reviews and covers of a book are looked up by its ISBN, which had an index only for well-rated books.
create index shared_books_isbn on shared_books (isbn);
