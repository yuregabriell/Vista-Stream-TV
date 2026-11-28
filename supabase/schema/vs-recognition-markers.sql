begin;
create table if not exists public.vs_skip_markers (
  user_id uuid not null references auth.users(id) on delete cascade,
  episode_key text not null check (episode_key ~ '^(tv|movie):[0-9]+:[0-9]+:[0-9]+$' and length(episode_key)<=64),
  cut_hash text not null check (cut_hash ~ '^[0-9a-f]{64}$'),
  duration_ms bigint not null check (duration_ms between 1 and 43200000),
  segment_type text not null check (segment_type in ('INTRO','RECAP','CREDITS','PREVIEW')),
  mode text not null check (mode in ('manual','learned','auto','hide')),
  start_ms bigint not null,
  end_ms bigint not null,
  client_updated_at bigint not null check (client_updated_at>0),
  primary key(user_id,episode_key,cut_hash,duration_ms,segment_type),
  check ((mode in ('auto','hide') and start_ms=0 and end_ms=0) or
         (mode in ('manual','learned') and start_ms>=0 and end_ms>start_ms and end_ms<=duration_ms)),
  check (mode <> 'learned' or segment_type='INTRO')
);
alter table public.vs_skip_markers enable row level security;
revoke all on public.vs_skip_markers from public,anon,authenticated;
grant select,insert,update on public.vs_skip_markers to authenticated;
create policy "Read own skip markers" on public.vs_skip_markers for select to authenticated using ((select auth.uid())=user_id);
create policy "Insert own skip markers" on public.vs_skip_markers for insert to authenticated with check ((select auth.uid())=user_id);
create policy "Update own skip markers" on public.vs_skip_markers for update to authenticated using ((select auth.uid())=user_id) with check ((select auth.uid())=user_id);
create or replace function public.vs_keep_newer_skip_marker() returns trigger language plpgsql set search_path='' as $$
begin
  if new.client_updated_at < old.client_updated_at then return old; end if;
  return new;
end; $$;
create trigger vs_skip_marker_keep_newer before update on public.vs_skip_markers for each row execute function public.vs_keep_newer_skip_marker();
commit;
