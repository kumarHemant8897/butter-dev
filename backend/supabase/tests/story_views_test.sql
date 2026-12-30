-- Behavioural checks for migration 15: who saw a song-of-the-day story.
-- Every check raises on failure. Run inside a transaction that is rolled back.
-- Ben (b) and Cara (c) follow Asha (a). Dev (d) follows nobody.

insert into auth.users (id, email, raw_user_meta_data) values
  ('a0000000-0000-4000-8000-00000000000a', 'asha@example.com', '{"username":"asha_st","display_name":"Asha"}'),
  ('b0000000-0000-4000-8000-00000000000b', 'ben@example.com',  '{"username":"ben_st","display_name":"Ben"}'),
  ('c0000000-0000-4000-8000-00000000000c', 'cara@example.com', '{"username":"cara_st","display_name":"Cara"}'),
  ('d0000000-0000-4000-8000-00000000000d', 'dev@example.com',  '{"username":"dev_st","display_name":"Dev"}');
insert into public.follows (follower_id, followee_id) values
  ('b0000000-0000-4000-8000-00000000000b', 'a0000000-0000-4000-8000-00000000000a'),
  ('c0000000-0000-4000-8000-00000000000c', 'a0000000-0000-4000-8000-00000000000a');

set role authenticated;

select set_config('request.jwt.claim.sub', 'a0000000-0000-4000-8000-00000000000a', false);
insert into public.daily_songs (user_id, day, song_id, title, artist_names) values
  ('a0000000-0000-4000-8000-00000000000a', current_date, 'itunes:1', 'One', 'Artist');
-- Your own look does not count.
select public.mark_story_seen('a0000000-0000-4000-8000-00000000000a', 'itunes:1');

select set_config('request.jwt.claim.sub', 'b0000000-0000-4000-8000-00000000000b', false);
do $$
begin
  if (select seen from public.daily_song_stories()) then raise exception 'seen before opening'; end if;
  perform public.mark_story_seen('a0000000-0000-4000-8000-00000000000a', 'itunes:1');
  perform public.mark_story_seen('a0000000-0000-4000-8000-00000000000a', 'itunes:1');
  if not (select seen from public.daily_song_stories()) then raise exception 'not seen after opening'; end if;
  begin
    insert into public.daily_song_views (owner_id, day, song_id, viewer_id) values
      ('a0000000-0000-4000-8000-00000000000a', (now() at time zone 'utc')::date, 'itunes:1', 'c0000000-0000-4000-8000-00000000000c');
    raise exception 'Ben recorded a view for Cara';
  exception when insufficient_privilege then null;
  end;
end $$;

-- Cara sees neither Ben's view nor a count.
select set_config('request.jwt.claim.sub', 'c0000000-0000-4000-8000-00000000000c', false);
do $$
begin
  if exists (select 1 from public.daily_song_views) then raise exception 'a follower saw who viewed'; end if;
  if (select view_count from public.daily_song_stories()) <> 0 then raise exception 'a follower saw the count'; end if;
  if exists (select 1 from public.my_story_viewers()) then raise exception 'a follower got a viewer list'; end if;
end $$;

-- Dev is not a follower: nothing to see, and no view can be recorded.
select set_config('request.jwt.claim.sub', 'd0000000-0000-4000-8000-00000000000d', false);
do $$
begin
  perform public.mark_story_seen('a0000000-0000-4000-8000-00000000000a', 'itunes:1');
  if exists (select 1 from public.daily_song_views) then raise exception 'a stranger recorded a view'; end if;
  begin
    insert into public.daily_song_views (owner_id, day, song_id, viewer_id) values
      ('a0000000-0000-4000-8000-00000000000a', (now() at time zone 'utc')::date, 'itunes:1', 'd0000000-0000-4000-8000-00000000000d');
    raise exception 'a stranger inserted a view directly';
  exception when insufficient_privilege then null;
  end;
end $$;

-- Asha sees exactly Ben. A new song is a new story with no views.
select set_config('request.jwt.claim.sub', 'a0000000-0000-4000-8000-00000000000a', false);
do $$
begin
  if (select array_agg(display_name) from public.my_story_viewers()) is distinct from array['Ben'] then raise exception 'viewer list is wrong'; end if;
  if (select view_count from public.daily_song_stories()) <> 1 then raise exception 'view count is wrong'; end if;
  update public.daily_songs set song_id = 'itunes:2' where user_id = 'a0000000-0000-4000-8000-00000000000a';
  if exists (select 1 from public.my_story_viewers()) or (select view_count from public.daily_song_stories()) <> 0 then
    raise exception 'a new song kept the old views';
  end if;
  delete from public.daily_songs where user_id = 'a0000000-0000-4000-8000-00000000000a';
end $$;
reset role;
do $$
begin
  if exists (select 1 from public.daily_song_views where owner_id = 'a0000000-0000-4000-8000-00000000000a') then
    raise exception 'views outlived the story';
  end if;
  if has_function_privilege('anon', 'public.daily_song_stories()', 'execute') or has_table_privilege('anon', 'public.daily_song_views', 'select') then
    raise exception 'signed-out access to stories';
  end if;
end $$;

select 'ALL CHECKS PASSED' as result;
