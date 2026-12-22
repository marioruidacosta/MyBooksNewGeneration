-- A finished Brainshelf day can be posted to the community as an activity of its own kind. A new enum value can't be
-- used in the transaction that adds it, so it comes first, on its own; 2026122103 uses it.
alter type activity_kind add value if not exists 'brainshelf_day';
