-- Songs of the day are shown as stories. This adds who has seen a story: the person who posted it can
-- see the list, and everyone else only knows what they have seen themselves.

create table public.daily_song_views (
  owner_id  uuid not null,
  day       date not null,
  -- Part of the key: a new song on the same day is a new story, seen by nobody yet.
  song_id   text not null,
  viewer_id uuid not null references public.profiles (id) on delete cascade,
  viewed_at timestamptz not null default now(),
  primary key (owner_id, day, song_id, viewer_id),
  foreign key (owner_id, day) references public.daily_songs (user_id, day) on delete cascade
);

create index daily_song_views_viewer_idx on public.daily_song_views (viewer_id);

alter table public.daily_song_views enable row level security;

create policy "owners see who viewed, viewers see their own views"
  on public.daily_song_views for select to authenticated
  using (owner_id = (select auth.uid()) or viewer_id = (select auth.uid()));

-- daily_songs has its own policy, so the subquery only finds songs the viewer may see.
create policy "people record their own views of current stories"
  on public.daily_song_views for insert to authenticated
  with check (
    viewer_id = (select auth.uid())
    and owner_id <> (select auth.uid())
    and exists (
      select 1 from public.daily_songs d
      where d.user_id = daily_song_views.owner_id
        and d.day = daily_song_views.day
        and d.song_id = daily_song_views.song_id
        and d.created_at > now() - interval '24 hours'
    )
  );

-- No update or delete, and the time always comes from the server.
revoke all on public.daily_song_views from anon, authenticated;
grant select on public.daily_song_views to authenticated;
grant insert (owner_id, day, song_id, viewer_id) on public.daily_song_views to authenticated;

-- All three functions run with the caller's own rights, so the policies above decide.

-- daily_song_feed() stays as it is for older app versions.
create or replace function public.daily_song_stories()
returns table (
  user_id uuid, username text, display_name text, avatar_url text,
  song_id text, title text, artist_names text, album_title text,
  artwork_url text, external_url text, duration_ms integer, created_at timestamptz,
  seen boolean, view_count integer
)
language sql
stable
set search_path = ''
as $$
  select f.*,
    exists (
      select 1 from public.daily_song_views v
      where v.owner_id = f.user_id and v.day = (f.created_at at time zone 'utc')::date
        and v.song_id = f.song_id and v.viewer_id = (select auth.uid())
    ),
    case when f.user_id = (select auth.uid()) then (
      select count(*)::integer from public.daily_song_views v
      where v.owner_id = f.user_id and v.day = (f.created_at at time zone 'utc')::date and v.song_id = f.song_id
    ) else 0 end
  from public.daily_song_feed() f
  order by f.created_at desc;
$$;

create or replace function public.mark_story_seen(story_owner uuid, story_song text)
returns void
language sql
set search_path = ''
as $$
  insert into public.daily_song_views (owner_id, day, song_id, viewer_id)
  select d.user_id, d.day, d.song_id, (select auth.uid())
  from public.daily_songs d
  where d.user_id = story_owner and d.song_id = story_song
    and d.user_id <> (select auth.uid())
    and d.created_at > now() - interval '24 hours'
  on conflict do nothing;
$$;

-- Who saw the caller's current story, latest first.
create or replace function public.my_story_viewers()
returns table (user_id uuid, username text, display_name text, avatar_url text, viewed_at timestamptz)
language sql
stable
set search_path = ''
as $$
  select p.id, p.username, p.display_name, p.avatar_url, v.viewed_at
  from public.daily_song_feed() f
  join public.daily_song_views v
    on v.owner_id = f.user_id and v.day = (f.created_at at time zone 'utc')::date and v.song_id = f.song_id
  join public.profiles p on p.id = v.viewer_id
  where f.user_id = (select auth.uid())
  order by v.viewed_at desc
  limit 200;
$$;

revoke execute on function public.daily_song_stories(), public.mark_story_seen(uuid, text), public.my_story_viewers() from public, anon;
grant execute on function public.daily_song_stories(), public.mark_story_seen(uuid, text), public.my_story_viewers() to authenticated;
