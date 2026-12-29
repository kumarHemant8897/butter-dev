-- Three additions:
-- 1. message_reactions: one emoji per person per message.
-- 2. daily_songs: each person's "song of the day", seen by their approved followers for 24 hours.
-- 3. taste_match(): how much two libraries overlap.

-- ---- 1. message reactions --------------------------------------------------------------------------

create table public.message_reactions (
  message_id uuid not null references public.messages (id) on delete cascade,
  user_id    uuid not null references public.profiles (id) on delete cascade,
  -- The app offers exactly these. A fixed list keeps arbitrary text out of other people's chats.
  emoji      text not null check (emoji in ('❤️', '🔥', '😂', '😮', '😢', '👏')),
  created_at timestamptz not null default now(),
  primary key (message_id, user_id)
);

create index message_reactions_user_idx on public.message_reactions (user_id);

alter table public.message_reactions enable row level security;

create policy "members read reactions"
  on public.message_reactions for select to authenticated
  using (exists (
    select 1 from public.messages m
    where m.id = message_id and public.is_conversation_member(m.conversation_id)
  ));

-- Same rule as sending a message: a member, as themselves, and not in a blocked direct chat.
create policy "members react as themselves"
  on public.message_reactions for insert to authenticated
  with check (
    user_id = (select auth.uid())
    and exists (
      select 1 from public.messages m
      where m.id = message_id
        and m.deleted_at is null
        and public.is_conversation_member(m.conversation_id)
        and not public.is_direct_blocked(m.conversation_id)
    )
  );

create policy "members change their own reaction"
  on public.message_reactions for update to authenticated
  using (user_id = (select auth.uid()))
  with check (
    user_id = (select auth.uid())
    and exists (
      select 1 from public.messages m
      where m.id = message_id
        and m.deleted_at is null
        and public.is_conversation_member(m.conversation_id)
        and not public.is_direct_blocked(m.conversation_id)
    )
  );

create policy "members remove their own reaction"
  on public.message_reactions for delete to authenticated
  using (user_id = (select auth.uid()));

revoke all on public.message_reactions from anon;

-- ---- 2. song of the day ----------------------------------------------------------------------------

-- Display data only, like library_songs: preview addresses are never stored.
create table public.daily_songs (
  user_id      uuid not null references public.profiles (id) on delete cascade,
  day          date not null,
  song_id      text not null check (song_id ~ '^[a-z]+:[0-9]{1,20}$'),
  title        text not null check (char_length(title) between 1 and 300),
  artist_names text not null check (char_length(artist_names) between 1 and 500),
  album_title  text check (album_title is null or char_length(album_title) <= 300),
  artwork_url  text check (artwork_url is null or (char_length(artwork_url) <= 500 and artwork_url like 'https://%')),
  external_url text check (external_url is null or (char_length(external_url) <= 500 and external_url like 'https://%')),
  duration_ms  integer not null default 0 check (duration_ms >= 0),
  created_at   timestamptz not null default now(),
  primary key (user_id, day)
);

create index daily_songs_created_idx on public.daily_songs (created_at desc);

-- The server decides the day and time, so a wrong phone clock (or a crafted request) cannot
-- post for another day or keep a song visible longer than 24 hours.
create or replace function public.stamp_daily_song()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
  new.day := (now() at time zone 'utc')::date;
  new.created_at := now();
  return new;
end;
$$;

revoke execute on function public.stamp_daily_song() from public, anon, authenticated;

create trigger daily_songs_stamp
  before insert or update on public.daily_songs
  for each row execute function public.stamp_daily_song();

alter table public.daily_songs enable row level security;

-- Same visibility as liked and saved songs: the owner and approved followers.
create policy "owners and approved followers read daily songs"
  on public.daily_songs for select to authenticated
  using (
    user_id = (select auth.uid())
    or exists (
      select 1 from public.follows f where f.follower_id = (select auth.uid()) and f.followee_id = user_id
    )
  );

create policy "users pick their own daily song"
  on public.daily_songs for insert to authenticated
  with check (user_id = (select auth.uid()));

create policy "users change their own daily song"
  on public.daily_songs for update to authenticated
  using (user_id = (select auth.uid()))
  with check (user_id = (select auth.uid()));

