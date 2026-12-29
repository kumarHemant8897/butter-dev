-- In-app account deletion. The caller can only ever delete their own account.
--
-- Deleting the auth user cascades to the profile and from there to everything that belongs to it:
-- follows, requests, library, playlists, messages, reactions, daily songs, blocks and reports.
-- Two things do not follow from the cascades and are handled here:
--   * a direct chat with only one person left cannot be used, so it is removed for both people;
--   * a group is removed when the caller was its last member.
-- Profile photos are files in Storage. SQL cannot remove files, so the app deletes them first.
create or replace function public.delete_my_account()
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  me uuid := (select auth.uid());
begin
  if me is null then
    raise exception 'not signed in' using errcode = '42501';
  end if;

  delete from public.conversations c
  where exists (select 1 from public.conversation_members m where m.conversation_id = c.id and m.user_id = me)
    and (
      c.type = 'direct'
      or not exists (select 1 from public.conversation_members m where m.conversation_id = c.id and m.user_id <> me)
    );

  delete from auth.users where id = me;
end;
$$;

revoke execute on function public.delete_my_account() from public, anon;
grant execute on function public.delete_my_account() to authenticated;

-- Listing and deleting files through the Storage API needs SELECT as well. Limited to the user's own
-- folder, so nobody can list other people's files.
create policy "users see their own avatar files"
  on storage.objects for select to authenticated
  using (bucket_id = 'avatars' and (storage.foldername(name))[1] = (select auth.uid())::text);
