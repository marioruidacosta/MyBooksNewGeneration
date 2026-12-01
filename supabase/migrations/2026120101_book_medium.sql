-- Whether a book is a paper one or an ebook, as chosen (null: never chosen; the apps then look for an ebook record).
-- Only a new column: _merge_row and sync_pull read the table's columns, and no community table or function uses it.
alter table library_books
  add column medium text check (medium in ('PAPER', 'EBOOK'));
