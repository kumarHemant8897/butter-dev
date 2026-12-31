-- App v0.3.4: change a group after it is created, order the songs of a playlist, and slow down
-- message spam. Older app versions keep working with this migration.

-- Groups -----------------------------------------------------------------------------------------

-- Any member adds people they are connected with (a follow either way, no block), like when a group is
-- created; anyone else in member_ids is skipped. A group has at most 50 members. Returns how many joined.
create function public.add_group_members(target uuid, member_ids uuid[])
returns integer
language plpgsql
security definer
set search_path = ''
as $$
declare
  me uuid := auth.uid();
  valid uuid[];
begin
  if me is null then raise exception 'not authenticated' using errcode = '28000'; end if;
  -- The lock makes two people adding at once count correctly.
  perform 1 from public.conversations c where c.id = target and c.type = 'group' for update;
  if not found or not public.is_conversation_member(target) then
    raise exception 'not a member of this group' using errcode = '42501';
  end if;

  select coalesce(array_agg(p.id), '{}') into valid
    from public.profiles p
   where p.id = any (member_ids)
     and p.id <> me
     and exists (
       select 1 from public.follows f
       where (f.follower_id = me and f.followee_id = p.id) or (f.follower_id = p.id and f.followee_id = me)
     )
     and not public.is_blocked_between(me, p.id)
     and not exists (select 1 from public.conversation_members m where m.conversation_id = target and m.user_id = p.id);

  if cardinality(valid) = 0 then
    raise exception 'nobody to add' using errcode = '42501';
  end if;
  if (select count(*) from public.conversation_members m where m.conversation_id = target) + cardinality(valid) > 50 then
    raise exception 'a group has at most 50 members' using errcode = '54000';
  end if;

  insert into public.conversation_members (conversation_id, user_id, role)
  select target, unnest(valid), 'member';
  return cardinality(valid);
end;
$$;

revoke execute on function public.add_group_members(uuid, uuid[]) from public, anon;
grant execute on function public.add_group_members(uuid, uuid[]) to authenticated;

-- What was said before someone joined a group stays between the people who were there.
create function public.can_read_message(target uuid, sent_at timestamptz)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select exists (
    select 1 from public.conversation_members m
    join public.conversations c on c.id = m.conversation_id
    where m.conversation_id = target
      and m.user_id = (select auth.uid())
      and (c.type = 'direct' or sent_at >= m.joined_at)
  );
$$;

revoke execute on function public.can_read_message(uuid, timestamptz) from public, anon;
grant execute on function public.can_read_message(uuid, timestamptz) to authenticated;

drop policy "members read messages" on public.messages;
create policy "members read messages"
  on public.messages for select to authenticated
  using (public.can_read_message(conversation_id, created_at));

-- Only the owner renames a group, so a group must not lose its owner: the longest-standing member
-- takes over when the owner leaves or deletes the account.
create function public.hand_over_group()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  if not exists (
    select 1 from public.conversation_members m where m.conversation_id = old.conversation_id and m.role = 'owner'
  ) then
    update public.conversation_members m set role = 'owner'
     where m.conversation_id = old.conversation_id
       and m.user_id = (
         select n.user_id from public.conversation_members n
          where n.conversation_id = old.conversation_id order by n.joined_at, n.user_id limit 1
       );
  end if;
  return null;
end;
$$;

revoke execute on function public.hand_over_group() from public, anon, authenticated;

create trigger conversation_members_hand_over
  after delete on public.conversation_members
  for each row when (old.role = 'owner') execute function public.hand_over_group();

-- Groups whose owner left before this rule existed.
update public.conversation_members m set role = 'owner'
  from (
    select distinct on (n.conversation_id) n.conversation_id, n.user_id
      from public.conversation_members n
      join public.conversations c on c.id = n.conversation_id and c.type = 'group'
     where not exists (
       select 1 from public.conversation_members o where o.conversation_id = n.conversation_id and o.role = 'owner'
     )
     order by n.conversation_id, n.joined_at, n.user_id
  ) heir
 where m.conversation_id = heir.conversation_id and m.user_id = heir.user_id;

