-- Behavioural checks for migration 12: themed mixes are readable by signed-in users only, read-only,
-- and hidden when switched off. Every check raises on failure. Run inside a transaction that is rolled back.

insert into auth.users (id, email, raw_user_meta_data) values
  ('a0000000-0000-4000-8000-00000000000a', 'asha@example.com', '{"username":"asha_m","display_name":"Asha"}');

-- The seed: seven mixes, each with hand-picked songs in order.
do $$
begin
  if (select count(*) from public.mixes) <> 7 then raise exception 'expected 7 seeded mixes'; end if;
  if exists (select 1 from public.mixes m where not exists (select 1 from public.mix_songs s where s.mix_id = m.id)) then
    raise exception 'a seeded mix has no songs';
  end if;
  if exists (select 1 from public.mix_songs where artwork_url is null or external_url is null) then
    raise exception 'a seeded song is missing artwork or its Apple Music link';
  end if;
end $$;

-- An inactive mix disappears for users.
update public.mixes set is_active = false where id = 'heartbreak';

set role authenticated;
select set_config('request.jwt.claim.sub', 'a0000000-0000-4000-8000-00000000000a', false);
do $$
begin
  if (select count(*) from public.mixes) <> 6 then raise exception 'users should see the 6 active mixes'; end if;
  if exists (select 1 from public.mix_songs where mix_id = 'heartbreak') then raise exception 'songs of an inactive mix are visible'; end if;
  if not exists (select 1 from public.mix_songs where mix_id = 'gym') then raise exception 'songs of an active mix are hidden'; end if;

  begin
    insert into public.mixes (id, title) values ('mine', 'Mine');
    raise exception 'a user created a mix';
  exception when insufficient_privilege then null;
  end;
  begin
    update public.mix_songs set title = 'x' where mix_id = 'gym';
    raise exception 'a user edited a mix song';
  exception when insufficient_privilege then null;
  end;
  begin
    delete from public.mix_songs where mix_id = 'gym';
    raise exception 'a user deleted mix songs';
  exception when insufficient_privilege then null;
  end;
end $$;

-- Signed-out visitors see nothing.
reset role;
set role anon;
do $$
begin
  perform 1 from public.mixes;
  raise exception 'anon can read mixes';
exception when insufficient_privilege then null;
end $$;

reset role;
select 'mixes: all checks passed' as result;
