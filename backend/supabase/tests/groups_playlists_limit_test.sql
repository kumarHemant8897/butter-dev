-- Behavioural checks for migration 16: changing groups, playlist order, message limit.
-- Every check raises on failure. Run inside a transaction that is rolled back.
-- People: Asha (a) owns the group. Ben (b) follows Asha, Cara (c) follows Ben, Dev (d) knows nobody.

insert into auth.users (id, email, raw_user_meta_data) values
  ('a1600000-0000-4000-8000-00000000000a', 'asha16@example.com', '{"username":"asha_16","display_name":"Asha"}'),
  ('b1600000-0000-4000-8000-00000000000b', 'ben16@example.com',  '{"username":"ben_16","display_name":"Ben"}'),
  ('c1600000-0000-4000-8000-00000000000c', 'cara16@example.com', '{"username":"cara_16","display_name":"Cara"}'),
  ('d1600000-0000-4000-8000-00000000000d', 'dev16@example.com',  '{"username":"dev_16","display_name":"Dev"}');
insert into public.follows (follower_id, followee_id) values
  ('b1600000-0000-4000-8000-00000000000b', 'a1600000-0000-4000-8000-00000000000a'),
  ('c1600000-0000-4000-8000-00000000000c', 'b1600000-0000-4000-8000-00000000000b');
insert into public.conversations (id, type, title, created_by) values
  ('e1600000-0000-4000-8000-000000000001', 'group', 'Weekend', 'a1600000-0000-4000-8000-00000000000a');
insert into public.conversation_members (conversation_id, user_id, role, joined_at) values
  ('e1600000-0000-4000-8000-000000000001', 'a1600000-0000-4000-8000-00000000000a', 'owner', now() - interval '2 days'),
  ('e1600000-0000-4000-8000-000000000001', 'b1600000-0000-4000-8000-00000000000b', 'member', now() - interval '2 days');
insert into public.messages (conversation_id, sender_id, client_id, kind, body, created_at) values
  ('e1600000-0000-4000-8000-000000000001', 'a1600000-0000-4000-8000-00000000000a', gen_random_uuid(), 'text', 'before Cara', now() - interval '1 day');

set role authenticated;

-- Asha is not connected with Cara or Dev, so she can add neither. She can rename.
select set_config('request.jwt.claims', '{"sub":"a1600000-0000-4000-8000-00000000000a","role":"authenticated"}', true);
do $$
begin
  begin
    perform public.add_group_members('e1600000-0000-4000-8000-000000000001',
      array['c1600000-0000-4000-8000-00000000000c', 'd1600000-0000-4000-8000-00000000000d']::uuid[]);
    raise exception 'TEST FAILED: added strangers';
  exception when insufficient_privilege then null;
  end;
  update public.conversations set title = 'Weekend plans' where id = 'e1600000-0000-4000-8000-000000000001';
  if (select title from public.conversations where id = 'e1600000-0000-4000-8000-000000000001') <> 'Weekend plans' then
    raise exception 'the owner could not rename the group';
  end if;
end $$;

-- An outsider cannot add anyone.
select set_config('request.jwt.claims', '{"sub":"c1600000-0000-4000-8000-00000000000c","role":"authenticated"}', true);
do $$
begin
  perform public.add_group_members('e1600000-0000-4000-8000-000000000001', array['b1600000-0000-4000-8000-00000000000b']::uuid[]);
  raise exception 'TEST FAILED: an outsider added someone';
exception when insufficient_privilege then null;
end $$;

-- Ben adds Cara; Dev is skipped. Ben cannot rename.
select set_config('request.jwt.claims', '{"sub":"b1600000-0000-4000-8000-00000000000b","role":"authenticated"}', true);
do $$
declare changed integer;
begin
  if public.add_group_members('e1600000-0000-4000-8000-000000000001',
      array['c1600000-0000-4000-8000-00000000000c', 'd1600000-0000-4000-8000-00000000000d']::uuid[]) <> 1 then
    raise exception 'expected exactly Cara to join';
  end if;
  update public.conversations set title = 'Ben was here' where id = 'e1600000-0000-4000-8000-000000000001';
  get diagnostics changed = row_count;
  if changed <> 0 then raise exception 'a plain member renamed the group'; end if;
  if (select count(*) from public.messages where conversation_id = 'e1600000-0000-4000-8000-000000000001') <> 1 then
    raise exception 'Ben lost the history';
  end if;
end $$;

