-- Pruebas de contrato y efectos transaccionales de las nueve operaciones.
-- Sólo datos ficticios. La transacción se revierte, incluida la secuencia de prueba.
begin;
alter sequence public.pedidos_numero_seq restart with 9000001;
insert into auth.users(id,email,raw_user_meta_data,raw_app_meta_data,aud,role) values
('00000000-0000-4000-8000-000000000601','eft-idem-a@example.invalid','{}','{}','authenticated','authenticated'),
('00000000-0000-4000-8000-000000000602','eft-idem-b@example.invalid','{}','{}','authenticated','authenticated'),
('00000000-0000-4000-8000-000000000603','eft-idem-personal@example.invalid','{}','{}','authenticated','authenticated');
update public.perfiles set rol='PERSONAL' where id='00000000-0000-4000-8000-000000000603';

set local role authenticated;
select set_config('request.jwt.claim.sub','00000000-0000-4000-8000-000000000601',true);
select set_config('request.jwt.claims','{"sub":"00000000-0000-4000-8000-000000000601","role":"authenticated"}',true);
do $$
declare k uuid:=gen_random_uuid(); d jsonb; a jsonb; b jsonb; e jsonb; r jsonb; u uuid;
begin
 d := '{"nombre":"Cliente Ficticio","telefono":null,"correo":null,"direccion":"Dirección de prueba","preferencias_compra":"Margarita","propio":true}';
 a:=public.donna_operar(k,'cliente_crear',d);
 b:=public.donna_operar(k,'cliente_crear',d);
 if a<>b or (select count(*) from public.clientes)<>1 then raise exception 'FAIL cliente replay'; end if;
 u:=(a->>'id')::uuid;
 -- Reutilizar clave con carga diferente debe fallar, sin cambiar datos.
 begin
   perform public.donna_operar(k,'cliente_crear',jsonb_set(d,'{nombre}','"Otro nombre"'));
   raise exception 'FAIL clave alterada';
 exception when invalid_parameter_value then
   if sqlerrm<>'CLAVE_REUTILIZADA_CON_OTRA_SOLICITUD' then raise; end if;
 end;
 begin
   perform public.donna_operar(k,'cliente_actualizar','{}');
   raise exception 'FAIL clave entre operaciones';
 exception when invalid_parameter_value then
   if sqlerrm<>'CLAVE_REUTILIZADA_CON_OTRA_SOLICITUD' then raise; end if;
 end;
 e:=jsonb_build_object('id',u,'revision',1,'nombre','Cliente Actualizado','telefono',null,'correo',null,
    'direccion','Dirección actualizada','preferencias_compra','Margarita');
 k:=gen_random_uuid(); a:=public.donna_operar(k,'cliente_actualizar',e); b:=public.donna_operar(k,'cliente_actualizar',e);
 if a<>b or (a->>'revision')::int<>2 then raise exception 'FAIL cliente update replay'; end if;
 k:=gen_random_uuid();
 begin
   perform public.donna_operar(k,'cliente_actualizar',e);
   raise exception 'FAIL revisión cliente obsoleta';
 exception when raise_exception then if sqlerrm<>'REVISION_DESACTUALIZADA' then raise; end if; end;
 -- El intento fallido no consume la clave; una solicitud corregida sí puede usarla.
 r:=public.donna_operar(k,'cliente_actualizar',jsonb_set(e,'{revision}','2'));
 if (r->>'revision')::int<>3 then raise exception 'FAIL rollback clave cliente'; end if;
 begin
   perform public.donna_operar(gen_random_uuid(),'pedido_crear','{}');
   raise exception 'FAIL cliente crea pedido administrativo';
 exception when insufficient_privilege then null; end;
end $$;

select set_config('request.jwt.claim.sub','00000000-0000-4000-8000-000000000602',true);
select set_config('request.jwt.claims','{"sub":"00000000-0000-4000-8000-000000000602","role":"authenticated"}',true);
do $$ begin
 if (select count(*) from public.clientes)<>0 then raise exception 'FAIL aislamiento cliente B'; end if;
 begin
   perform public.donna_operar(gen_random_uuid(),'cliente_actualizar',
       '{"id":"00000000-0000-4000-8000-000000000999","revision":1,"nombre":"Otro","telefono":null,"correo":null,"direccion":"Dirección ficticia","preferencias_compra":""}');
   raise exception 'FAIL cliente ajeno';
 exception when insufficient_privilege then null; end;
