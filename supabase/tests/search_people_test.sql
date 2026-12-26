-- pgTAP tests for people search by name, @username or full email (2026121901_search_people_email.sql,
-- 2026122601_audit_fixes.sql).
begin;
create extension if not exists pgtap with schema extensions;
select plan(14);

insert into auth.users (id, email, aud, role) values
  ('a1a1a1a1-0000-0000-0000-000000000001', 'ze@test.local', 'authenticated', 'authenticated'),
  ('a1a1a1a1-0000-0000-0000-000000000002', 'Mario.Costa@Example.pt', 'authenticated', 'authenticated'),
  ('a1a1a1a1-0000-0000-0000-000000000003', 'ana.silva@gmail.com', 'authenticated', 'authenticated');
insert into profiles (id, username, display_name) values
  ('a1a1a1a1-0000-0000-0000-000000000001', 'ze_s', 'Zé'),
  ('a1a1a1a1-0000-0000-0000-000000000002', 'mcosta', 'Mário Costa'),
  ('a1a1a1a1-0000-0000-0000-000000000003', 'anas', 'Ana Silva');

create function pg_temp.act_as(uid uuid) returns void language sql as $$
  select set_config('request.jwt.claims', json_build_object('sub', uid::text, 'role', 'authenticated')::text, true);
$$;
select pg_temp.act_as('a1a1a1a1-0000-0000-0000-000000000001');

select results_eq($$select username from search_profiles('mario')$$, array['mcosta'], 'a name is found without its accents');
select results_eq($$select username from search_profiles('MÁRIO c')$$, array['mcosta'], 'case and accents are ignored');
select results_eq($$select username from search_profiles('@mcos')$$, array['mcosta'], 'a leading @ is dropped');
select results_eq($$select username from search_profiles(' ana.silva@gmail.com ')$$, array['anas'], 'a full email finds its owner');
select results_eq($$select username from search_profiles('mario.costa@EXAMPLE.pt')$$, array['mcosta'], 'emails match in any case');
select is_empty($$select 1 from search_profiles('silva@gm')$$, 'part of an email finds nobody');
select is_empty($$select 1 from search_profiles('gmail.com')$$, 'a domain finds nobody');
select is_empty($$select 1 from search_profiles('ana.silva@gmail.co')$$, 'one letter short finds nobody');
select is_empty($$select 1 from search_profiles('%@gmail.com')$$, 'a wildcard in an email is taken as text');
select is_empty($$select 1 from search_profiles('%%')$$, 'wildcards are taken as text');
select is_empty($$select 1 from search_profiles('ze@test.local')$$, 'your own email does not find you');
select hasnt_column('public', 'profiles', 'email', 'results carry no email');
select block_user('a1a1a1a1-0000-0000-0000-000000000003');
select is_empty($$select 1 from search_profiles('ana.silva@gmail.com')$$, 'a blocked person is not found by email');
select is_empty($$select 1 from search_profiles('@a')$$, 'two characters are needed after the @');

select * from finish();
rollback;
