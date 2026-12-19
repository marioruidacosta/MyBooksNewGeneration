-- People search: by name, @username or email, any part of each, accents and case ignored.
-- A leading "@" is dropped (people type "@mario"). The email is matched on the server only: search_profiles still
-- returns profiles, which have no email, so nobody's address is ever sent to another user.
-- Owner's decision (2026-12-19): any part of the email matches, as for names; typing a domain finds its users.

create extension if not exists unaccent with schema extensions;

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
      or lower(coalesce(u.email, '')) like p.pattern)
  order by (pr.username ilike p.text || '%') desc, pr.username
  limit least(greatest(search_profiles.max, 1), 50);
$$;
