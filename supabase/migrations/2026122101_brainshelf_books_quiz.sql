-- Brainshelf Books Quiz (docs/superpowers/specs/2026-12-20-brainshelf-arcade-and-quiz-design.md): a sixth daily
-- kind. Only the puzzles.kind check changes; attempts reference puzzles, and the streak counts each day's own
-- puzzles, so days stored with five kinds keep working.

alter table brainshelf.puzzles drop constraint puzzles_kind_check;
alter table brainshelf.puzzles add constraint puzzles_kind_check
  check (kind in ('secret_rule', 'glyph', 'bridge', 'first_line', 'shelf_order', 'books_quiz'));