end $$;

select set_config('request.jwt.claim.sub','00000000-0000-4000-8000-000000000603',true);
select set_config('request.jwt.claims','{"sub":"00000000-0000-4000-8000-000000000603","role":"authenticated"}',true);
do $$
declare
 c uuid; v uuid; pid uuid; pid2 uuid; pid3 uuid; k uuid; d jsonb; a jsonb; b jsonb; e jsonb;
 s bigint; v_rev bigint; v_promo integer; v_esperado numeric;
begin
 select id into strict c from public.clientes where usuario_id='00000000-0000-4000-8000-000000000601';
 select v1.id into strict v from public.variantes_producto v1 join public.productos p on p.id=v1.producto_id
   where p.nombre='Margarita' and v1.tamano='ESTANDAR';
 select stock into strict s from public.ingredientes where nombre='Masa';
 select coalesce(max(porcentaje),0) into v_promo from public.promociones where activa and extract(isodow from now() at time zone 'America/Santiago')::smallint=any(dias_iso);
 v_esperado:=30000-3000-round(27000*v_promo/100.0,0);
 d:=jsonb_build_object('cliente_id',c,'zona','Centro','direccion_entrega','Dirección ficticia','notas','',
      'lineas',jsonb_build_array(jsonb_build_object('variante_id',v,'cantidad',4)),'entrega_estimada_en',null);
 k:=gen_random_uuid(); a:=public.donna_operar(k,'pedido_crear',d); b:=public.donna_operar(k,'pedido_crear',d);
 pid:=(a->>'id')::uuid;
 if a<>b or (a->>'total')::numeric<>v_esperado or (select count(*) from public.pedidos)<>1 or
   (select stock from public.ingredientes where nombre='Masa')<>s-4 or (select count(*) from public.pedido_eventos where pedido_id=pid)<>1
 then raise exception 'FAIL pedido replay, cálculo, stock o evento'; end if;

 e:=jsonb_build_object('id',pid,'revision',1,'zona','Centro','direccion_entrega','Dirección ficticia','notas','Edición',
   'lineas',jsonb_build_array(jsonb_build_object('variante_id',v,'cantidad',2)),'entrega_estimada_en',null);
 k:=gen_random_uuid(); a:=public.donna_operar(k,'pedido_editar',e); b:=public.donna_operar(k,'pedido_editar',e);
 if a<>b or (a->>'revision')::int<>2 or (select stock from public.ingredientes where nombre='Masa')<>s-2 then raise exception 'FAIL edición stock neto/replay'; end if;
 k:=gen_random_uuid();
 begin
   perform public.donna_operar(k,'pedido_editar',jsonb_set(jsonb_set(e,'{revision}','2'),'{lineas,0,cantidad}','100'));
   raise exception 'FAIL edición con faltantes';
 exception when raise_exception then if sqlerrm<>'STOCK_INSUFICIENTE' then raise; end if; end;
 if (select revision from public.pedidos where id=pid)<>2 or (select stock from public.ingredientes where nombre='Masa')<>s-2 then raise exception 'FAIL edición revertida'; end if;

 e:=jsonb_build_object('id',pid,'revision',2,'repartidor_id',null); k:=gen_random_uuid();
 a:=public.donna_operar(k,'pedido_asignar',e); b:=public.donna_operar(k,'pedido_asignar',e);
 if a<>b or (a->>'revision')::int<>3 then raise exception 'FAIL asignación replay'; end if;
 e:=jsonb_build_object('id',pid,'revision',3,'estado','LISTO'); k:=gen_random_uuid();
 a:=public.donna_operar(k,'pedido_estado',e); b:=public.donna_operar(k,'pedido_estado',e);
 if a<>b or (a->>'revision')::int<>4 then raise exception 'FAIL estado listo replay'; end if;
 e:=jsonb_build_object('id',pid,'revision',4,'estado','EN_CAMINO'); k:=gen_random_uuid();
 a:=public.donna_operar(k,'pedido_estado',e); b:=public.donna_operar(k,'pedido_estado',e);
 if a<>b or (a->>'revision')::int<>5 then raise exception 'FAIL estado camino replay'; end if;
 e:=jsonb_build_object('id',pid,'revision',5,'estado','ENTREGADO'); k:=gen_random_uuid();
 a:=public.donna_operar(k,'pedido_estado',e); b:=public.donna_operar(k,'pedido_estado',e);
 if a<>b or (a->>'revision')::int<>6 then raise exception 'FAIL estado entregado replay'; end if;

 -- Rechazo de stock: queda un solo registro de rechazo y no descuenta.
 k:=gen_random_uuid(); d:=jsonb_set(d,'{lineas,0,cantidad}','100');
 a:=public.donna_operar(k,'pedido_crear',d); b:=public.donna_operar(k,'pedido_crear',d);
 pid2:=(a->>'id')::uuid;
 if a<>b or a->>'estado'<>'RECHAZADO' or (select stock from public.ingredientes where nombre='Masa')<>s-2 then raise exception 'FAIL rechazo replay'; end if;

 -- Archivar pedido en preparación restaura exactamente el stock reservado.
 k:=gen_random_uuid(); d:=jsonb_set(d,'{lineas,0,cantidad}','1');
 a:=public.donna_operar(k,'pedido_crear',d); pid3:=(a->>'id')::uuid;
 if (select stock from public.ingredientes where nombre='Masa')<>s-3 then raise exception 'FAIL reserva'; end if;
 e:=jsonb_build_object('id',pid3,'revision',1); k:=gen_random_uuid();
 a:=public.donna_operar(k,'pedido_archivar',e); b:=public.donna_operar(k,'pedido_archivar',e);
 if a<>b or (select stock from public.ingredientes where nombre='Masa')<>s-2 then raise exception 'FAIL archivo replay/stock'; end if;
 if (select count(*) from public.pedidos)<>3 or (select count(*) from public.pedido_eventos where pedido_id=pid)<>6
 then raise exception 'FAIL duplicación pedido/evento'; end if;
 -- Se conserva el historial de pedidos archivados y la numeración no vuelve a usarse.
 if (select count(distinct numero) from public.pedidos)<>3 then raise exception 'FAIL número duplicado'; end if;