create policy "users remove their own daily song"
  on public.daily_songs for delete to authenticated
  using (user_id = (select auth.uid()));

revoke all on public.daily_songs from anon;

-- Picks of the last 24 hours, newest first, at most one per person. Runs with the caller's own
-- rights, so the policy above decides whose songs come back.
create or replace function public.daily_song_feed()
returns table (
  user_id uuid, username text, display_name text, avatar_url text,
  song_id text, title text, artist_names text, album_title text,
  artwork_url text, external_url text, duration_ms integer, created_at timestamptz
)
language sql
stable
set search_path = ''
as $$
  select latest.user_id, p.username, p.display_name, p.avatar_url,
         latest.song_id, latest.title, latest.artist_names, latest.album_title,
         latest.artwork_url, latest.external_url, latest.duration_ms, latest.created_at
  from (
    select distinct on (d.user_id) d.*
    from public.daily_songs d
    where d.created_at > now() - interval '24 hours'
    order by d.user_id, d.created_at desc
  ) latest
  join public.profiles p on p.id = latest.user_id
  order by latest.created_at desc
  limit 100;
$$;

revoke execute on function public.daily_song_feed() from public, anon;
grant execute on function public.daily_song_feed() to authenticated;

-- Picks (or replaces) today's song for the caller.
create or replace function public.set_daily_song(
  song_id text, title text, artist_names text, album_title text,
  artwork_url text, external_url text, duration_ms integer
)
returns void
language sql
set search_path = ''
as $$
  insert into public.daily_songs as d
    (user_id, day, song_id, title, artist_names, album_title, artwork_url, external_url, duration_ms)
  values
    ((select auth.uid()), (now() at time zone 'utc')::date,
     $1, $2, $3, $4, $5, $6, coalesce($7, 0))
  on conflict (user_id, day) do update
    set song_id = excluded.song_id, title = excluded.title, artist_names = excluded.artist_names,
        album_title = excluded.album_title, artwork_url = excluded.artwork_url,
        external_url = excluded.external_url, duration_ms = excluded.duration_ms;
$$;

revoke execute on function public.set_daily_song(text, text, text, text, text, text, integer) from public, anon;
grant execute on function public.set_daily_song(text, text, text, text, text, text, integer) to authenticated;

-- ---- 3. taste match --------------------------------------------------------------------------------

-- Compares the caller's liked and saved songs with [other_user]'s. Runs with the caller's own
-- rights: without an approved follow the other library reads as empty and score is null.
-- score is also null while either library has fewer than 3 songs, because a percentage from one or
-- two songs means nothing. Shared artists count for more than identical songs.
create or replace function public.taste_match(other_user uuid)
returns table (score integer, shared_songs integer, shared_artists text[])
language sql
stable
set search_path = ''
as $$
  with songs as (
    select distinct l.user_id = (select auth.uid()) as mine, l.song_id, l.artist_names
    from public.library_songs l
    where l.user_id in ((select auth.uid()), other_user)
      and other_user <> (select auth.uid())
  ),
  artists as (
    select s.mine, lower(btrim(part)) as key, min(btrim(part)) as name
    from songs s cross join lateral regexp_split_to_table(s.artist_names, '[,&]') as part
    where btrim(part) <> ''
    group by s.mine, lower(btrim(part))
  ),
  counts as (
    select
      (select count(distinct song_id) from songs where mine) as my_songs,
      (select count(distinct song_id) from songs where not mine) as their_songs,
      (select count(*) from (select song_id from songs where mine intersect select song_id from songs where not mine) x) as both_songs,
      (select count(*) from artists where mine) as my_artists,
      (select count(*) from artists where not mine) as their_artists
  ),
  shared as (
    select a.name from artists a join artists b on a.key = b.key where a.mine and not b.mine
  )
  select
    case when c.my_songs < 3 or c.their_songs < 3 then null
      else round(100 * (
        0.65 * (select count(*) from shared) / greatest(least(c.my_artists, c.their_artists), 1)
        + 0.35 * c.both_songs / least(c.my_songs, c.their_songs)
      ))::integer
    end,
    c.both_songs::integer,
    coalesce((select array_agg(name order by name) from shared), '{}')
  from counts c;
$$;

revoke execute on function public.taste_match(uuid) from public, anon;
grant execute on function public.taste_match(uuid) to authenticated;