-- Playlist order ---------------------------------------------------------------------------------

alter table public.playlist_songs add column position integer;

update public.playlist_songs s set position = o.rn
  from (
    select playlist_id, song_id, row_number() over (partition by playlist_id order by added_at, song_id) as rn
      from public.playlist_songs
  ) o
 where o.playlist_id = s.playlist_id and o.song_id = s.song_id;

alter table public.playlist_songs alter column position set not null;

drop index public.playlist_songs_order_idx;
create index playlist_songs_order_idx on public.playlist_songs (playlist_id, position);

-- A new song always goes to the end, whatever the client sends.
create function public.place_playlist_song()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  select coalesce(max(s.position), 0) + 1 into new.position
    from public.playlist_songs s where s.playlist_id = new.playlist_id;
  return new;
end;
$$;

revoke execute on function public.place_playlist_song() from public, anon, authenticated;

create trigger playlist_songs_place before insert on public.playlist_songs
  for each row execute function public.place_playlist_song();

-- Same as before, except that the first song is now decided by position.
create or replace function public.update_playlist_song_count()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  if tg_op = 'INSERT' then
    update public.playlists
       set song_count = song_count + 1,
           cover_url = coalesce(cover_url, new.artwork_url)
     where id = new.playlist_id;
  elsif tg_op = 'DELETE' then
    update public.playlists p
       set song_count = greatest(p.song_count - 1, 0),
           cover_url = case
             when p.cover_url is distinct from old.artwork_url then p.cover_url
             else (select s.artwork_url from public.playlist_songs s
                    where s.playlist_id = p.id and s.artwork_url is not null
                    order by s.position limit 1)
           end
     where p.id = old.playlist_id;
  end if;
  return null;
end;
$$;

-- Puts the songs of the caller's playlist in the order of song_ids. Songs that are not named (added on
-- another phone meanwhile) keep their order after the named ones; unknown ids are ignored.
create function public.reorder_playlist(target uuid, song_ids text[])
returns void
language plpgsql
security definer
set search_path = ''
as $$
begin
  perform 1 from public.playlists p where p.id = target and p.owner_id = auth.uid() for update;
  if not found then raise exception 'not your playlist' using errcode = '42501'; end if;

  update public.playlist_songs s set position = o.rn
    from (
      select x.song_id, row_number() over (order by array_position(song_ids, x.song_id) nulls last, x.position, x.song_id) as rn
        from public.playlist_songs x where x.playlist_id = target
    ) o
   where s.playlist_id = target and s.song_id = o.song_id and s.position <> o.rn;

  update public.playlists p
     set cover_url = (
       select s.artwork_url from public.playlist_songs s
        where s.playlist_id = target and s.artwork_url is not null order by s.position limit 1
     )
   where p.id = target;
end;
$$;

revoke execute on function public.reorder_playlist(uuid, text[]) from public, anon;
grant execute on function public.reorder_playlist(uuid, text[]) to authenticated;

-- Message limit ----------------------------------------------------------------------------------

create index messages_sender_recent_idx on public.messages (sender_id, created_at desc);

-- At most 30 messages a minute per person, over all chats. The API answers 429 (PostgREST turns the
-- code PT429 into that status); the app keeps the message and sends it later. The server also sets the
-- time, so a changed client can neither dodge the limit nor date a message in the past or future.
create function public.limit_message_rate()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  if auth.uid() is null then return new; end if;
  new.created_at := now();
  perform pg_advisory_xact_lock(hashtextextended(new.sender_id::text, 16));
  if (
    select count(*) from public.messages m
     where m.sender_id = new.sender_id and m.created_at > now() - interval '1 minute'
  ) >= 30 then
    raise exception 'too many messages' using errcode = 'PT429';
  end if;
  return new;
end;
$$;

revoke execute on function public.limit_message_rate() from public, anon, authenticated;

create trigger messages_limit_rate before insert on public.messages
  for each row execute function public.limit_message_rate();
