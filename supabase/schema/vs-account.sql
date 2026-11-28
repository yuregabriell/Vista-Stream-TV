-- Additive VistaStream account support. Run once in the existing Vista Cloud project.
-- Existing auth.users UUIDs and vs_user_data rows are not modified or replaced.
begin;

create schema if not exists vs_private;
revoke all on schema vs_private from public, anon, authenticated;

-- Reserve hashes rather than retaining additional copies of email addresses.
-- This registry includes all existing accounts in the shared Auth project and
-- all addresses successfully assigned from this migration onward.
create table if not exists public.vs_reserved_emails (
  email_hash text primary key check (email_hash ~ '^[0-9a-f]{64}$'),
  reserved_at timestamptz not null default now()
);
alter table public.vs_reserved_emails enable row level security;
revoke all on public.vs_reserved_emails from public, anon, authenticated;
grant select on public.vs_reserved_emails to service_role;

insert into public.vs_reserved_emails(email_hash)
select distinct encode(sha256(convert_to(lower(btrim(email)), 'UTF8')), 'hex')
from auth.users where email is not null and btrim(email) <> ''
on conflict do nothing;

create or replace function vs_private.reserve_auth_email()
returns trigger language plpgsql security definer set search_path = ''
as $$
declare new_hash text;
begin
  if new.email is null or btrim(new.email) = '' then return new; end if;
  if tg_op = 'UPDATE' then
    if lower(btrim(new.email)) is not distinct from lower(btrim(old.email)) then return new; end if;
  end if;
  new_hash := pg_catalog.encode(pg_catalog.sha256(pg_catalog.convert_to(lower(btrim(new.email)), 'UTF8')), 'hex');
  insert into public.vs_reserved_emails(email_hash) values(new_hash);
  return new;
exception when unique_violation then
  raise exception 'This email is already reserved' using errcode = '23505';
end; $$;
revoke all on function vs_private.reserve_auth_email() from public, anon, authenticated;
drop trigger if exists vs_reserve_auth_email on auth.users;
create trigger vs_reserve_auth_email
before insert or update of email on auth.users
for each row execute function vs_private.reserve_auth_email();

-- New QR requests are separate from the previous VistaID device pairings.
create table if not exists public.vs_device_pairings (
  id uuid primary key,
  poll_secret_hash text not null check (poll_secret_hash ~ '^[0-9a-f]{64}$'),
  verification_code text not null check (verification_code ~ '^[0-9]{6}$'),
  approved_user uuid references auth.users(id) on delete cascade,
  status text not null default 'pending' check (status in ('pending','approved','redeemed')),
  expires_at timestamptz not null default now() + interval '2 minutes',
  created_at timestamptz not null default now()
);
create index if not exists vs_device_pairings_expiry on public.vs_device_pairings(expires_at);
create index if not exists vs_device_pairings_owner on public.vs_device_pairings(approved_user);
alter table public.vs_device_pairings enable row level security;
revoke all on public.vs_device_pairings from public, anon, authenticated;
grant select, insert, update, delete on public.vs_device_pairings to service_role;
commit;