end $$;

select set_config('request.jwt.claim.sub','00000000-0000-4000-8000-000000000601',true);
select set_config('request.jwt.claims','{"sub":"00000000-0000-4000-8000-000000000601","role":"authenticated"}',true);
do $$
declare v uuid; k uuid:=gen_random_uuid(); d jsonb; a jsonb; b jsonb;
begin
 if (select count(*) from public.notificaciones)<>3 then raise exception 'FAIL notificaciones deduplicadas'; end if;
 select id into v from public.notificaciones order by id limit 1;
 d:=jsonb_build_object('id',v);
 a:=public.donna_operar(k,'aviso_leer',d); b:=public.donna_operar(k,'aviso_leer',d);
 if a<>b or (select count(*) from public.notificaciones where leido_en is not null)<>1 then raise exception 'FAIL leer aviso replay'; end if;
 begin
   update public.notificaciones set leido_en=now() where id=v;
   raise exception 'FAIL marcado directo';
 exception when insufficient_privilege then null; end;
end $$;

select set_config('request.jwt.claim.sub','00000000-0000-4000-8000-000000000603',true);
select set_config('request.jwt.claims','{"sub":"00000000-0000-4000-8000-000000000603","role":"authenticated"}',true);
do $$
declare c uuid; k uuid:=gen_random_uuid(); e jsonb; a jsonb; b jsonb;
begin
 select id into strict c from public.clientes where usuario_id='00000000-0000-4000-8000-000000000601';
 e:=jsonb_build_object('id',c,'revision',3);
 a:=public.donna_operar(k,'cliente_archivar',e); b:=public.donna_operar(k,'cliente_archivar',e);
 if a<>b or (a->>'revision')::int<>4 then raise exception 'FAIL cliente archivar replay'; end if;
end $$;
reset role;
do $$ begin
 if (select count(*) from private.cola_notificaciones)<>3 then raise exception 'FAIL outbox duplicado'; end if;
 if exists(select 1 from private.operaciones_idempotentes where resultado is null or completado_en is null) then raise exception 'FAIL clave incompleta'; end if;
 if exists(select 1 from private.operaciones_idempotentes where octet_length(huella)<>32) then raise exception 'FAIL huella'; end if;
end $$;
select 'OK: nueve RPC, reintentos, conflictos, revisiones, stock, totales, historial, avisos y outbox' as resultado;
rollback;
