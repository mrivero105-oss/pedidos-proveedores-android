-- ============================================================================
-- Isaac Orders <-> Isaac POS (Supabase PostgreSQL 17)
-- Habilita sincronización controlada de asignaciones producto -> proveedor
-- desde la app Android hacia Supabase sin abrir permisos directos de escritura
-- (INSERT/UPDATE/DELETE) sobre ninguna tabla a los roles anon/authenticated.
--
-- Principio de mínimo privilegio:
--   - Las tablas `cloud_productos`, `cloud_proveedores` y `cloud_producto_proveedor`
--     permanecen en SOLO LECTURA para `anon` y `authenticated`.
--   - La app Android únicamente puede invocar `public.rpc_assign_products_to_provider`,
--     que valida parámetros, crea/actualiza el proveedor (sin borrar teléfono/notas
--     existentes) y vincula los `producto_id` reales de `cloud_productos`.
--   - Nunca modifica ni elimina filas de `cloud_productos`.
--
-- Cómo aplicar:
--   1. Abre tu proyecto en Supabase -> SQL Editor -> New query
--   2. Pega y ejecuta este script completo (es 100% idempotente).
-- ============================================================================

create or replace function public.rpc_assign_products_to_provider(
  p_proveedor_nombre text,
  p_producto_ids text[],
  p_telefono_whatsapp text default '',
  p_notas text default '',
  p_unidad_pedido text default null,
  p_costo_unitario numeric default null,
  p_replace_existing boolean default true
)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_clean_name text := btrim(coalesce(p_proveedor_nombre, ''));
  v_clean_phone text := btrim(coalesce(p_telefono_whatsapp, ''));
  v_clean_notes text := btrim(coalesce(p_notas, ''));
  v_clean_unit text := nullif(btrim(coalesce(p_unidad_pedido, '')), '');
  v_clean_ids text[];
  v_provider_id bigint;
  v_assigned_count integer := 0;
begin
  if length(v_clean_name) = 0 or length(v_clean_name) > 180 then
    raise exception 'Nombre de proveedor inválido (1..180 caracteres).'
      using errcode = '22023';
  end if;

  if p_costo_unitario is not null and p_costo_unitario < 0 then
    raise exception 'El costo unitario no puede ser negativo.'
      using errcode = '22023';
  end if;

  select coalesce(array_agg(distinct btrim(x)), array[]::text[])
    into v_clean_ids
  from unnest(coalesce(p_producto_ids, array[]::text[])) as t(x)
  where length(btrim(coalesce(x, ''))) > 0;

  if coalesce(array_length(v_clean_ids, 1), 0) = 0 then
    raise exception 'Debes indicar al menos un producto_id válido.'
      using errcode = '22023';
  end if;

  if array_length(v_clean_ids, 1) > 500 then
    raise exception 'Máximo 500 productos por lote de sincronización.'
      using errcode = '22023';
  end if;

  -- 1. Buscar o crear el proveedor en cloud_proveedores (sin borrar teléfono ni notas previas)
  select id into v_provider_id
  from public.cloud_proveedores
  where lower(btrim(nombre)) = lower(v_clean_name)
  limit 1;

  if v_provider_id is null then
    insert into public.cloud_proveedores (
      nombre, telefono_whatsapp, notas, activo, creado_el, actualizado_el
    )
    values (
      v_clean_name, v_clean_phone, v_clean_notes, true, now(), now()
    )
    returning id into v_provider_id;
  else
    update public.cloud_proveedores
    set activo = true,
        telefono_whatsapp = case when v_clean_phone <> '' then v_clean_phone else telefono_whatsapp end,
        notas = case when v_clean_notes <> '' then v_clean_notes else notas end,
        actualizado_el = now()
    where id = v_provider_id;
  end if;

  -- 2. Si se solicita reemplazo, quitar vínculos previos con otros proveedores para evitar duplicidad
  if coalesce(p_replace_existing, true) then
    delete from public.cloud_producto_proveedor
    where producto_id = any(v_clean_ids)
      and proveedor_id <> v_provider_id;
  end if;

  -- 3. Insertar o actualizar vínculos únicamente para productos reales existentes en cloud_productos
  insert into public.cloud_producto_proveedor (
    producto_id,
    proveedor_id,
    unidad_pedido,
    costo_unitario,
    stock_minimo,
    es_principal,
    actualizado_el
  )
  select
    p.id,
    v_provider_id,
    coalesce(v_clean_unit, 'u'),
    p_costo_unitario,
    5,
    true,
    now()
  from public.cloud_productos p
  where p.id = any(v_clean_ids)
  on conflict (producto_id, proveedor_id) do update set
    unidad_pedido = coalesce(v_clean_unit, public.cloud_producto_proveedor.unidad_pedido),
    costo_unitario = coalesce(p_costo_unitario, public.cloud_producto_proveedor.costo_unitario),
    es_principal = true,
    actualizado_el = now();

  get diagnostics v_assigned_count = row_count;

  return jsonb_build_object(
    'proveedor_id', v_provider_id,
    'proveedor_nombre', v_clean_name,
    'productos_asignados', v_assigned_count
  );
end;
$$;

revoke all on function public.rpc_assign_products_to_provider(text, text[], text, text, text, numeric, boolean) from public;
grant execute on function public.rpc_assign_products_to_provider(text, text[], text, text, text, numeric, boolean) to anon, authenticated;
