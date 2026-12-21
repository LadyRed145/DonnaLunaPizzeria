-- Donna Luna · EFT S9 · Operaciones de negocio transaccionales e idempotentes.
-- Cada operación exitosa guarda su respuesta dentro de la misma transacción.
-- No se almacena la solicitud con datos personales: sólo SHA-256 del JSONB canónico.
create table private.operaciones_idempotentes (
  actor_id uuid not null references public.perfiles(id) on delete cascade,
  clave uuid not null,
  operacion text not null,
  huella bytea not null check (octet_length(huella)=32),
  resultado jsonb,
  creado_en timestamptz not null default now(),
  completado_en timestamptz,
  primary key(actor_id,clave),
  check ((resultado is null) = (completado_en is null))
);
alter table private.operaciones_idempotentes enable row level security;
revoke all on table private.operaciones_idempotentes from public,anon,authenticated;
grant all on table private.operaciones_idempotentes to service_role;

alter table public.clientes add column revision bigint not null default 1 check (revision>=1);
create function private.revision_cliente() returns trigger language plpgsql set search_path='' as $$
begin
  new.revision:=old.revision+1;
  new.actualizado_en:=now();
  return new;
end $$;
revoke all on function private.revision_cliente() from public,anon,authenticated;
create trigger cliente_revision before update on public.clientes for each row execute function private.revision_cliente();

-- La lectura sigue siendo por RLS. Marcar leído también pasa por el contrato idempotente.
revoke update(leido_en) on public.notificaciones from authenticated;
drop policy notificaciones_marcar_leida on public.notificaciones;

create function private.preparar_lineas(p_lineas jsonb) returns jsonb
language plpgsql set search_path='' as $$
declare
  v_items jsonb; v_sub numeric; v_pizza numeric; v_elegible numeric; v_cant integer; v_promo integer;
  v_vol numeric; v_desc numeric;
begin
  if p_lineas is null or jsonb_typeof(p_lineas) <> 'array' then raise exception 'LINEAS_INVALIDAS'; end if;
  if jsonb_array_length(p_lineas) not between 1 and 100 then raise exception 'LINEAS_INVALIDAS'; end if;
  if exists(select 1 from jsonb_array_elements(p_lineas) x where
    jsonb_typeof(x) <> 'object' or not (x ? 'variante_id' and x ? 'cantidad') or
    jsonb_typeof(x->'cantidad') is distinct from 'number' or (x->>'cantidad') !~ '^[0-9]+$' or
    jsonb_typeof(x->'variante_id') is distinct from 'string' or
    (x - 'variante_id' - 'cantidad') <> '{}'::jsonb
  ) then raise exception 'LINEAS_INVALIDAS'; end if;
  if exists(select 1 from jsonb_to_recordset(p_lineas) as x(variante_id uuid,cantidad integer)
            where variante_id is null or cantidad not between 1 and 100) then raise exception 'CANTIDAD_INVALIDA'; end if;
  if (select count(distinct variante_id) from jsonb_to_recordset(p_lineas) as x(variante_id uuid,cantidad integer))
      <> jsonb_array_length(p_lineas) then raise exception 'VARIANTE_DUPLICADA'; end if;
  if (select sum(cantidad) from jsonb_to_recordset(p_lineas) as x(variante_id uuid,cantidad integer)) >100
  then raise exception 'CANTIDAD_TOTAL_INVALIDA'; end if;
  -- Un solo conjunto de precios/recetas; el cliente sólo envía variantes y cantidades.
  select max(porcentaje) into v_promo from public.promociones
    where activa and extract(isodow from (now() at time zone 'America/Santiago'))::smallint=any(dias_iso);
  with lineas as (
    select x.cantidad,v.id variante_id,p.id producto_id,p.nombre,p.categoria,v.tamano,v.precio,
      (select jsonb_object_agg(r.ingrediente_id::text,r.porciones) from public.recetas r where r.variante_id=v.id) receta,
      exists(select 1 from public.promocion_productos pp join public.promociones pr on pr.id=pp.promocion_id
        where pp.producto_id=p.id and pr.activa and pr.porcentaje=v_promo
          and extract(isodow from (now() at time zone 'America/Santiago'))::smallint=any(pr.dias_iso)) elegible
    from jsonb_to_recordset(p_lineas) as x(variante_id uuid,cantidad integer)
    join public.variantes_producto v on v.id=x.variante_id and v.activo
    join public.productos p on p.id=v.producto_id and p.activo
  )
  select jsonb_agg(jsonb_build_object('variante_id',variante_id,'producto_nombre',nombre,'categoria',categoria,
         'tamano',tamano,'cantidad',cantidad,'precio_unitario',precio,'ingredientes',receta) order by variante_id),
       sum(precio*cantidad),coalesce(sum(precio*cantidad) filter(where categoria='PIZZA'),0),
       coalesce(sum(precio*cantidad) filter(where categoria='PIZZA' and elegible),0),
       coalesce(sum(cantidad) filter(where categoria='PIZZA'),0)
  into v_items,v_sub,v_pizza,v_elegible,v_cant from lineas;
  if v_items is null or jsonb_array_length(v_items)<>jsonb_array_length(p_lineas)
     or exists(select 1 from jsonb_array_elements(v_items) x where jsonb_typeof(x->'ingredientes') is distinct from 'object') then
    raise exception 'PRODUCTO_O_RECETA_NO_DISPONIBLE';
  end if;
  v_vol:=case when v_cant>3 then round(v_pizza*0.10,0) else 0 end;
  v_desc:=round((v_elegible-case when v_cant>3 then round(v_elegible*0.10,0) else 0 end)*coalesce(v_promo,0)/100,0);
  return jsonb_build_object('items',v_items,'subtotal',v_sub,'descuento_volumen',v_vol,'descuento_promocion',v_desc);
