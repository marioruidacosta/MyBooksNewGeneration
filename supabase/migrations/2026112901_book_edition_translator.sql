-- A book's edition as printed ("1ª ed") and its translators (names, comma-separated).
-- Only new columns: _merge_row and sync_pull read the table's columns, and no community table or function uses them.
alter table library_books
  add column edition text check (char_length(edition) <= 100),
  add column translator text check (char_length(translator) <= 200);
