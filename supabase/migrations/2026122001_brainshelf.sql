-- Brainshelf inside Libravio (docs/superpowers/specs/2026-12-20-brainshelf-in-libravio-design.md).
-- The daily puzzles, attempts and Bridge word graph from the old Brainshelf project, in their own schema. Nothing
-- here alters a Libravio table, function or policy. Clients never touch the brainshelf schema: the
-- brainshelf-play Edge Function, the generator and the loader use the service role; the board and stats reach the
-- tables only through the security definer functions at the end. "Today" is always the UTC date.

create schema brainshelf;
revoke all on schema brainshelf from public, anon, authenticated;
grant usage on schema brainshelf to service_role;

create table brainshelf.puzzles (
  date date not null,
  kind text not null check (kind in ('secret_rule', 'glyph', 'bridge', 'first_line', 'shelf_order')),
  difficulty int not null check (difficulty between 1 and 7),
  public jsonb not null,
  secret jsonb not null,
  created_at timestamptz not null default now(),
  primary key (date, kind)
);

create table brainshelf.attempts (
  user_id uuid not null references auth.users on delete cascade,
  date date not null,
  kind text not null,
  practice boolean not null,
  status text not null default 'playing' check (status in ('playing', 'solved', 'failed', 'gave_up')),
  state jsonb not null default '{}',
  hint_used boolean not null default false,
  score int not null default 0 check (score between 0 and 100),
  version int not null default 0,
  started_at timestamptz not null default now(),
  finished_at timestamptz,
  primary key (user_id, date, kind),
  foreign key (date, kind) references brainshelf.puzzles
);
create index attempts_today_board_idx on brainshelf.attempts (date) where practice = false;

create table brainshelf.bridge_words (word text primary key);

create table brainshelf.bridge_links (
  a text not null references brainshelf.bridge_words,
  b text not null references brainshelf.bridge_words,
  primary key (a, b),
  check (a < b)
);
create index bridge_links_b_idx on brainshelf.bridge_links (b);

alter table brainshelf.puzzles enable row level security;
alter table brainshelf.attempts enable row level security;
alter table brainshelf.bridge_words enable row level security;
alter table brainshelf.bridge_links enable row level security;
-- No policies: only the service role (which bypasses RLS) and the functions below read or write.

revoke all on all tables in schema brainshelf from public, anon, authenticated;
grant all on all tables in schema brainshelf to service_role;
alter default privileges in schema brainshelf grant all on tables to service_role;

-- Current and best streak per user. A streak day is a UTC date where the finished non-practice attempts cover every
-- puzzle stored for that date. The current streak ends today, or yesterday if today is not complete yet.
create function brainshelf.streaks_for(p_users uuid[]) returns table (user_id uuid, current_streak int, best_streak int)
language sql stable security definer set search_path = brainshelf, pg_temp as $$
  with days as (
    select a.user_id, a.date from brainshelf.attempts a
    where not a.practice and a.status in ('solved', 'failed', 'gave_up')
      and (p_users is null or a.user_id = any (p_users))
    group by a.user_id, a.date
    having count(distinct a.kind) = (select count(*) from brainshelf.puzzles p where p.date = a.date)
  ), grouped as (
    select d.user_id, d.date, d.date - (row_number() over (partition by d.user_id order by d.date))::int as grp from days d
  ), islands as (
    select g.user_id, max(g.date) as last_day, count(*)::int as len from grouped g group by g.user_id, g.grp
  )
  select i.user_id,
    coalesce(max(i.len) filter (where i.last_day >= (now() at time zone 'utc')::date - 1), 0)::int,
    max(i.len)::int
  from islands i group by i.user_id;
$$;

-- One board as the caller may see it. p_today true = today's scores, false = all time. A player is on it when they
-- have a Libravio community profile the caller may see (their own, a public one, or a friend's) and neither has
-- blocked the other. Ranks count only those rows. The caller's own row is added when it falls outside p_limit.
create function public.brainshelf_board_rows(p_today boolean, p_limit int)
returns table (rank int, user_id uuid, username text, display_name text, avatar_path text, score int, streak int, is_me boolean)
language sql stable security definer set search_path = public, pg_temp as $$
  with me as (select public.require_user() as uid),
  totals as (
    select a.user_id, sum(a.score)::int as score from brainshelf.attempts a
    where not a.practice and (not p_today or a.date = (now() at time zone 'utc')::date)
    group by a.user_id
  ), eligible as (
    select t.user_id, t.score, p.username, p.display_name, p.avatar_path
    from totals t
    cross join me
    join public.profiles p on p.id = t.user_id
    where (t.user_id = me.uid or p.visibility = 'public' or public.are_friends(me.uid, t.user_id))
      and not public.is_blocked_with(t.user_id)
  ), ranked as (
    select e.*, rank() over (order by e.score desc)::int as rk,
      row_number() over (order by e.score desc, e.user_id) as rn
    from eligible e
  ), picked as (
    select r.* from ranked r, me where r.rn <= p_limit or r.user_id = me.uid
  ), st as (
    select s.* from brainshelf.streaks_for(coalesce((select array_agg(pk.user_id) from picked pk), '{}')) s
  )
  select pk.rk, pk.user_id, pk.username, pk.display_name, pk.avatar_path, pk.score,
    coalesce(st.current_streak, 0), pk.user_id = me.uid
  from picked pk
  cross join me
  left join st on st.user_id = pk.user_id
  order by pk.rn;
$$;

create function public.brainshelf_board_today(p_limit int default 50)
returns table (rank int, user_id uuid, username text, display_name text, avatar_path text, score int, streak int, is_me boolean)
language sql stable security definer set search_path = public, pg_temp as $$
  select * from public.brainshelf_board_rows(true, least(greatest(coalesce(p_limit, 50), 1), 100));
$$;

create function public.brainshelf_board_all_time(p_limit int default 50)
returns table (rank int, user_id uuid, username text, display_name text, avatar_path text, score int, streak int, is_me boolean)
language sql stable security definer set search_path = public, pg_temp as $$
  select * from public.brainshelf_board_rows(false, least(greatest(coalesce(p_limit, 50), 1), 100));
$$;

-- The caller's own numbers. Without a community profile they get numbers but null ranks (they are on no board).
create function public.brainshelf_my_stats()
returns table (today_score int, total int, current_streak int, best_streak int, today_rank int, all_time_rank int)
language sql stable security definer set search_path = public, pg_temp as $$
  with me as (select public.require_user() as uid)
  select
    coalesce((select sum(a.score) from brainshelf.attempts a, me
      where a.user_id = me.uid and not a.practice and a.date = (now() at time zone 'utc')::date), 0)::int,
    coalesce((select sum(a.score) from brainshelf.attempts a, me where a.user_id = me.uid and not a.practice), 0)::int,
    coalesce((select s.current_streak from me, brainshelf.streaks_for(array[me.uid]) s), 0),
    coalesce((select s.best_streak from me, brainshelf.streaks_for(array[me.uid]) s), 0),
    (select b.rank from public.brainshelf_board_rows(true, 2147483647) b where b.is_me),
    (select b.rank from public.brainshelf_board_rows(false, 2147483647) b where b.is_me);
$$;

revoke execute on function brainshelf.streaks_for(uuid[]), public.brainshelf_board_rows(boolean, int),
  public.brainshelf_board_today(int), public.brainshelf_board_all_time(int), public.brainshelf_my_stats()
  from public, anon, authenticated;
grant execute on function public.brainshelf_board_today(int), public.brainshelf_board_all_time(int),
  public.brainshelf_my_stats() to authenticated;
grant execute on all functions in schema brainshelf to service_role;
