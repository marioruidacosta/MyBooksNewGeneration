-- A cover photo another reader shared for a book with this ISBN, the most recently updated, as its path in the public
-- shared-covers bucket: suggested for a copy that has no cover. Only readers the caller may see, as book_score; null
-- when there is none.
create function shared_cover_for(isbn text) returns text
language sql stable security definer set search_path = public as $$
  select b.cover_url
  from shared_books b
  where auth.uid() is not null
    and b.isbn = shared_cover_for.isbn
    and b.owner <> auth.uid()
    and b.cover_url like 'shared-covers/%'
    and can_see_activity_of(b.owner)
  order by b.updated_at desc
  limit 1;
$$;

revoke all on function shared_cover_for(text) from public, anon;
grant execute on function shared_cover_for(text) to authenticated;
