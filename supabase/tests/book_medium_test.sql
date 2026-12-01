-- pgTAP tests for Paper or Ebook: it syncs like any field, takes only its two values, and stays out of what is shared.
begin;
create extension if not exists pgtap with schema extensions;
select * from no_plan();

insert into auth.users (id, email, aud, role) values
  ('11111111-1111-1111-1111-111111111111', 'ana@test.local', 'authenticated', 'authenticated');

create function pg_temp.act_as(uid uuid) returns void language sql as $$
  select set_config('request.jwt.claims', json_build_object('sub', uid::text, 'role', 'authenticated')::text, true);
$$;
create function pg_temp.pulled(field text) returns text language sql as $$
  select sync_pull(0) -> 'rows' -> 0 -> 'fields' ->> field;
$$;

set local role authenticated;
select pg_temp.act_as('11111111-1111-1111-1111-111111111111');

select sync_push('[{"table":"books","id":"b1","fields":{"title":"Stoner"},"times":{"title":100}}]');
select is(pg_temp.pulled('medium'), null, 'a book never chosen has none');

select sync_push('[{"table":"books","id":"b1","fields":{"medium":"EBOOK"},"times":{"medium":100}}]');
select is(pg_temp.pulled('medium'), 'EBOOK', 'the choice comes back on pull');

select sync_push('[{"table":"books","id":"b1","fields":{"medium":"PAPER"},"times":{"medium":50}}]');
select is(pg_temp.pulled('medium'), 'EBOOK', 'an older choice does not win');

select sync_push('[{"table":"books","id":"b1","fields":{"medium":"PAPER"},"times":{"medium":200}}]');
select is(pg_temp.pulled('medium'), 'PAPER', 'a newer choice wins');

select is(
  sync_push('[{"table":"books","id":"b1","fields":{"medium":"CD"},"times":{"medium":300}}]') -> 'set_aside' -> 0 ->> 'id',
  'b1', 'any other value is set aside');
select is(pg_temp.pulled('medium'), 'PAPER', 'the refused value changes nothing');

reset role;
select hasnt_column('public', 'shared_books', 'medium', 'the choice is never part of a shared book');

select * from finish();
rollback;