end $$;

-- Convierte la foto de receta por variante en cantidades agregadas por ingrediente.
create function private.requeridos(p_items jsonb) returns jsonb language sql immutable set search_path='' as $$
  select coalesce(jsonb_object_agg(ingrediente,porciones),'{}'::jsonb)
  from (select kv.key ingrediente,sum(kv.value::bigint*(x->>'cantidad')::bigint) porciones
    from jsonb_array_elements(coalesce(p_items,'[]'::jsonb)) x
    cross join lateral jsonb_each_text(x->'ingredientes') kv group by kv.key) s;
$$;

create function private.lineas_guardadas(p_pedido uuid) returns jsonb language sql stable set search_path='' as $$
  select coalesce(jsonb_agg(jsonb_build_object('cantidad',cantidad,'ingredientes',ingredientes) order by variante_id),'[]'::jsonb)
  from public.pedido_items where pedido_id=p_pedido;
$$;

-- Inventario aplica diferencia neta entre pedido anterior y nuevo. Toda escritura comercial
-- se serializa por pizzería; además se bloquean ingredientes en orden determinista.
create function private.ajustar_stock(p_antes jsonb,p_despues jsonb) returns jsonb
language plpgsql set search_path='' as $$
declare v_faltantes jsonb; v_ids uuid[];
begin
  select array_agg(k::uuid order by k::uuid) into v_ids from (
    select jsonb_object_keys(p_antes) k union select jsonb_object_keys(p_despues) k
  ) s;
  if v_ids is null then return '{}'::jsonb; end if;
  if (select count(*) from public.ingredientes where id=any(v_ids)) <> cardinality(v_ids) then raise exception 'INGREDIENTE_DESCONOCIDO'; end if;
  perform id from public.ingredientes where id=any(v_ids) order by id for update;
  select coalesce(jsonb_object_agg(i.nombre,delta-i.stock),'{}'::jsonb) into v_faltantes
  from public.ingredientes i
  cross join lateral (select coalesce((p_despues->>i.id::text)::bigint,0)-coalesce((p_antes->>i.id::text)::bigint,0) delta) d
  where i.id=any(v_ids) and delta>i.stock;
  if v_faltantes<>'{}'::jsonb then return v_faltantes; end if;
  update public.ingredientes i set stock=i.stock+coalesce((p_antes->>i.id::text)::bigint,0)-coalesce((p_despues->>i.id::text)::bigint,0),actualizado_en=now()
  where id=any(v_ids) and coalesce((p_antes->>i.id::text)::bigint,0)<>coalesce((p_despues->>i.id::text)::bigint,0);
  return '{}'::jsonb;
