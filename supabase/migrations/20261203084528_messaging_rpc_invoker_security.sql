begin;

drop policy if exists messaging_profiles_shared_conversation_select on public.profiles;
create policy messaging_profiles_shared_conversation_select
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

alter function public.set_my_presence(boolean) security invoker;
alter function public.list_my_conversations() security invoker;

commit;