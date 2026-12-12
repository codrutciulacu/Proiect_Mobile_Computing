-- Unique ids and required sign-in (#50, #51), after the review of PR #76.
-- docs/backend-contract.md now says:
--   * every row has a UUID made on the phone that is unique on its own, also starter recipes
--     and ingredients (#25), so the primary key is just `id`;
--   * owner_id only says who owns a row (foreign key to auth.users);
--   * users sign in with email + password, there is no anonymous sign-in.
-- Run once in the Supabase SQL Editor, after 0001_schema.sql and 0002_rls.sql.
-- Expects no rows with duplicate ids (true on our project: the tests delete their data).

-- 1. Remove the rules that use the old (owner_id, id) keys ----------------------------------
drop policy "ingredients: owner has full access"                on public.ingredients;
drop policy "ingredients: readable for public recipes"          on public.ingredients;
drop policy "meal plan: owner has full access"                  on public.meal_plan_entries;
drop policy "favorites: user adds own, on own or public recipes" on public.favorites;
drop policy "favorites: user changes own"                       on public.favorites;

alter table public.ingredients       drop constraint ingredients_owner_id_recipe_id_fkey;
alter table public.meal_plan_entries drop constraint meal_plan_entries_owner_id_recipe_id_fkey;
alter table public.favorites         drop constraint favorites_recipe_owner_id_recipe_id_fkey;

-- 2. Recipes: key `id` -----------------------------------------------------------------------
alter table public.recipes drop constraint recipes_pkey;
alter table public.recipes add primary key (id);
-- starter recipes now get random UUIDs, so the server can no longer recognise them by id;
-- the app simply never offers "make public" for a starter recipe
alter table public.recipes drop constraint starter_recipes_stay_private;

-- 3. Ingredients: own UUID `id`, `position` only for the order -----------------------------
alter table public.ingredients add column id text;
update public.ingredients set id = gen_random_uuid()::text where id is null;
alter table public.ingredients alter column id set not null;
alter table public.ingredients drop constraint ingredients_pkey;
alter table public.ingredients add primary key (id);
alter table public.ingredients
  add foreign key (owner_id) references auth.users (id) on delete cascade,
  add foreign key (recipe_id) references public.recipes (id) on delete cascade;
create index ingredients_recipe_idx on public.ingredients (recipe_id);

-- 4. Meal plan: key `id` ---------------------------------------------------------------------
alter table public.meal_plan_entries drop constraint meal_plan_entries_pkey;
alter table public.meal_plan_entries add primary key (id);
alter table public.meal_plan_entries
  add foreign key (recipe_id) references public.recipes (id) on delete cascade;
create index meal_plan_recipe_idx on public.meal_plan_entries (recipe_id);

-- 5. Favorites: key (user_id, recipe_id), no recipe_owner_id --------------------------------
alter table public.favorites drop constraint favorites_pkey;
alter table public.favorites drop column recipe_owner_id;
alter table public.favorites add primary key (user_id, recipe_id);
alter table public.favorites
  add foreign key (recipe_id) references public.recipes (id) on delete cascade;
create index favorites_recipe_idx on public.favorites (recipe_id);

-- 6. Access rules again, with the new keys ---------------------------------------------------
-- A foreign key only checks that the recipe exists, not whose it is, so the rules below also
-- check that the recipe belongs to the user (or is public, for reading and favorites).

create policy "ingredients: owner has full access" on public.ingredients
  for all to authenticated
  using (owner_id = (select auth.uid()))
  with check (
    owner_id = (select auth.uid())
    and exists (
      select 1 from public.recipes r
      where r.id = ingredients.recipe_id and r.owner_id = (select auth.uid())
    )
  );

create policy "ingredients: readable for public recipes" on public.ingredients
  for select to authenticated
  using (exists (
    select 1 from public.recipes r
    where r.id = ingredients.recipe_id and r.is_public
  ));

-- a plan can only point to the user's own recipes
create policy "meal plan: owner has full access" on public.meal_plan_entries
  for all to authenticated
  using (owner_id = (select auth.uid()))
  with check (
    owner_id = (select auth.uid())
    and exists (
      select 1 from public.recipes r
      where r.id = meal_plan_entries.recipe_id and r.owner_id = (select auth.uid())
    )
  );

create policy "favorites: user adds own, on own or public recipes" on public.favorites
  for insert to authenticated
  with check (
    user_id = (select auth.uid())
    and exists (
      select 1 from public.recipes r
      where r.id = favorites.recipe_id
        and (r.owner_id = (select auth.uid()) or r.is_public)
    )
  );

-- same recipe check as insert, so an update cannot move a favorite onto a private recipe
create policy "favorites: user changes own" on public.favorites
  for update to authenticated
  using (user_id = (select auth.uid()))
  with check (
    user_id = (select auth.uid())
    and exists (
      select 1 from public.recipes r
      where r.id = favorites.recipe_id
        and (r.owner_id = (select auth.uid()) or r.is_public)
    )
  );

-- 7. Sign-in ---------------------------------------------------------------------------------
-- Anonymous sign-in is turned off in the dashboard (Authentication -> Sign In / Providers ->
-- "Allow anonymous sign-ins" off; Email provider on, with "Confirm email"). That is a project
-- setting, not SQL, so it is not in this file.