end $$;

create function private.guardar_lineas(p_pedido uuid,p_items jsonb) returns void language sql set search_path='' as $$
  insert into public.pedido_items(pedido_id,variante_id,producto_nombre,categoria,tamano,cantidad,precio_unitario,ingredientes)
  select p_pedido,variante_id,producto_nombre,categoria,tamano,cantidad,precio_unitario,ingredientes
  from jsonb_to_recordset(p_items) as x(variante_id uuid,producto_nombre text,categoria public.categoria_producto,
    tamano text,cantidad integer,precio_unitario numeric,ingredientes jsonb);
$$;

create function private.repartidor_disponible(p_zona public.zona_entrega,p_excluir uuid default null) returns uuid
language sql stable set search_path='' as $$
  select r.id from public.repartidores r where r.activo and
  not exists(select 1 from public.pedidos p where p.repartidor_id=r.id and p.eliminado_en is null
    and p.estado in ('EN_PREPARACION','LISTO','EN_CAMINO') and p.id is distinct from p_excluir)
  order by case when r.zona=p_zona then 0
    when (p_zona='Norte' and r.zona='Centro') or (p_zona='Costa' and r.zona='Centro') or
         (p_zona='Centro' and r.zona='Norte') then 1 else 2 end,r.nombre limit 1;
$$;

-- Una bandeja y una entrada de outbox por evento. FCM se conectará en el bloque de avisos.
create function private.avisar_estado(p_pedido public.pedidos) returns void
language plpgsql set search_path='' as $$
declare v_usuario uuid; v_aviso uuid;
begin
  if p_pedido.estado not in ('EN_CAMINO','ENTREGADO','RECHAZADO') then return; end if;
  select c.usuario_id into v_usuario from public.clientes c join public.perfiles u on u.id=c.usuario_id
    where c.id=p_pedido.cliente_id and c.eliminado_en is null and u.activo;
  if v_usuario is null then return; end if;
  insert into public.notificaciones(usuario_id,pedido_id,tipo,titulo,mensaje,clave_deduplicacion)
    values(v_usuario,p_pedido.id,'ESTADO','Donna Luna · Pedido #'||p_pedido.numero,
      case p_pedido.estado when 'EN_CAMINO' then 'Tu pedido está en camino.' when 'ENTREGADO' then 'Tu pedido fue entregado.' else 'Tu pedido fue rechazado.' end,
      'pedido:'||p_pedido.id||':estado:'||p_pedido.estado)
    on conflict(clave_deduplicacion) do nothing returning id into v_aviso;
  if v_aviso is not null then
    insert into private.cola_notificaciones(notificacion_id) values(v_aviso) on conflict(notificacion_id) do nothing;
  end if;
end $$;

-- Validación de la forma de cada comando: campos desconocidos no se ignoran silenciosamente.
create function private.validar_campos(p_datos jsonb,p_esperados text[]) returns void
language plpgsql immutable set search_path='' as $$
begin
  if jsonb_typeof(p_datos) is distinct from 'object' or
     not (p_datos ?& p_esperados) or exists(select 1 from jsonb_object_keys(p_datos) k where not(k=any(p_esperados)))
  then raise exception 'CAMPOS_INVALIDOS'; end if;
end $$;

-- Implementación privada privilegiada, sólo accesible a través del envoltorio invocador o SQL autorizado.
-- Verifica autorización ANTES de consultar el registro de reintentos.
create function private.operar_donna(p_clave uuid,p_operacion text,p_datos jsonb) returns jsonb
language plpgsql security definer set search_path='' as $$
declare
  v_actor uuid:=auth.uid(); v_rol public.rol_donna; v_huella bytea; v_reg private.operaciones_idempotentes%rowtype;
  v_resultado jsonb; v_cliente public.clientes%rowtype; v_pedido public.pedidos%rowtype;
  v_id uuid; v_repartidor uuid; v_aviso public.notificaciones%rowtype;
  v_calculo jsonb; v_antes jsonb; v_faltantes jsonb; v_estado public.estado_pedido; v_personal boolean;
  v_ahora timestamptz:=now();
