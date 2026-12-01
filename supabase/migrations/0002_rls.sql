-- Row Level Security for the Spoonful app (#51).
-- Prototype rules (docs/backend-contract.md):
--   * every user reads and changes only their own recipes, ingredients, meal plan and favorites;
--   * public recipes (and their ingredients) can be read, never changed, by other signed-in users;
--     deleted public recipes stay readable, so other phones learn about the deletion;
--   * a favorite can only point to an own or a public recipe;
--   * display names in profiles are readable by signed-in users (shown next to reviews).
-- Anonymous Supabase users have the "authenticated" role, so these policies cover them.
-- (select auth.uid()) is evaluated once per query instead of once per row.

alter table public.recipes           enable row level security;
alter table public.ingredients       enable row level security;
alter table public.meal_plan_entries enable row level security;
alter table public.favorites         enable row level security;
alter table public.profiles          enable row level security;

-- Recipes -------------------------------------------------------------------------------
create policy "recipes: owner has full access" on public.recipes
  for all to authenticated
  using (owner_id = (select auth.uid()))
  with check (owner_id = (select auth.uid()));

-- deleted rows (is_deleted = true) are included on purpose: a user who has the recipe in
-- favorites has to see the deletion to remove it from their phone
create policy "recipes: public ones are readable" on public.recipes
  for select to authenticated
  using (is_public);

-- Ingredients ---------------------------------------------------------------------------
create policy "ingredients: owner has full access" on public.ingredients
  for all to authenticated
  using (owner_id = (select auth.uid()))
  with check (owner_id = (select auth.uid()));

create policy "ingredients: readable for public recipes" on public.ingredients
  for select to authenticated
  using (exists (
    select 1 from public.recipes r
    where r.owner_id = ingredients.owner_id
      and r.id = ingredients.recipe_id
      and r.is_public
  ));

-- Meal plan -----------------------------------------------------------------------------
create policy "meal plan: owner has full access" on public.meal_plan_entries
  for all to authenticated
  using (owner_id = (select auth.uid()))
  with check (owner_id = (select auth.uid()));

-- Favorites -----------------------------------------------------------------------------
create policy "favorites: user reads own" on public.favorites
  for select to authenticated
  using (user_id = (select auth.uid()));

create policy "favorites: user adds own, on own or public recipes" on public.favorites
  for insert to authenticated
  with check (
    user_id = (select auth.uid())
    and exists (
      select 1 from public.recipes r
      where r.owner_id = favorites.recipe_owner_id
        and r.id = favorites.recipe_id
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
      where r.owner_id = favorites.recipe_owner_id
        and r.id = favorites.recipe_id
        and (r.owner_id = (select auth.uid()) or r.is_public)
    )
  );

create policy "favorites: user deletes own" on public.favorites
  for delete to authenticated
  using (user_id = (select auth.uid()));

-- Profiles ------------------------------------------------------------------------------
create policy "profiles: readable by signed-in users" on public.profiles
  for select to authenticated
  using (true);

create policy "profiles: user creates own" on public.profiles
  for insert to authenticated
  with check (id = (select auth.uid()));

create policy "profiles: user changes own" on public.profiles
  for update to authenticated
  using (id = (select auth.uid()))
  with check (id = (select auth.uid()));
