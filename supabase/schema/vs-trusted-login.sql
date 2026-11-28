begin;
create table if not exists public.vs_login_aliases (
  user_id uuid primary key references auth.users(id) on delete cascade,
  email text not null unique check (email = lower(btrim(email)) and length(email) <= 254)
);
create table if not exists public.vs_trusted_devices (
  device_hash text not null check (device_hash ~ '^[0-9a-f]{64}$'),
  user_id uuid not null references auth.users(id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key(device_hash,user_id)
);
create index if not exists vs_trusted_devices_user_idx on public.vs_trusted_devices(user_id);
alter table public.vs_login_aliases enable row level security;
alter table public.vs_trusted_devices enable row level security;
revoke all on public.vs_login_aliases, public.vs_trusted_devices from public, anon, authenticated;
grant select,insert,update,delete on public.vs_login_aliases,public.vs_trusted_devices to service_role;
insert into public.vs_login_aliases(user_id,email)
select u.id,lower(btrim(u.email)) from auth.users u join public.vs_user_data v on v.user_id=u.id
where u.email is not null and btrim(u.email) <> '' on conflict do nothing;

-- Only admin-created accounts carry trusted enrollment metadata. The supplied
-- public email is an alias, never a falsely verified Auth email.
create or replace function vs_private.register_vs_alias()
returns trigger language plpgsql security definer set search_path = ''
as $$
declare alias_email text; device text;
begin
  alias_email := new.raw_app_meta_data->>'vs_login_alias';
  device := new.raw_app_meta_data->>'vs_device_hash';
  if alias_email is null then return new; end if;
  if device is null or not exists(select 1 from public.vs_trusted_devices where device_hash=device) then
    raise exception 'Device not authorized' using errcode='42501';
  end if;
  insert into public.vs_reserved_emails(email_hash)
    values(pg_catalog.encode(pg_catalog.sha256(pg_catalog.convert_to(alias_email,'UTF8')),'hex'));
  insert into public.vs_login_aliases(user_id,email) values(new.id,alias_email);
  insert into public.vs_trusted_devices(device_hash,user_id) values(device,new.id);
  return new;
end; $$;
revoke all on function vs_private.register_vs_alias() from public,anon,authenticated;
drop trigger if exists vs_register_alias on auth.users;
create trigger vs_register_alias after insert on auth.users for each row execute function vs_private.register_vs_alias();

-- Service-only atomic reservation. Previous aliases stay reserved forever.
create or replace function public.vs_link_login_alias(p_user uuid,p_email text)
returns boolean language plpgsql security invoker set search_path = ''
as $$
begin
  if p_email is null or p_email <> lower(btrim(p_email)) or length(p_email)>254 then return false; end if;
  if not exists(select 1 from public.vs_user_data where user_id=p_user) then return false; end if;
  insert into public.vs_reserved_emails(email_hash)
    values(pg_catalog.encode(pg_catalog.sha256(pg_catalog.convert_to(p_email,'UTF8')),'hex'));
  insert into public.vs_login_aliases(user_id,email) values(p_user,p_email)
    on conflict(user_id) do update set email=excluded.email;
  return true;
exception when unique_violation then return false;
end; $$;
revoke all on function public.vs_link_login_alias(uuid,text) from public,anon,authenticated;
grant execute on function public.vs_link_login_alias(uuid,text) to service_role;
grant insert on public.vs_reserved_emails to service_role;
commit;
