-- Behavioural checks for migration 14: account deletion.
-- Every check raises on failure. Run inside a transaction that is rolled back.
-- People: Asha (a) deletes her account; Ben (b) and Cara (c) stay.

insert into auth.users (id, email, raw_user_meta_data) values
  ('a0000000-0000-4000-8000-00000000000a', 'asha@example.com', '{"username":"asha_del","display_name":"Asha"}'),
  ('b0000000-0000-4000-8000-00000000000b', 'ben@example.com',  '{"username":"ben_del","display_name":"Ben"}'),
  ('c0000000-0000-4000-8000-00000000000c', 'cara@example.com', '{"username":"cara_del","display_name":"Cara"}');
insert into public.follows (follower_id, followee_id) values
  ('a0000000-0000-4000-8000-00000000000a', 'b0000000-0000-4000-8000-00000000000b'),
  ('b0000000-0000-4000-8000-00000000000b', 'a0000000-0000-4000-8000-00000000000a'),
  ('a0000000-0000-4000-8000-00000000000a', 'c0000000-0000-4000-8000-00000000000c'),
  ('b0000000-0000-4000-8000-00000000000b', 'c0000000-0000-4000-8000-00000000000c');

-- Signed-out callers are refused.
do $$
begin
  if has_function_privilege('anon', 'public.delete_my_account()', 'execute') then
    raise exception 'anon can call delete_my_account';
  end if;
end $$;

set role authenticated;

-- Asha has a chat with Ben, a group with both, and a playlist.
select set_config('request.jwt.claim.sub', 'a0000000-0000-4000-8000-00000000000a', false);
do $$
declare g uuid; dm uuid;
begin
  dm := public.create_direct_conversation('b0000000-0000-4000-8000-00000000000b');
  g := public.create_group_conversation('Weekend', array[
    'b0000000-0000-4000-8000-00000000000b', 'c0000000-0000-4000-8000-00000000000c']::uuid[]);
  insert into public.messages (conversation_id, sender_id, client_id, kind, body) values
    (dm, 'a0000000-0000-4000-8000-00000000000a', 'e0000000-0000-4000-8000-000000000001', 'text', 'hi Ben'),
    (g,  'a0000000-0000-4000-8000-00000000000a', 'e0000000-0000-4000-8000-000000000002', 'text', 'hi all');
  insert into public.playlists (owner_id, title) values ('a0000000-0000-4000-8000-00000000000a', 'Mine');
end $$;

-- Ben answers in the group and has his own chat with Cara: both must survive.
select set_config('request.jwt.claim.sub', 'b0000000-0000-4000-8000-00000000000b', false);
do $$
declare g uuid;
begin
  select id into g from public.my_conversations() where type = 'group';
  insert into public.messages (conversation_id, sender_id, client_id, kind, body) values
    (g, 'b0000000-0000-4000-8000-00000000000b', 'e0000000-0000-4000-8000-000000000003', 'text', 'hi Asha');
  perform public.create_direct_conversation('c0000000-0000-4000-8000-00000000000c');
end $$;

select set_config('request.jwt.claim.sub', 'a0000000-0000-4000-8000-00000000000a', false);
select public.delete_my_account();
reset role;

do $$
declare a uuid := 'a0000000-0000-4000-8000-00000000000a'; b uuid := 'b0000000-0000-4000-8000-00000000000b'; c uuid := 'c0000000-0000-4000-8000-00000000000c';
begin
  if exists (select 1 from auth.users where id = a) then raise exception 'the login still exists'; end if;
  if exists (select 1 from public.profiles where id = a) then raise exception 'the profile still exists'; end if;
  if exists (select 1 from public.playlists where owner_id = a) then raise exception 'playlists still exist'; end if;
  if exists (select 1 from public.follows where a in (follower_id, followee_id)) then raise exception 'follows still exist'; end if;
  if exists (select 1 from public.messages where sender_id = a) then raise exception 'messages still exist'; end if;
  if (select count(*) from auth.users where id in (b, c)) <> 2 then raise exception 'someone else was deleted'; end if;
  if (select follower_count from public.profiles where id = b) <> 0 then raise exception 'follower count of Ben is wrong'; end if;
  if (select follower_count from public.profiles where id = c) <> 1 then raise exception 'follower count of Cara is wrong'; end if;
  if (select count(*) from public.conversations v join public.conversation_members m on m.conversation_id = v.id
      where v.type = 'direct' and m.user_id = b) <> 1 then
    raise exception 'Ben should keep only his chat with Cara';
  end if;
  if (select count(*) from public.messages where sender_id = b) <> 1 then raise exception 'a group message of Ben was lost'; end if;
end $$;

-- The last member of a group leaving with their account removes the group.
delete from public.conversation_members where user_id = 'c0000000-0000-4000-8000-00000000000c'
  and conversation_id in (select id from public.conversations where type = 'group');
set role authenticated;
select set_config('request.jwt.claim.sub', 'b0000000-0000-4000-8000-00000000000b', false);
select public.delete_my_account();
reset role;
do $$
begin
  if exists (select 1 from public.conversations where title = 'Weekend') then raise exception 'an empty group was left behind'; end if;
end $$;

-- Without a user in the request the function refuses.
set role authenticated;
select set_config('request.jwt.claim.sub', '', false);
do $$
begin
  perform public.delete_my_account();
  raise exception 'delete_my_account ran without a user';
exception when insufficient_privilege then null;
end $$;
reset role;

select 'ALL CHECKS PASSED' as result;
