-- Automatic checks for the schema and the access rules (#50, #51).
-- Run it after all migrations (0001, 0002, 0003).
--
-- How to run: Supabase dashboard -> SQL Editor -> New query -> paste this whole file -> Run.
-- The result is a table with one row per check (PASS or FAIL).
--
-- The script creates two fake users (A and B) and test rows, acts as each of them the same way
-- the app does (role "authenticated" + their user id), and deletes everything at the end
-- (deleting the two users removes all their rows). If anything breaks halfway, the whole run
-- is rolled back, so nothing is left behind either way.

drop table if exists rls_test_results;
create temp table rls_test_results (n serial, check_name text, result text);

do $$
declare
  a constant uuid := 'aaaaaaaa-0000-4000-8000-00000000000a';
  b constant uuid := 'bbbbbbbb-0000-4000-8000-00000000000b';
  results text[] := '{}';   -- "PASS|name" or "FAIL|name", written to the table at the end
  ok boolean;
  cnt int;
  t text;

begin
  delete from auth.users where id in (a, b);              -- leftovers from an older run
  insert into auth.users (id) values (a), (b);

  ---------------------------------------------------------------- user A
  perform set_config('request.jwt.claim.sub', a::text, true);
  perform set_config('request.jwt.claims', json_build_object('sub', a, 'role', 'authenticated')::text, true);
  set local role authenticated;

  insert into public.recipes (id, title, prep_time_minutes, calories, instructions, category, updated_at, is_public)
  values ('test-public', 'Public', 10, 100, 'step', 'Test', 100, true),
         ('test-private', 'Private', 10, 100, 'step', 'Test', 100, false);
  insert into public.ingredients (id, recipe_id, position, name, quantity, unit)
  values ('test-ing-1', 'test-public', 0, 'flour', 250, 'g'),
         ('test-ing-2', 'test-private', 0, 'salt', null, null);
  insert into public.meal_plan_entries (id, epoch_day, slot, recipe_id, updated_at)
  values ('test-meal-1', 20000, 'LUNCH', 'test-private', 100);

  select count(*) into cnt from public.recipes where owner_id = a;
  results := results || (case when cnt = 2 then 'PASS' else 'FAIL' end || '|A creates and reads own recipes');

  begin
    insert into public.meal_plan_entries (id, epoch_day, slot, recipe_id, updated_at)
    values ('test-meal-2', 20000, 'LUNCH', 'test-public', 100);
    results := results || 'FAIL|only one meal per slot'::text;
  exception when unique_violation then
    results := results || 'PASS|only one meal per slot'::text;
  end;

  update public.meal_plan_entries set is_deleted = true, updated_at = 200 where id = 'test-meal-1';
  insert into public.meal_plan_entries (id, epoch_day, slot, recipe_id, updated_at)
  values ('test-meal-2', 20000, 'LUNCH', 'test-public', 200);
  results := results || 'PASS|a deleted meal frees its slot'::text;

  -- last write wins
  update public.recipes set title = 'older', updated_at = 50 where id = 'test-public';
  select title into t from public.recipes where owner_id = a and id = 'test-public';
  results := results || (case when t = 'Public' then 'PASS' else 'FAIL' end || '|an older update is ignored');

  update public.recipes set title = 'same time', updated_at = 100 where id = 'test-public';
  select title into t from public.recipes where owner_id = a and id = 'test-public';
  results := results || (case when t = 'Public' then 'PASS' else 'FAIL' end || '|on the same updated_at the server row is kept');

  update public.recipes set title = 'Public v2', updated_at = 150 where id = 'test-public';
  select title into t from public.recipes where owner_id = a and id = 'test-public';
  results := results || (case when t = 'Public v2' then 'PASS' else 'FAIL' end || '|a newer update is applied');

  insert into public.recipes (id, title, prep_time_minutes, calories, instructions, category, updated_at, is_public)
  values ('test-public', 'old upsert', 10, 100, 'step', 'Test', 120, true)
  on conflict (id) do update set title = excluded.title, updated_at = excluded.updated_at;
  select title into t from public.recipes where owner_id = a and id = 'test-public';
  results := results || (case when t = 'Public v2' then 'PASS' else 'FAIL' end || '|an older upsert (sync worker) is ignored');

  ---------------------------------------------------------------- user B
  perform set_config('request.jwt.claim.sub', b::text, true);
  perform set_config('request.jwt.claims', json_build_object('sub', b, 'role', 'authenticated')::text, true);

  select count(*) into cnt from public.recipes where owner_id = a;
  select count(*) filter (where id = 'test-public') = 1 and count(*) = 1 into ok from public.recipes where owner_id = a;
  results := results || (case when ok then 'PASS' else 'FAIL' end || '|B sees only the public recipe of A');

  select count(*) into cnt from public.ingredients where owner_id = a;
  results := results || (case when cnt = 1 then 'PASS' else 'FAIL' end || '|B sees only the ingredients of the public recipe');

  select count(*) into cnt from public.meal_plan_entries where owner_id = a;
  results := results || (case when cnt = 0 then 'PASS' else 'FAIL' end || '|B does not see the meal plan of A');

  update public.recipes set title = 'hacked', updated_at = 999 where owner_id = a;
  delete from public.recipes where owner_id = a;
  delete from public.ingredients where owner_id = a;
  perform set_config('request.jwt.claim.sub', a::text, true);
  select count(*) into cnt from public.recipes where owner_id = a and title <> 'hacked';
  select cnt = 2 and (select count(*) from public.ingredients where owner_id = a) = 2 into ok;
  results := results || (case when ok then 'PASS' else 'FAIL' end || '|B cannot change or delete rows of A');
  perform set_config('request.jwt.claim.sub', b::text, true);

  begin
    insert into public.recipes (owner_id, id, title, prep_time_minutes, calories, instructions, category, updated_at)
    values (a, 'test-fake', 'Fake', 1, 1, 'step', 'Test', 1);
    results := results || 'FAIL|B cannot create rows in the name of A'::text;
  exception when insufficient_privilege then
    results := results || 'PASS|B cannot create rows in the name of A'::text;
  end;

  begin
    insert into public.recipes (id, title, prep_time_minutes, calories, instructions, category, updated_at)
    values ('test-public', 'B own recipe, same id', 5, 5, 'step', 'Test', 1);
    results := results || 'FAIL|a recipe id is unique across users'::text;
  exception when unique_violation then
    results := results || 'PASS|a recipe id is unique across users'::text;
  end;

  begin
    insert into public.ingredients (id, recipe_id, position, name)
    values ('test-ing-b', 'test-public', 1, 'sugar');
    results := results || 'FAIL|B cannot add ingredients to a recipe of A'::text;
  exception when insufficient_privilege then
    results := results || 'PASS|B cannot add ingredients to a recipe of A'::text;
  end;

  begin
    insert into public.meal_plan_entries (id, epoch_day, slot, recipe_id, updated_at)
    values ('test-meal-b', 20000, 'DINNER', 'test-public', 100);
    results := results || 'FAIL|B cannot plan a meal with a recipe of A'::text;
  exception when insufficient_privilege then
    results := results || 'PASS|B cannot plan a meal with a recipe of A'::text;
  end;

  insert into public.favorites (recipe_id, is_favorite, updated_at)
  values ('test-public', true, 100);
  results := results || 'PASS|B can favorite a public recipe of A'::text;

  begin
    insert into public.favorites (recipe_id, is_favorite, updated_at)
    values ('test-private', true, 100);
    results := results || 'FAIL|B cannot favorite a private recipe of A'::text;
  exception when insufficient_privilege then
    results := results || 'PASS|B cannot favorite a private recipe of A'::text;
  end;

  begin
    update public.favorites set recipe_id = 'test-private', updated_at = 300 where user_id = b;
    results := results || 'FAIL|B cannot move a favorite onto a private recipe'::text;
  exception when insufficient_privilege then
    results := results || 'PASS|B cannot move a favorite onto a private recipe'::text;
  end;

  insert into public.profiles (display_name) values ('Tester B');

  ---------------------------------------------------------------- user A again
  perform set_config('request.jwt.claim.sub', a::text, true);
  perform set_config('request.jwt.claims', json_build_object('sub', a, 'role', 'authenticated')::text, true);

  select display_name into t from public.profiles where id = b;
  results := results || (case when t = 'Tester B' then 'PASS' else 'FAIL' end || '|A can read the display name of B');

  update public.profiles set display_name = 'hacked' where id = b;
  select display_name into t from public.profiles where id = b;
  results := results || (case when t = 'Tester B' then 'PASS' else 'FAIL' end || '|A cannot change the profile of B');

  select count(*) into cnt from public.favorites where user_id = b;
  results := results || (case when cnt = 0 then 'PASS' else 'FAIL' end || '|A cannot see the favorites of B');

  update public.recipes set is_deleted = true, updated_at = 400 where id = 'test-public';

  perform set_config('request.jwt.claim.sub', b::text, true);
  select count(*) into cnt from public.recipes where owner_id = a and id = 'test-public' and is_deleted;
  results := results || (case when cnt = 1 then 'PASS' else 'FAIL' end || '|B sees that A deleted the public recipe');

  ---------------------------------------------------------------- no session
  reset role;
  set local role anon;
  begin
    perform 1 from public.recipes limit 1;
    results := results || 'FAIL|without a session (anon) the tables are closed'::text;
  exception when insufficient_privilege then
    results := results || 'PASS|without a session (anon) the tables are closed'::text;
  end;

  ---------------------------------------------------------------- clean up and report
  reset role;
  delete from auth.users where id in (a, b);              -- removes all their test rows too
  insert into rls_test_results (check_name, result)
  select split_part(x, '|', 2), split_part(x, '|', 1) from unnest(results) with ordinality as u(x, i) order by i;
end
$$;

select n as "#", check_name as "check", result from rls_test_results order by n;
