-- El tiempo de preparación no reemplaza al ETA de llegada utilizado por el cron.
alter table public.pedidos add column if not exists preparacion_estimada_en timestamptz;
do $$ begin
 if not exists(select 1 from pg_constraint where conrelid='public.pedidos'::regclass and conname='pedidos_preparacion_antes_entrega') then
  alter table public.pedidos add constraint pedidos_preparacion_antes_entrega
   check (preparacion_estimada_en is null or entrega_estimada_en is null or preparacion_estimada_en <= entrega_estimada_en);
 end if;
end $$;
-- Se conserva firma, privilegios, autorización, cálculo, notificaciones e idempotencia.
create or replace function private.operar_donna(p_clave uuid,p_operacion text,p_datos jsonb) returns jsonb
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
    perform private.validar_campos(p_datos,case when p_datos ? 'preparacion_estimada_en' then array_append(array['cliente_id','zona','direccion_entrega','notas','lineas','entrega_estimada_en'],'preparacion_estimada_en') else array['cliente_id','zona','direccion_entrega','notas','lineas','entrega_estimada_en'] end);
    select * into v_cliente from public.clientes where id=(p_datos->>'cliente_id')::uuid and eliminado_en is null for update;
    if not found then raise exception 'CLIENTE_NO_EXISTE'; end if;
    v_calculo:=private.preparar_lineas(p_datos->'lineas');
    v_faltantes:=private.ajustar_stock('{}'::jsonb,private.requeridos(v_calculo->'items'));
    v_estado:=case when v_faltantes='{}'::jsonb then 'EN_PREPARACION'::public.estado_pedido else 'RECHAZADO'::public.estado_pedido end;
    if v_estado='EN_PREPARACION' then v_repartidor:=private.repartidor_disponible((p_datos->>'zona')::public.zona_entrega); end if;
    insert into public.pedidos(cliente_id,repartidor_id,idempotencia,estado,zona,direccion_entrega,notas,subtotal,descuento_volumen,descuento_promocion,entrega_estimada_en,preparacion_estimada_en)
      values(v_cliente.id,v_repartidor,gen_random_uuid(),v_estado,(p_datos->>'zona')::public.zona_entrega,
        btrim(p_datos->>'direccion_entrega'),coalesce(p_datos->>'notas',''),(v_calculo->>'subtotal')::numeric,
        (v_calculo->>'descuento_volumen')::numeric,(v_calculo->>'descuento_promocion')::numeric,(p_datos->>'entrega_estimada_en')::timestamptz,(p_datos->>'preparacion_estimada_en')::timestamptz)
      returning * into v_pedido;
    perform private.guardar_lineas(v_pedido.id,v_calculo->'items');
    perform private.avisar_estado(v_pedido);
    v_resultado:=jsonb_build_object('id',v_pedido.id,'numero',v_pedido.numero,'revision',v_pedido.revision,'estado',v_pedido.estado,'total',v_pedido.total,'faltantes',v_faltantes);
  when 'pedido_editar' then
    perform private.validar_campos(p_datos,case when p_datos ? 'preparacion_estimada_en' then array_append(array['id','revision','zona','direccion_entrega','notas','lineas','entrega_estimada_en'],'preparacion_estimada_en') else array['id','revision','zona','direccion_entrega','notas','lineas','entrega_estimada_en'] end);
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
      entrega_estimada_en=(p_datos->>'entrega_estimada_en')::timestamptz,
      preparacion_estimada_en=case when p_datos ? 'preparacion_estimada_en' then (p_datos->>'preparacion_estimada_en')::timestamptz else v_pedido.preparacion_estimada_en end,
      repartidor_id=v_repartidor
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
