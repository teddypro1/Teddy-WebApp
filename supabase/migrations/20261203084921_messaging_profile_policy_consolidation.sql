begin;

drop policy if exists messaging_profiles_shared_conversation_select on public.profiles;
drop policy if exists "Users can view their own profile" on public.profiles;

create policy "Users can view their own profile"
    on public.profiles
    for select to authenticated
    using (
        id = (select auth.uid())
        or exists (
            select 1
            from public.conversation_members mine
            join public.conversation_members peer
              on peer.conversation_id = mine.conversation_id
            where mine.user_id = (select auth.uid())
              and mine.membership_state = 'active'
              and peer.user_id = profiles.id
              and peer.membership_state = 'active'
        )
    );

commit;