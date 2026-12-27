-- ============================================================================
-- Isaac Orders <-> Isaac POS (Supabase PostgreSQL 17)
-- Tabla de telemetría (heartbeat) de ejecuciones del sincronizador del PC.
-- Permite que la app Android muestre en tiempo real si el servidor PC está
-- sincronizando correctamente (< 30 min), retrasado (> 30 min) o con error.
--
-- Principio de mínimo privilegio:
--   - `anon` y `authenticated` solo tienen SELECT sobre `cloud_sync_runs`.
--   - Solo `service_role` (script PC) puede escribir mediante RPC `rpc_report_sync_run`.
-- ============================================================================

create table if not exists public.cloud_sync_runs (
  id bigint generated always as identity primary key,
  source text not null default 'pc',
  status text not null check (status in ('ok', 'warning', 'error')),
  products_synced integer not null default 0,
  suppliers_synced integer not null default 0,
  message text not null default '',
  finished_at timestamptz not null default now()
);

create index if not exists cloud_sync_runs_finished_at_idx
  on public.cloud_sync_runs (finished_at desc);

alter table public.cloud_sync_runs enable row level security;

drop policy if exists cloud_sync_runs_read_policy on public.cloud_sync_runs;
create policy cloud_sync_runs_read_policy
  on public.cloud_sync_runs
  for select
  to anon, authenticated
  using (true);

grant select on public.cloud_sync_runs to anon, authenticated;

create or replace function public.rpc_report_sync_run(
  p_source text,
  p_status text,
  p_products_synced integer default 0,
  p_suppliers_synced integer default 0,
  p_message text default ''
)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_status text := lower(btrim(coalesce(p_status, 'ok')));
begin
  if v_status not in ('ok', 'warning', 'error') then
    v_status := 'warning';
  end if;

  insert into public.cloud_sync_runs (
    source, status, products_synced, suppliers_synced, message, finished_at
  )
  values (
    coalesce(nullif(btrim(p_source), ''), 'pc'),
    v_status,
    greatest(coalesce(p_products_synced, 0), 0),
    greatest(coalesce(p_suppliers_synced, 0), 0),
    left(coalesce(p_message, ''), 500),
    now()
  );

  -- Retener solo los últimos 200 latidos para mantener la tabla liviana
  delete from public.cloud_sync_runs
  where id not in (
    select id from public.cloud_sync_runs order by finished_at desc, id desc limit 200
  );
end;
$$;

revoke all on function public.rpc_report_sync_run(text, text, integer, integer, text) from public, anon, authenticated;
grant execute on function public.rpc_report_sync_run(text, text, integer, integer, text) to service_role;

notify pgrst, 'reload schema';
