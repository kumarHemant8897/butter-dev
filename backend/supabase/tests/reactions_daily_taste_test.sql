-- Behavioural checks for migration 13: reactions, song of the day, taste match.
-- Every check raises an exception on failure, so a clean run means all checks passed.
-- Run inside a transaction that is rolled back (see backend/supabase/README.md).
--
-- People: Asha (a) follows Ben (b); Cara (c) is a stranger to both.

insert into auth.users (id, email, raw_user_meta_data) values
  ('a1300000-0000-4000-8000-00000000000a', 'asha13@example.com', '{"username":"asha_13","display_name":"Asha"}'),
  ('b1300000-0000-4000-8000-00000000000b', 'ben13@example.com',  '{"username":"ben_13","display_name":"Ben"}'),
  ('c1300000-0000-4000-8000-00000000000c', 'cara13@example.com', '{"username":"cara_13","display_name":"Cara"}');
insert into public.follows (follower_id, followee_id) values
  ('a1300000-0000-4000-8000-00000000000a', 'b1300000-0000-4000-8000-00000000000b');

set role authenticated;

-- ---- reactions ----
select set_config('request.jwt.claim.sub', 'a1300000-0000-4000-8000-00000000000a', false);
select set_config('test.chat', public.create_direct_conversation('b1300000-0000-4000-8000-00000000000b')::text, false);
insert into public.messages (id, conversation_id, sender_id, client_id, kind, body)
values ('d1300000-0000-4000-8000-000000000001', current_setting('test.chat')::uuid,
        'a1300000-0000-4000-8000-00000000000a', gen_random_uuid(), 'text', 'hello');

select set_config('request.jwt.claim.sub', 'b1300000-0000-4000-8000-00000000000b', false);
insert into public.message_reactions (message_id, user_id, emoji)
values ('d1300000-0000-4000-8000-000000000001', 'b1300000-0000-4000-8000-00000000000b', '🔥');
-- Reacting again replaces the emoji.
insert into public.message_reactions (message_id, user_id, emoji)
values ('d1300000-0000-4000-8000-000000000001', 'b1300000-0000-4000-8000-00000000000b', '❤️')
on conflict (message_id, user_id) do update set message_id = excluded.message_id, user_id = excluded.user_id, emoji = excluded.emoji;
do $$
begin
  if (select string_agg(emoji, '') from public.message_reactions where message_id = 'd1300000-0000-4000-8000-000000000001') <> '❤️' then
    raise exception 'a second reaction did not replace the first';
  end if;
  begin
    insert into public.message_reactions (message_id, user_id, emoji)
    values ('d1300000-0000-4000-8000-000000000001', 'a1300000-0000-4000-8000-00000000000a', '🔥');
    raise exception 'reacted as someone else';
  exception when insufficient_privilege then null;
  end;
  begin
    update public.message_reactions set emoji = 'buy now' where user_id = 'b1300000-0000-4000-8000-00000000000b';
    raise exception 'free text was stored as a reaction';
  exception when check_violation then null;
  end;
end $$;

-- A stranger neither sees nor adds reactions.
select set_config('request.jwt.claim.sub', 'c1300000-0000-4000-8000-00000000000c', false);
do $$
begin
  if exists (select 1 from public.message_reactions) then raise exception 'a stranger saw reactions'; end if;
  begin
    insert into public.message_reactions (message_id, user_id, emoji)
    values ('d1300000-0000-4000-8000-000000000001', 'c1300000-0000-4000-8000-00000000000c', '🔥');
    raise exception 'a stranger reacted';
  exception when insufficient_privilege then null;
  end;
end $$;

-- Asha cannot remove Ben's reaction.
select set_config('request.jwt.claim.sub', 'a1300000-0000-4000-8000-00000000000a', false);
delete from public.message_reactions where message_id = 'd1300000-0000-4000-8000-000000000001';
do $$
begin
  if not exists (select 1 from public.message_reactions where message_id = 'd1300000-0000-4000-8000-000000000001') then
    raise exception 'someone else''s reaction was removed';
  end if;
end $$;

-- ---- song of the day ----
select set_config('request.jwt.claim.sub', 'b1300000-0000-4000-8000-00000000000b', false);
select public.set_daily_song('itunes:1', 'Kesariya', 'Arijit Singh', null, null, null, 1000);
select public.set_daily_song('itunes:2', 'Ilahi', 'Pritam & Arijit Singh', null, null, null, 1000);
-- The server sets day and time, whatever the client sends.
update public.daily_songs set created_at = '2030-01-01', day = '2030-01-01' where user_id = 'b1300000-0000-4000-8000-00000000000b';
do $$
begin
  if (select count(*) from public.daily_songs where user_id = 'b1300000-0000-4000-8000-00000000000b') <> 1 then
    raise exception 'two songs for one day';
  end if;
  if exists (select 1 from public.daily_songs where user_id = 'b1300000-0000-4000-8000-00000000000b' and (created_at > now() or day > current_date + 1)) then
    raise exception 'a client chose its own day';
  end if;
  begin
    insert into public.daily_songs (user_id, day, song_id, title, artist_names)
    values ('a1300000-0000-4000-8000-00000000000a', current_date, 'itunes:9', 'x', 'y');
    raise exception 'picked a song for someone else';
  exception when insufficient_privilege then null;
  end;
