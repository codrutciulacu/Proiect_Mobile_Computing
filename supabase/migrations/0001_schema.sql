-- Schema for the Spoonful app (#50).
-- Follows docs/backend-contract.md (#21, #65). Run once in the Supabase SQL Editor.
-- Rows are keyed by (owner_id, id): ids come from the phone, and starter recipes use the
-- same fixed ids ("starter-...") on every phone.

-- Recipes -------------------------------------------------------------------------------
create table public.recipes (
  owner_id          uuid    not null default auth.uid() references auth.users (id) on delete cascade,
  id                text    not null,
  title             text    not null check (length(trim(title)) > 0),
  prep_time_minutes int     not null check (prep_time_minutes > 0),
  calories          int     not null check (calories >= 0),
  instructions      text    not null,             -- steps joined with a newline, as in Room
  category          text    not null,
  rating            numeric(2, 1) not null default 0 check (rating between 0 and 5),
  is_public         boolean not null default false,
  updated_at        bigint  not null,             -- epoch millis set by the phone (conflict rule)
  is_deleted        boolean not null default false,
  primary key (owner_id, id),
  -- starter recipes exist on every phone, so they are never shared
  constraint starter_recipes_stay_private check (not (is_public and id like 'starter-%'))
);

-- "changed since my last sync" reads (#22) and the public catalog (deleted rows included)
create index recipes_owner_updated_idx on public.recipes (owner_id, updated_at);
create index recipes_public_idx on public.recipes (updated_at) where is_public;

-- Ingredients ---------------------------------------------------------------------------
-- No own id: the local auto-increment id stays on the phone. The list is replaced together
-- with its recipe, which carries the version (updated_at).
create table public.ingredients (
  owner_id  uuid    not null default auth.uid(),
  recipe_id text    not null,
  position  int     not null check (position >= 0),
  name      text    not null check (length(trim(name)) > 0),
  quantity  numeric check (quantity is null or quantity >= 0),
  unit      text,
  primary key (owner_id, recipe_id, position),
  foreign key (owner_id, recipe_id) references public.recipes (owner_id, id) on delete cascade
);

-- Meal plan -----------------------------------------------------------------------------
create table public.meal_plan_entries (
  owner_id   uuid    not null default auth.uid() references auth.users (id) on delete cascade,
  id         text    not null,
  epoch_day  bigint  not null check (epoch_day >= 0),   -- days since 1970-01-01
  slot       text    not null check (slot in ('BREAKFAST', 'LUNCH', 'DINNER')),
  recipe_id  text    not null,
  updated_at bigint  not null,
  is_deleted boolean not null default false,
  primary key (owner_id, id),
  -- a plan can only point to the user's own recipes
  foreign key (owner_id, recipe_id) references public.recipes (owner_id, id) on delete cascade
);

-- one meal per slot, like the Room index; deleted entries do not block the slot
create unique index meal_plan_one_meal_per_slot
  on public.meal_plan_entries (owner_id, epoch_day, slot) where not is_deleted;
create index meal_plan_owner_updated_idx on public.meal_plan_entries (owner_id, updated_at);

-- Favorites (#59) -----------------------------------------------------------------------
-- A favorite belongs to the user who marks it, so own and public recipes can be favorited.
create table public.favorites (
  user_id         uuid    not null default auth.uid() references auth.users (id) on delete cascade,
  recipe_owner_id uuid    not null,
  recipe_id       text    not null,
  is_favorite     boolean not null,                -- false = unmarked, kept so the change syncs
  updated_at      bigint  not null,
  primary key (user_id, recipe_owner_id, recipe_id),
  foreign key (recipe_owner_id, recipe_id) references public.recipes (owner_id, id) on delete cascade
);

-- Profiles (#65) ------------------------------------------------------------------------
create table public.profiles (
  id           uuid primary key default auth.uid() references auth.users (id) on delete cascade,
  display_name text check (display_name is null or length(trim(display_name)) between 1 and 50)
);

-- Last write wins (docs/backend-contract.md, "Conflict policy") ---------------------------
-- An update is applied only if it is newer than the stored row. If it is older or has the same
-- updated_at, the stored row is kept (on a tie the server wins). The update is skipped without
-- an error, so an upsert from the sync worker returns no row and the worker knows it has to
-- download the server version instead (#26).
create function public.keep_newer_version() returns trigger
language plpgsql
set search_path = ''
as $$
begin
  if new.updated_at <= old.updated_at then
    return null;   -- skip this update, keep the stored row
  end if;
  return new;
end;
$$;

create trigger recipes_keep_newer_version
  before update on public.recipes
  for each row execute function public.keep_newer_version();
create trigger meal_plan_keep_newer_version
  before update on public.meal_plan_entries
  for each row execute function public.keep_newer_version();
create trigger favorites_keep_newer_version
  before update on public.favorites
  for each row execute function public.keep_newer_version();
-- ingredients have no own version: they are replaced together with their recipe, and only
-- after the recipe update was accepted.

-- Access --------------------------------------------------------------------------------
-- Only signed-in users (anonymous ones included) use the tables; requests without a session
-- (role anon) get nothing. Row-level rules are in 0002_rls.sql.
revoke all on public.recipes, public.ingredients, public.meal_plan_entries,
              public.favorites, public.profiles from anon;
grant select, insert, update, delete
  on public.recipes, public.ingredients, public.meal_plan_entries, public.favorites, public.profiles
  to authenticated;