begin
  if v_actor is null or p_clave is null or p_operacion is null or p_datos is null or
     jsonb_typeof(p_datos)<>'object' or octet_length(p_datos::text)>65536 then raise exception 'SOLICITUD_INVALIDA'; end if;
  select rol into v_rol from public.perfiles where id=v_actor and activo;
  if not found then raise exception 'NO_AUTORIZADO' using errcode='42501'; end if;
  v_personal:=v_rol in ('PERSONAL','ADMIN');
  if p_operacion not in ('cliente_crear','cliente_actualizar','cliente_archivar','pedido_crear','pedido_editar','pedido_estado','pedido_asignar','pedido_archivar','aviso_leer') then
    raise exception 'OPERACION_DESCONOCIDA';
  end if;
  if p_operacion not in ('cliente_crear','cliente_actualizar','aviso_leer') and not v_personal and
     not (p_operacion='pedido_estado' and v_rol='REPARTIDOR') then
    raise exception 'NO_AUTORIZADO' using errcode='42501';
  end if;
  if p_operacion in ('cliente_crear','cliente_actualizar') and not (v_personal or v_rol='CLIENTE') then
    raise exception 'NO_AUTORIZADO' using errcode='42501';
  end if;
  v_huella:=sha256(convert_to(p_datos::text,'UTF8'));
  insert into private.operaciones_idempotentes(actor_id,clave,operacion,huella)
    values(v_actor,p_clave,p_operacion,v_huella) on conflict(actor_id,clave) do nothing;
  select * into strict v_reg from private.operaciones_idempotentes where actor_id=v_actor and clave=p_clave for update;
  if v_reg.operacion<>p_operacion or v_reg.huella<>v_huella then raise exception 'CLAVE_REUTILIZADA_CON_OTRA_SOLICITUD' using errcode='22023'; end if;
  if v_reg.resultado is not null then return v_reg.resultado; end if;

  -- Un único escritor comercial por pizzería; reintentos de la misma clave se coordinan por fila.
  -- No se bloquea una transacción de lectura ni el marcado de avisos.
  if p_operacion<>'aviso_leer' then perform pg_advisory_xact_lock(764519001); end if;

  case p_operacion
  when 'cliente_crear' then
    perform private.validar_campos(p_datos,array['nombre','telefono','correo','direccion','preferencias_compra','propio']);
    if jsonb_typeof(p_datos->'propio') is distinct from 'boolean' then raise exception 'CAMPO_PROPIO_INVALIDO'; end if;
    if not v_personal and not (p_datos->>'propio')::boolean then raise exception 'NO_AUTORIZADO' using errcode='42501'; end if;
    if v_personal and (p_datos->>'propio')::boolean then raise exception 'PERSONAL_NO_ES_CLIENTE'; end if;
    insert into public.clientes(usuario_id,nombre,telefono,correo,direccion,preferencias_compra)
    values(case when (p_datos->>'propio')::boolean then v_actor else null end,btrim(p_datos->>'nombre'),
      nullif(btrim(p_datos->>'telefono'),''),nullif(btrim(p_datos->>'correo'),''),btrim(p_datos->>'direccion'),coalesce(p_datos->>'preferencias_compra',''))
    returning * into v_cliente;
    v_resultado:=jsonb_build_object('id',v_cliente.id,'revision',v_cliente.revision);
  when 'cliente_actualizar' then
    perform private.validar_campos(p_datos,array['id','revision','nombre','telefono','correo','direccion','preferencias_compra']);
    select * into v_cliente from public.clientes where id=(p_datos->>'id')::uuid and eliminado_en is null for update;
    if not found or (not v_personal and v_cliente.usuario_id is distinct from v_actor) then raise exception 'NO_AUTORIZADO_O_NO_EXISTE' using errcode='42501'; end if;
    if v_cliente.revision is distinct from (p_datos->>'revision')::bigint then raise exception 'REVISION_DESACTUALIZADA'; end if;
    update public.clientes set nombre=btrim(p_datos->>'nombre'),telefono=nullif(btrim(p_datos->>'telefono'),''),
      correo=nullif(btrim(p_datos->>'correo'),''),direccion=btrim(p_datos->>'direccion'),
      preferencias_compra=coalesce(p_datos->>'preferencias_compra','')
    where id=v_cliente.id returning * into v_cliente;
    v_resultado:=jsonb_build_object('id',v_cliente.id,'revision',v_cliente.revision);
  when 'cliente_archivar' then
    perform private.validar_campos(p_datos,array['id','revision']);
    select * into v_cliente from public.clientes where id=(p_datos->>'id')::uuid and eliminado_en is null for update;
    if not found then raise exception 'CLIENTE_NO_EXISTE'; end if;
    if v_cliente.revision is distinct from (p_datos->>'revision')::bigint then raise exception 'REVISION_DESACTUALIZADA'; end if;
    if exists(select 1 from public.pedidos where cliente_id=v_cliente.id and eliminado_en is null and estado in ('EN_PREPARACION','LISTO','EN_CAMINO')) then raise exception 'CLIENTE_CON_PEDIDOS_ACTIVOS'; end if;
    update public.clientes set eliminado_en=v_ahora where id=v_cliente.id returning * into v_cliente;
    v_resultado:=jsonb_build_object('id',v_cliente.id,'revision',v_cliente.revision,'archivado',true);
  when 'pedido_crear' then
    perform private.validar_campos(p_datos,array['cliente_id','zona','direccion_entrega','notas','lineas','entrega_estimada_en']);
    select * into v_cliente from public.clientes where id=(p_datos->>'cliente_id')::uuid and eliminado_en is null for update;
    if not found then raise exception 'CLIENTE_NO_EXISTE'; end if;
    v_calculo:=private.preparar_lineas(p_datos->'lineas');
    v_faltantes:=private.ajustar_stock('{}'::jsonb,private.requeridos(v_calculo->'items'));
    v_estado:=case when v_faltantes='{}'::jsonb then 'EN_PREPARACION'::public.estado_pedido else 'RECHAZADO'::public.estado_pedido end;
    if v_estado='EN_PREPARACION' then v_repartidor:=private.repartidor_disponible((p_datos->>'zona')::public.zona_entrega); end if;
    insert into public.pedidos(cliente_id,repartidor_id,idempotencia,estado,zona,direccion_entrega,notas,subtotal,descuento_volumen,descuento_promocion,entrega_estimada_en)
      values(v_cliente.id,v_repartidor,gen_random_uuid(),v_estado,(p_datos->>'zona')::public.zona_entrega,
        btrim(p_datos->>'direccion_entrega'),coalesce(p_datos->>'notas',''),(v_calculo->>'subtotal')::numeric,
        (v_calculo->>'descuento_volumen')::numeric,(v_calculo->>'descuento_promocion')::numeric,(p_datos->>'entrega_estimada_en')::timestamptz)
      returning * into v_pedido;
    perform private.guardar_lineas(v_pedido.id,v_calculo->'items');
    perform private.avisar_estado(v_pedido);
    v_resultado:=jsonb_build_object('id',v_pedido.id,'numero',v_pedido.numero,'revision',v_pedido.revision,'estado',v_pedido.estado,'total',v_pedido.total,'faltantes',v_faltantes);
  when 'pedido_editar' then
    perform private.validar_campos(p_datos,array['id','revision','zona','direccion_entrega','notas','lineas','entrega_estimada_en']);
    select * into v_pedido from public.pedidos where id=(p_datos->>'id')::uuid and eliminado_en is null for update;
    if not found then raise exception 'PEDIDO_NO_EXISTE'; end if;
    if v_pedido.revision is distinct from (p_datos->>'revision')::bigint then raise exception 'REVISION_DESACTUALIZADA'; end if;
    if v_pedido.estado<>'EN_PREPARACION' then raise exception 'PEDIDO_NO_EDITABLE'; end if;
    v_calculo:=private.preparar_lineas(p_datos->'lineas');
    v_antes:=private.requeridos(private.lineas_guardadas(v_pedido.id));
    v_faltantes:=private.ajustar_stock(v_antes,private.requeridos(v_calculo->'items'));
    if v_faltantes<>'{}'::jsonb then raise exception 'STOCK_INSUFICIENTE' using detail=v_faltantes::text; end if;
    delete from public.pedido_items where pedido_id=v_pedido.id;
    perform private.guardar_lineas(v_pedido.id,v_calculo->'items');
    -- Si cambia la zona se recalcula la asignación; de lo contrario conserva la reserva.
    v_repartidor:=case when v_pedido.zona is distinct from (p_datos->>'zona')::public.zona_entrega
       then private.repartidor_disponible((p_datos->>'zona')::public.zona_entrega,v_pedido.id) else v_pedido.repartidor_id end;
    update public.pedidos set zona=(p_datos->>'zona')::public.zona_entrega,direccion_entrega=btrim(p_datos->>'direccion_entrega'),
      notas=coalesce(p_datos->>'notas',''),subtotal=(v_calculo->>'subtotal')::numeric,
      descuento_volumen=(v_calculo->>'descuento_volumen')::numeric,descuento_promocion=(v_calculo->>'descuento_promocion')::numeric,
      entrega_estimada_en=(p_datos->>'entrega_estimada_en')::timestamptz,repartidor_id=v_repartidor
    where id=v_pedido.id returning * into v_pedido;
    v_resultado:=jsonb_build_object('id',v_pedido.id,'numero',v_pedido.numero,'revision',v_pedido.revision,'estado',v_pedido.estado,'total',v_pedido.total);
  when 'pedido_estado' then
    perform private.validar_campos(p_datos,array['id','revision','estado']);
    select * into v_pedido from public.pedidos where id=(p_datos->>'id')::uuid and eliminado_en is null for update;
    if not found then raise exception 'PEDIDO_NO_EXISTE'; end if;
    if not v_personal and not exists(select 1 from public.repartidores r where r.id=v_pedido.repartidor_id and r.usuario_id=v_actor and activo) then
      raise exception 'NO_AUTORIZADO' using errcode='42501'; end if;
    if v_pedido.revision is distinct from (p_datos->>'revision')::bigint then raise exception 'REVISION_DESACTUALIZADA'; end if;
    v_estado:=(p_datos->>'estado')::public.estado_pedido;
    if v_estado is null then raise exception 'ESTADO_INVALIDO'; end if;
    if not v_personal and v_estado not in ('EN_CAMINO','ENTREGADO') then raise exception 'NO_AUTORIZADO' using errcode='42501'; end if;
    if v_estado=v_pedido.estado then
      v_resultado:=jsonb_build_object('id',v_pedido.id,'numero',v_pedido.numero,'revision',v_pedido.revision,'estado',v_pedido.estado,'total',v_pedido.total);
    else
      v_repartidor:=v_pedido.repartidor_id;
      if v_estado='EN_CAMINO' and v_repartidor is null then
        v_repartidor:=private.repartidor_disponible(v_pedido.zona,v_pedido.id);
        if v_repartidor is null then raise exception 'SIN_REPARTIDOR'; end if;
      end if;
      if v_estado='RECHAZADO' and v_pedido.estado='EN_PREPARACION' then
        perform private.ajustar_stock(private.requeridos(private.lineas_guardadas(v_pedido.id)),'{}'::jsonb);
      end if;
      update public.pedidos set estado=v_estado,repartidor_id=v_repartidor where id=v_pedido.id returning * into v_pedido;
      perform private.avisar_estado(v_pedido);
      v_resultado:=jsonb_build_object('id',v_pedido.id,'numero',v_pedido.numero,'revision',v_pedido.revision,'estado',v_pedido.estado,'total',v_pedido.total);
    end if;
  when 'pedido_asignar' then
    perform private.validar_campos(p_datos,array['id','revision','repartidor_id']);
    select * into v_pedido from public.pedidos where id=(p_datos->>'id')::uuid and eliminado_en is null for update;
    if not found then raise exception 'PEDIDO_NO_EXISTE'; end if;
    if v_pedido.revision is distinct from (p_datos->>'revision')::bigint then raise exception 'REVISION_DESACTUALIZADA'; end if;
    if v_pedido.estado not in ('EN_PREPARACION','LISTO') then raise exception 'PEDIDO_NO_ASIGNABLE'; end if;
    v_repartidor:=(p_datos->>'repartidor_id')::uuid;
    if v_repartidor is not null and (not exists(select 1 from public.repartidores where id=v_repartidor and activo) or
       exists(select 1 from public.pedidos where repartidor_id=v_repartidor and id<>v_pedido.id and eliminado_en is null and estado in ('EN_PREPARACION','LISTO','EN_CAMINO'))) then
      raise exception 'REPARTIDOR_NO_DISPONIBLE'; end if;
    if v_repartidor is distinct from v_pedido.repartidor_id then
      update public.pedidos set repartidor_id=v_repartidor where id=v_pedido.id returning * into v_pedido;
    end if;
    v_resultado:=jsonb_build_object('id',v_pedido.id,'revision',v_pedido.revision,'repartidor_id',v_pedido.repartidor_id);
  when 'pedido_archivar' then
    perform private.validar_campos(p_datos,array['id','revision']);
    select * into v_pedido from public.pedidos where id=(p_datos->>'id')::uuid and eliminado_en is null for update;
    if not found then raise exception 'PEDIDO_NO_EXISTE'; end if;
    if v_pedido.revision is distinct from (p_datos->>'revision')::bigint then raise exception 'REVISION_DESACTUALIZADA'; end if;
    if v_pedido.estado in ('LISTO','EN_CAMINO') then raise exception 'PEDIDO_EN_PROCESO_NO_ARCHIVABLE'; end if;
    if v_pedido.estado='EN_PREPARACION' then
      perform private.ajustar_stock(private.requeridos(private.lineas_guardadas(v_pedido.id)),'{}'::jsonb);
      v_estado:='RECHAZADO';
    else v_estado:=v_pedido.estado; end if;
    update public.pedidos set eliminado_en=v_ahora,estado=v_estado where id=v_pedido.id returning * into v_pedido;
    v_resultado:=jsonb_build_object('id',v_pedido.id,'revision',v_pedido.revision,'archivado',true,'estado',v_pedido.estado);
  when 'aviso_leer' then
    perform private.validar_campos(p_datos,array['id']);
    select * into v_aviso from public.notificaciones where id=(p_datos->>'id')::uuid and usuario_id=v_actor for update;
    if not found then raise exception 'NO_AUTORIZADO_O_NO_EXISTE' using errcode='42501'; end if;
    if v_aviso.leido_en is null then
      update public.notificaciones set leido_en=v_ahora where id=v_aviso.id returning * into v_aviso;
    end if;
    v_resultado:=jsonb_build_object('id',v_aviso.id,'leido_en',v_aviso.leido_en);
  end case;
  if v_resultado is null then raise exception 'RESULTADO_AUSENTE'; end if;
  update private.operaciones_idempotentes set resultado=v_resultado,completado_en=now()
    where actor_id=v_actor and clave=p_clave;
  return v_resultado;
end $$;

-- Revocar explícitamente las funciones privadas nuevas. Sólo el orquestador audita rol y clave.
revoke all on function private.preparar_lineas(jsonb),private.requeridos(jsonb),
  private.lineas_guardadas(uuid),private.ajustar_stock(jsonb,jsonb),private.guardar_lineas(uuid,jsonb),
  private.repartidor_disponible(public.zona_entrega,uuid),private.avisar_estado(public.pedidos),
  private.validar_campos(jsonb,text[]),private.operar_donna(uuid,text,jsonb) from public,anon,authenticated;
grant execute on function private.operar_donna(uuid,text,jsonb) to authenticated;

create function public.donna_operar(p_clave uuid,p_operacion text,p_datos jsonb) returns jsonb
language sql security invoker set search_path='' as $$
  select private.operar_donna(p_clave,p_operacion,p_datos);
$$;
revoke all on function public.donna_operar(uuid,text,jsonb) from public,anon,authenticated;
grant execute on function public.donna_operar(uuid,text,jsonb) to authenticated;
