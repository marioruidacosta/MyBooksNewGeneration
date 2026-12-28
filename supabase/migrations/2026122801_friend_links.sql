-- A personal invitation link: whoever opens it and accepts becomes a friend at once. One link per person, for 30 days;
-- a new one turns the old one off. Nobody reads the table: only the functions below do.

create table friend_links (
  person uuid primary key references profiles (id) on delete cascade,
  code text not null unique,
  created_at timestamptz not null default now(),
  expires_at timestamptz not null default now() + interval '30 days'
);
alter table friend_links enable row level security;
revoke all on friend_links from public, anon, authenticated;

-- How a friendship began, so that the inviter sees who came through the link.
alter table friendships add column from_link boolean not null default false;

-- 12 letters and digits from 72 random bits: too many to guess. No signs, which a chat may leave out of a link's end.
create function _friend_code() returns text
language sql volatile set search_path = public, pg_temp as $$
  select translate(encode(substring(b from 1 for 6) || substring(b from 11 for 3), 'base64'), '+/', 'pS')
  from (select uuid_send(gen_random_uuid())) r (b);
$$;

-- The caller's link; made when there is none that still works, or when a [fresh] one is asked for.
create function my_friend_link(fresh boolean default false)
returns table (code text, expires_at timestamptz)
language plpgsql security definer set search_path = public, pg_temp as $$
#variable_conflict use_column
declare
  me uuid := require_user();
begin
  if not exists (select 1 from profiles p where p.id = me) then
    raise exception 'no profile yet' using errcode = 'P0409';
  end if;
  insert into friend_links as l (person, code) values (me, _friend_code())
  on conflict (person) do update
    set code = excluded.code, created_at = excluded.created_at, expires_at = excluded.expires_at
    where my_friend_link.fresh or l.expires_at <= now();
  return query select l.code, l.expires_at from friend_links l where l.person = me;
end;
$$;

-- Who a link is from; no row when it doesn't work (any more), or for someone blocked. Works without an account, and
-- then gives only the name. [state] is `mine`, `friends` or `new`.
create function friend_link_person(p_code text)
returns table (display_name text, avatar_path text, state text)
language sql stable security definer set search_path = public, pg_temp as $$
  select p.display_name,
    case when auth.uid() is not null then p.avatar_path end,
    case
      when p.id = auth.uid() then 'mine'
      when exists (select 1 from friendships f where f.status = 'accepted'
        and ((f.requester = p.id and f.addressee = auth.uid()) or (f.requester = auth.uid() and f.addressee = p.id))) then 'friends'
      else 'new'
    end
  from friend_links l join profiles p on p.id = l.person
  where l.code = p_code and l.expires_at > now() and not is_blocked_with(p.id);
$$;

-- Makes the caller and the link's owner friends; whose link it was. A request waiting in either direction is answered
-- by it, and people who are friends already stay as they were.
create function accept_friend_link(p_code text) returns uuid
language plpgsql security definer set search_path = public, pg_temp as $$
declare
  me uuid := require_user();
  host uuid;
begin
  select l.person into host from friend_links l where l.code = p_code and l.expires_at > now();
  if host is null or is_blocked_with(host) then
    raise exception 'link not available' using errcode = 'P0002';
  end if;
  if host = me then
    raise exception 'cannot befriend yourself' using errcode = '22023';
  end if;
  if not exists (select 1 from profiles p where p.id = me) then
    raise exception 'no profile yet' using errcode = 'P0409';
  end if;
  insert into friendships as f (requester, addressee, status, responded_at, from_link)
  values (host, me, 'accepted', now(), true)
  on conflict ((least(requester, addressee)), (greatest(requester, addressee))) do update
    set requester = excluded.requester, addressee = excluded.addressee, status = 'accepted', responded_at = now(), from_link = true
    where f.status = 'pending';
  return host;
end;
$$;

-- As before, and says which friends came through the link: they never answered a request.
drop function community_news(timestamptz);
create function community_news(since timestamptz)
returns table (kind text, person_id uuid, username text, display_name text, avatar_path text,
  activity_id bigint, activity_kind activity_kind, title text, review_year int, at timestamptz, from_link boolean)
language sql stable security definer set search_path = public, pg_temp as $$
  select 'like', p.id, p.username, p.display_name, p.avatar_path, a.id, a.kind, b.title, a.year, l.created_at, false
  from likes l
  join activities a on a.id = l.activity
  join profiles p on p.id = l.liker
  left join shared_books b on b.id = a.book
  where a.actor = auth.uid() and l.liker <> auth.uid() and l.created_at > community_news.since
    and not is_blocked_with(p.id)
  union all
  select 'accepted', p.id, p.username, p.display_name, p.avatar_path, null, null, null, null, f.responded_at, f.from_link
  from friendships f
  join profiles p on p.id = f.addressee
  where f.requester = auth.uid() and f.status = 'accepted' and f.responded_at > community_news.since
    and not is_blocked_with(p.id)
  order by 10 desc
  limit 100;
$$;

revoke all on function _friend_code(), my_friend_link(boolean), friend_link_person(text), accept_friend_link(text),
  community_news(timestamptz) from public, anon, authenticated;
grant execute on function my_friend_link(boolean), accept_friend_link(text), community_news(timestamptz) to authenticated;
grant execute on function friend_link_person(text) to anon, authenticated;
