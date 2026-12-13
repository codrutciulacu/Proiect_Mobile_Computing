-- Recipe reviews (#63) and a profile for every account.
-- docs/backend-contract.md, section "reviews", has the reasons behind each rule.
-- Run once in the Supabase SQL Editor, after 0001, 0002 and 0003.

-- 1. A profile for every account ------------------------------------------------------------
-- Reviews show the author's display_name. There is no screen to set a name yet, so every new
-- account gets a generated one ("Cook 4f2a9c", from the start of its user id). Not the email:
-- the part before @ often holds the real name and would let others guess the address.

create function public.create_profile_for_new_user() returns trigger
language plpgsql
security definer          -- runs as the owner, because the new user has no session yet
set search_path = ''
as $$
begin
  insert into public.profiles (id, display_name)
  values (new.id, 'Cook ' || left(new.id::text, 6))
  on conflict (id) do nothing;
  return new;
end;
$$;

-- only the trigger may call it, never the app through the API
revoke execute on function public.create_profile_for_new_user() from public, anon, authenticated;

create trigger create_profile_after_sign_up
  after insert on auth.users
  for each row execute function public.create_profile_for_new_user();

-- accounts created before this migration (e.g. the test user) get one now
insert into public.profiles (id, display_name)
select id, 'Cook ' || left(id::text, 6) from auth.users
on conflict (id) do update
  set display_name = coalesce(public.profiles.display_name, excluded.display_name);

-- 2. The reviews table -----------------------------------------------------------------------
create table public.reviews (
  id         text     primary key,                 -- UUID made on the phone, so a retry is not a second review
  recipe_id  text     not null references public.recipes (id) on delete cascade,
  author_id  uuid     not null default auth.uid() references public.profiles (id) on delete cascade,
  rating     smallint not null check (rating between 1 and 5),
  comment    text     not null check (length(trim(comment)) between 1 and 1000),
  created_at bigint   not null default 0,          -- epoch millis, always set by the server (below)
  updated_at bigint   not null default 0,          -- epoch millis; > created_at means "edited"
  unique (recipe_id, author_id)                    -- one review per user per recipe
);

-- the unique index above already serves "reviews of a recipe"; this one serves "my reviews"
create index reviews_author_idx on public.reviews (author_id);

-- The server sets the dates, so the order of reviews does not depend on the phone's clock and
-- a review cannot be back-dated. Reviews are online-only, so they do not need last-write-wins.
create function public.set_review_times() returns trigger
language plpgsql
set search_path = ''
as $$
declare
  now_millis bigint := (extract(epoch from clock_timestamp()) * 1000)::bigint;
begin
  if tg_op = 'INSERT' then
    new.created_at := now_millis;
  else
    new.created_at := old.created_at;
  end if;
  new.updated_at := now_millis;
  return new;
end;
$$;

create trigger reviews_set_times
  before insert or update on public.reviews
  for each row execute function public.set_review_times();

-- 3. What the app may send ------------------------------------------------------------------
-- Column grants: on insert the app sends only id, recipe_id, rating and comment (author_id is
-- always auth.uid()); on edit only rating and comment can change, never the recipe or the author.
revoke all on public.reviews from anon, authenticated;
grant select, delete on public.reviews to authenticated;
grant insert (id, recipe_id, rating, comment) on public.reviews to authenticated;
grant update (rating, comment) on public.reviews to authenticated;

-- 4. Row Level Security -----------------------------------------------------------------------
alter table public.reviews enable row level security;

-- Readable on the recipes the user can see (own or public). The author always sees their own
-- reviews, so they can still delete one after the recipe was made private.
create policy "reviews: readable on visible recipes" on public.reviews
  for select to authenticated
  using (
    author_id = (select auth.uid())
    or exists (
      select 1 from public.recipes r
      where r.id = reviews.recipe_id
        and (r.owner_id = (select auth.uid()) or r.is_public)
    )
  );

-- Only on public recipes that are not deleted and belong to someone else.
create policy "reviews: user adds own on public recipes of others" on public.reviews
  for insert to authenticated
  with check (
    author_id = (select auth.uid())
    and exists (
      select 1 from public.recipes r
      where r.id = reviews.recipe_id
        and r.is_public
        and not r.is_deleted
        and r.owner_id <> (select auth.uid())
    )
  );

-- Same recipe rule as insert: no edits once the recipe is deleted or private again.
create policy "reviews: author edits own" on public.reviews
  for update to authenticated
  using (author_id = (select auth.uid()))
  with check (
    author_id = (select auth.uid())
    and exists (
      select 1 from public.recipes r
      where r.id = reviews.recipe_id
        and r.is_public
        and not r.is_deleted
    )
  );

-- Deleting is always allowed for the author and removes the row for good (no is_deleted):
-- reviews are not synced offline, the cache (#62) reloads the whole list of a recipe.
create policy "reviews: author deletes own" on public.reviews
  for delete to authenticated
  using (author_id = (select auth.uid()));
