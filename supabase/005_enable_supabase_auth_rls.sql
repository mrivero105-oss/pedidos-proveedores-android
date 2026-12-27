-- ============================================================================
-- OPCIONAL (ENDURECIMIENTO DE SEGURIDAD CON SUPABASE AUTH)
-- Ejecuta este script SOLO DESPUÉS de:
--   1. Crear tu usuario en Supabase -> Authentication -> Users.
--   2. Iniciar sesión con ese email y contraseña dentro de Isaac Orders
--      (Ajustes -> Conexión Isaac POS -> Sesión segura opcional).
--
-- Efecto: revoca el acceso de lectura/ejecución al rol público `anon` y deja
-- las tablas y RPC disponibles únicamente para usuarios `authenticated`.
-- ============================================================================

revoke select on public.cloud_productos from anon;
revoke select on public.cloud_proveedores from anon;
revoke select on public.cloud_producto_proveedor from anon;
revoke select on public.v_isaac_pos_productos_por_proveedor from anon;
revoke select on public.cloud_sync_runs from anon;

grant select on public.cloud_productos to authenticated;
grant select on public.cloud_proveedores to authenticated;
grant select on public.cloud_producto_proveedor to authenticated;
grant select on public.v_isaac_pos_productos_por_proveedor to authenticated;
grant select on public.cloud_sync_runs to authenticated;

drop policy if exists cloud_sync_runs_read_policy on public.cloud_sync_runs;
create policy cloud_sync_runs_read_policy
  on public.cloud_sync_runs
  for select
  to authenticated
  using (true);

revoke execute on function public.rpc_assign_products_to_provider(text, text[], text, text, text, numeric, boolean) from anon;
grant execute on function public.rpc_assign_products_to_provider(text, text[], text, text, text, numeric, boolean) to authenticated;

notify pgrst, 'reload schema';
