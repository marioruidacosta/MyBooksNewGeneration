-- One activity, as feed_v2() shows it, for a notification that opens it (a like on it). Only when the person may see
-- the actor's activity, as for any entry; otherwise no row.
create function activity_entry_v2(p_id bigint)
returns table (id bigint, kind activity_kind, rating int, progress int, created_at timestamptz,
  actor_id uuid, username text, display_name text, avatar_path text,
  book_id uuid, isbn text, title text, authors text, cover_url text, review text,
  like_count int, liked_by_me boolean, book_blurb text, book_pages int, book_current_page int,
  review_year int, review_summary jsonb)
language sql stable security definer set search_path = public as $$
  select e.id, e.kind, e.rating, e.progress, e.created_at, e.actor_id, e.username, e.display_name, e.avatar_path,
         e.book_id, e.isbn, e.title, e.authors, e.cover_url, e.review, e.like_count, e.liked_by_me,
         e.blurb, e.pages, e.current_page, e.review_year, e.review_summary
  from activity_entries_v2 e
  where e.id = activity_entry_v2.p_id
    and can_see_activity_of(e.actor_id);
$$;

revoke all on function activity_entry_v2(bigint) from public, anon;
grant execute on function activity_entry_v2(bigint) to authenticated;
