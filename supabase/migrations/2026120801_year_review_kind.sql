-- A year in review can be published to the community as an activity of its own kind. A new enum value can't be used
-- in the transaction that adds it, so it comes first, on its own; 2026120802 uses it.
alter type activity_kind add value if not exists 'year_review';