-- Cara does not see what was said before she joined, and reads and writes from now on.
select set_config('request.jwt.claims', '{"sub":"c1600000-0000-4000-8000-00000000000c","role":"authenticated"}', true);
do $$
begin
  if exists (select 1 from public.messages) then raise exception 'Cara sees messages from before she joined'; end if;
  if (select unread_count from public.my_conversations()) <> 0 then raise exception 'old messages count as unread'; end if;
  if (select last_body from public.my_conversations()) is not null then raise exception 'the chat list leaks an old message'; end if;
  -- The server sets the time, whatever the client claims.
  insert into public.messages (conversation_id, sender_id, client_id, kind, body, created_at) values
    ('e1600000-0000-4000-8000-000000000001', 'c1600000-0000-4000-8000-00000000000c', gen_random_uuid(), 'text', 'hi', now() - interval '3 days');
  if (select created_at from public.messages where body = 'hi') is distinct from now() then raise exception 'a message was backdated'; end if;
  -- One is stored; 29 more reach the limit.
  insert into public.messages (conversation_id, sender_id, client_id, kind, body)
  select 'e1600000-0000-4000-8000-000000000001', 'c1600000-0000-4000-8000-00000000000c', gen_random_uuid(), 'text', 'n' || n
    from generate_series(1, 29) n;
  begin
    insert into public.messages (conversation_id, sender_id, client_id, kind, body) values
      ('e1600000-0000-4000-8000-000000000001', 'c1600000-0000-4000-8000-00000000000c', gen_random_uuid(), 'text', 'one too many');
    raise exception 'TEST FAILED: no message limit';
  exception when sqlstate 'PT429' then null;
  end;
end $$;

-- The limit is per person. When the owner leaves, the longest-standing member takes over.
select set_config('request.jwt.claims', '{"sub":"a1600000-0000-4000-8000-00000000000a","role":"authenticated"}', true);
insert into public.messages (conversation_id, sender_id, client_id, kind, body) values
  ('e1600000-0000-4000-8000-000000000001', 'a1600000-0000-4000-8000-00000000000a', gen_random_uuid(), 'text', 'bye');
delete from public.conversation_members
 where conversation_id = 'e1600000-0000-4000-8000-000000000001' and user_id = 'a1600000-0000-4000-8000-00000000000a';
select set_config('request.jwt.claims', '{"sub":"b1600000-0000-4000-8000-00000000000b","role":"authenticated"}', true);
do $$
begin
  if (select array_agg(user_id) from public.conversation_members where role = 'owner')
     is distinct from array['b1600000-0000-4000-8000-00000000000b']::uuid[] then
    raise exception 'Ben did not take over the group';
  end if;
end $$;

-- Playlist order.
insert into public.playlists (id, owner_id, title) values
  ('f1600000-0000-4000-8000-000000000001', 'b1600000-0000-4000-8000-00000000000b', 'Road');
insert into public.playlist_songs (playlist_id, song_id, title, artist_names, artwork_url) values
  ('f1600000-0000-4000-8000-000000000001', 'itunes:1', 'One', 'A', 'https://example.com/1.jpg');
insert into public.playlist_songs (playlist_id, song_id, title, artist_names, artwork_url) values
  ('f1600000-0000-4000-8000-000000000001', 'itunes:2', 'Two', 'A', 'https://example.com/2.jpg');
insert into public.playlist_songs (playlist_id, song_id, title, artist_names, artwork_url) values
  ('f1600000-0000-4000-8000-000000000001', 'itunes:3', 'Three', 'A', 'https://example.com/3.jpg');
do $$
begin
  if (select array_agg(song_id order by position) from public.playlist_songs) <> array['itunes:1', 'itunes:2', 'itunes:3'] then
    raise exception 'songs are not in the order they were added';
  end if;
  -- itunes:2 is not named and an unknown song is: the first goes last, the second is ignored.
  perform public.reorder_playlist('f1600000-0000-4000-8000-000000000001', array['itunes:3', 'itunes:99', 'itunes:1']);
  if (select array_agg(song_id order by position) from public.playlist_songs) <> array['itunes:3', 'itunes:1', 'itunes:2'] then
    raise exception 'the new order was not kept';
  end if;
  if (select cover_url from public.playlists where id = 'f1600000-0000-4000-8000-000000000001') <> 'https://example.com/3.jpg' then
    raise exception 'the cover is not the first song';
  end if;
  update public.playlists set title = 'Road trip' where id = 'f1600000-0000-4000-8000-000000000001';
  if (select title from public.playlists where id = 'f1600000-0000-4000-8000-000000000001') <> 'Road trip' then
    raise exception 'the owner could not rename the playlist';
  end if;
end $$;

-- Cara follows Ben and sees the playlist, but cannot reorder it.
select set_config('request.jwt.claims', '{"sub":"c1600000-0000-4000-8000-00000000000c","role":"authenticated"}', true);
do $$
begin
  perform public.reorder_playlist('f1600000-0000-4000-8000-000000000001', array['itunes:1']);
  raise exception 'TEST FAILED: someone else reordered the playlist';
exception when insufficient_privilege then null;
end $$;

reset role;
select 'groups, playlist order, message limit: all checks passed' as result;