end $$;

select set_config('request.jwt.claim.sub', 'a1300000-0000-4000-8000-00000000000a', false);
do $$
begin
  if (select title from public.daily_song_feed() where username = 'ben_13') is distinct from 'Ilahi' then
    raise exception 'a follower did not see the current pick';
  end if;
end $$;
select set_config('request.jwt.claim.sub', 'c1300000-0000-4000-8000-00000000000c', false);
do $$
begin
  if exists (select 1 from public.daily_song_feed()) then raise exception 'a stranger saw a daily song'; end if;
end $$;

-- Yesterday's pick leaves the feed after 24 hours (the trigger is bypassed to age the row).
reset role;
alter table public.daily_songs disable trigger daily_songs_stamp;
update public.daily_songs set created_at = now() - interval '25 hours' where user_id = 'b1300000-0000-4000-8000-00000000000b';
alter table public.daily_songs enable trigger daily_songs_stamp;
set role authenticated;
select set_config('request.jwt.claim.sub', 'a1300000-0000-4000-8000-00000000000a', false);
do $$
begin
  if exists (select 1 from public.daily_song_feed() where username = 'ben_13') then raise exception 'an old pick was still in the feed'; end if;
end $$;

-- ---- taste match ----
insert into public.library_songs (user_id, kind, song_id, title, artist_names) values
  ('a1300000-0000-4000-8000-00000000000a', 'liked', 'itunes:1', 'One', 'Arijit Singh'),
  ('a1300000-0000-4000-8000-00000000000a', 'saved', 'itunes:1', 'One', 'Arijit Singh'),
  ('a1300000-0000-4000-8000-00000000000a', 'liked', 'itunes:2', 'Two', 'Pritam & Arijit Singh');
select set_config('request.jwt.claim.sub', 'b1300000-0000-4000-8000-00000000000b', false);
insert into public.library_songs (user_id, kind, song_id, title, artist_names) values
  ('b1300000-0000-4000-8000-00000000000b', 'liked', 'itunes:1', 'One', 'arijit singh'),
  ('b1300000-0000-4000-8000-00000000000b', 'liked', 'itunes:4', 'Four', 'Drake'),
  ('b1300000-0000-4000-8000-00000000000b', 'liked', 'itunes:5', 'Five', 'Drake');

select set_config('request.jwt.claim.sub', 'a1300000-0000-4000-8000-00000000000a', false);
do $$
declare m record;
begin
  select * into m from public.taste_match('b1300000-0000-4000-8000-00000000000b');
  if m.score is not null then raise exception 'scored a library of two songs (the same song liked and saved counts once)'; end if;
end $$;
insert into public.library_songs (user_id, kind, song_id, title, artist_names) values
  ('a1300000-0000-4000-8000-00000000000a', 'liked', 'itunes:3', 'Three', 'Shreya Ghoshal');
do $$
declare m record;
begin
  -- Artists: 1 of min(3, 2) shared; songs: 1 of 3. 100 * (0.65 * 1/2 + 0.35 * 1/3) = 44.2
  select * into m from public.taste_match('b1300000-0000-4000-8000-00000000000b');
  if m.score is distinct from 44 or m.shared_songs <> 1 or m.shared_artists <> array['Arijit Singh'] then
    raise exception 'unexpected taste match: %', m;
  end if;
  if (select score from public.taste_match('a1300000-0000-4000-8000-00000000000a')) is not null then raise exception 'matched with myself'; end if;
end $$;

-- Ben does not follow Asha back, so nothing about her library leaks to him.
select set_config('request.jwt.claim.sub', 'b1300000-0000-4000-8000-00000000000b', false);
do $$
declare m record;
begin
  select * into m from public.taste_match('a1300000-0000-4000-8000-00000000000a');
  if m.score is not null or m.shared_songs <> 0 or cardinality(m.shared_artists) <> 0 then
    raise exception 'taste match leaked a private library: %', m;
  end if;
end $$;

-- After a block, a direct chat takes no more reactions.
insert into public.blocks (blocker_id, blocked_id)
values ('b1300000-0000-4000-8000-00000000000b', 'a1300000-0000-4000-8000-00000000000a');
select set_config('request.jwt.claim.sub', 'a1300000-0000-4000-8000-00000000000a', false);
do $$
begin
  begin
    insert into public.message_reactions (message_id, user_id, emoji)
    values ('d1300000-0000-4000-8000-000000000001', 'a1300000-0000-4000-8000-00000000000a', '🔥');
    raise exception 'reacted in a blocked chat';
  exception when insufficient_privilege then null;
  end;
end $$;

reset role;
select 'ALL REACTION, DAILY SONG AND TASTE CHECKS PASSED' as result;
