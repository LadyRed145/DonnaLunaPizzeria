-- Prueba transaccional de integración RLS. Usar sólo en el proyecto Donna Luna.
-- Los datos ficticios se revierten siempre al finalizar; no se crea ninguna cuenta persistente.
begin;
insert into auth.users(id,email,raw_user_meta_data,raw_app_meta_data,aud,role) values
('00000000-0000-4000-8000-000000000101','eft-cliente-a@example.invalid','{"role":"ADMIN"}','{}','authenticated','authenticated'),
('00000000-0000-4000-8000-000000000102','eft-cliente-b@example.invalid','{}','{}','authenticated','authenticated'),
('00000000-0000-4000-8000-000000000103','eft-personal@example.invalid','{}','{}','authenticated','authenticated'),
('00000000-0000-4000-8000-000000000104','eft-repartidor@example.invalid','{}','{}','authenticated','authenticated');

do $$ begin
  if (select count(*) from public.perfiles where id::text like '00000000-0000-4000-8000-00000000010%' and rol='CLIENTE') <> 4 then
    raise exception 'FAIL perfil inicial cliente, incluso con metadatos manipulados';
  end if;
end $$;

update public.perfiles set rol='PERSONAL' where id='00000000-0000-4000-8000-000000000103';
update public.perfiles set rol='REPARTIDOR' where id='00000000-0000-4000-8000-000000000104';
update public.repartidores set usuario_id='00000000-0000-4000-8000-000000000104' where nombre='Carlos';
insert into public.clientes(id,usuario_id,nombre,direccion) values
('00000000-0000-4000-8000-000000000201','00000000-0000-4000-8000-000000000101','Cliente A prueba','Dirección ficticia A'),
('00000000-0000-4000-8000-000000000202','00000000-0000-4000-8000-000000000102','Cliente B prueba','Dirección ficticia B');
insert into public.pedidos(id,numero,cliente_id,repartidor_id,idempotencia,zona,direccion_entrega,subtotal) overriding system value
values (
'00000000-0000-4000-8000-000000000301',9000001,'00000000-0000-4000-8000-000000000201',
(select id from public.repartidores where nombre='Carlos'),'00000000-0000-4000-8000-000000000401','Centro','Dirección ficticia A',7500
),(
'00000000-0000-4000-8000-000000000302',9000002,'00000000-0000-4000-8000-000000000202',null,
'00000000-0000-4000-8000-000000000402','Norte','Dirección ficticia B',7500
);
insert into public.pedido_items(pedido_id,variante_id,producto_nombre,categoria,tamano,cantidad,precio_unitario,ingredientes)
select pedido.id,v.id,p.nombre,p.categoria,v.tamano,1,v.precio,'{"Masa":1}'
from public.pedidos pedido cross join public.productos p join public.variantes_producto v on v.producto_id=p.id
where pedido.id in ('00000000-0000-4000-8000-000000000301','00000000-0000-4000-8000-000000000302') and p.nombre='Margarita' and v.tamano='ESTANDAR';
insert into public.notificaciones(usuario_id,pedido_id,tipo,titulo,mensaje,clave_deduplicacion) values
('00000000-0000-4000-8000-000000000101','00000000-0000-4000-8000-000000000301','ESTADO','Prueba','Aviso A','eft-test-a'),
('00000000-0000-4000-8000-000000000102','00000000-0000-4000-8000-000000000302','ESTADO','Prueba','Aviso B','eft-test-b');

-- Identidad autenticada A. Verifica aislamiento de clientes, pedidos, ítems, historial y avisos.
set local role authenticated;
select set_config('request.jwt.claim.sub','00000000-0000-4000-8000-000000000101',true);
select set_config('request.jwt.claims','{"sub":"00000000-0000-4000-8000-000000000101","role":"authenticated"}',true);
do $$ begin
  if auth.uid() <> '00000000-0000-4000-8000-000000000101' then raise exception 'FAIL identidad JWT'; end if;
  if (select count(*) from public.perfiles) <> 1 then raise exception 'FAIL perfil propio'; end if;
  if (select count(*) from public.clientes) <> 1 then raise exception 'FAIL cliente propio'; end if;
  if (select count(*) from public.pedidos) <> 1 or exists(select 1 from public.pedidos where id='00000000-0000-4000-8000-000000000302') then raise exception 'FAIL pedido propio'; end if;
  if (select count(*) from public.pedido_items) <> 1 then raise exception 'FAIL ítems propios'; end if;
  if (select count(*) from public.pedido_eventos) <> 1 then raise exception 'FAIL historial propio'; end if;
  if (select count(*) from public.notificaciones) <> 1 then raise exception 'FAIL aviso propio'; end if;
  if (select count(*) from public.ingredientes) <> 0 then raise exception 'FAIL stock privado'; end if;
  if (select count(*) from public.productos) <> 23 then raise exception 'FAIL catálogo visible'; end if;
  begin
    update public.perfiles set rol='ADMIN' where id=auth.uid();
    raise exception 'FAIL escalada de rol';
  exception when insufficient_privilege then null; end;
  begin
    update public.pedidos set estado='LISTO' where id='00000000-0000-4000-8000-000000000301';
    raise exception 'FAIL escritura directa pedido';
  exception when insufficient_privilege then null; end;
  begin
    perform token from private.dispositivos_push;
    raise exception 'FAIL lectura token push';
  exception when insufficient_privilege then null; end;
  begin
    update public.notificaciones set mensaje='Manipulado' where usuario_id=auth.uid();
    raise exception 'FAIL modificación contenido aviso';
  exception when insufficient_privilege then null; end;
  begin
    update public.notificaciones set leido_en=now() where usuario_id=auth.uid();
    raise exception 'FAIL marcado directo';
  exception when insufficient_privilege then null; end;
  perform public.donna_operar(gen_random_uuid(),'aviso_leer',
    jsonb_build_object('id',(select id from public.notificaciones where usuario_id=auth.uid())));
  if (select count(*) from public.notificaciones where leido_en is not null) <> 1 then raise exception 'FAIL lectura de aviso propio'; end if;
end $$;

-- Segunda cuenta: no puede ver A ni cambiar su aviso.
select set_config('request.jwt.claim.sub','00000000-0000-4000-8000-000000000102',true);
select set_config('request.jwt.claims','{"sub":"00000000-0000-4000-8000-000000000102","role":"authenticated"}',true);
do $$ begin
  if (select count(*) from public.pedidos) <> 1 or exists(select 1 from public.pedidos where id='00000000-0000-4000-8000-000000000301') then raise exception 'FAIL aislamiento inverso'; end if;
  begin
    update public.notificaciones set leido_en=now() where usuario_id='00000000-0000-4000-8000-000000000101';
    raise exception 'FAIL escritura directa';
  exception when insufficient_privilege then null; end;
  begin
    perform public.donna_operar(gen_random_uuid(),'aviso_leer',jsonb_build_object('id','00000000-0000-4000-8000-000000000999'));
    raise exception 'FAIL aviso ajeno/no existente';
  exception when insufficient_privilege then null; end;
end $$;

-- Personal ve pedidos e inventario, no obtiene privilegios directos de escritura.
select set_config('request.jwt.claim.sub','00000000-0000-4000-8000-000000000103',true);
select set_config('request.jwt.claims','{"sub":"00000000-0000-4000-8000-000000000103","role":"authenticated"}',true);
do $$ begin
  if (select count(*) from public.clientes) <> 2 or (select count(*) from public.pedidos) <> 2 then raise exception 'FAIL visibilidad personal'; end if;
  if (select count(*) from public.ingredientes) <> 27 then raise exception 'FAIL inventario personal'; end if;
end $$;

-- Repartidor: sólo pedido asignado; no consulta datos de clientes completos.
select set_config('request.jwt.claim.sub','00000000-0000-4000-8000-000000000104',true);
select set_config('request.jwt.claims','{"sub":"00000000-0000-4000-8000-000000000104","role":"authenticated"}',true);
do $$ begin
  if (select count(*) from public.pedidos) <> 1 or exists(select 1 from public.pedidos where id='00000000-0000-4000-8000-000000000302') then raise exception 'FAIL asignación repartidor'; end if;
  if (select count(*) from public.clientes) <> 0 then raise exception 'FAIL privacidad cliente ante repartidor'; end if;
end $$;

reset role;
update public.perfiles set activo=false where id='00000000-0000-4000-8000-000000000101';
set local role authenticated;
select set_config('request.jwt.claim.sub','00000000-0000-4000-8000-000000000101',true);
select set_config('request.jwt.claims','{"sub":"00000000-0000-4000-8000-000000000101","role":"authenticated"}',true);
do $$ begin
  if (select count(*) from public.pedidos)<>0 or (select count(*) from public.notificaciones)<>0 then raise exception 'FAIL cuenta desactivada'; end if;
end $$;
reset role;
set local role anon;
select set_config('request.jwt.claim.sub','',true);
select set_config('request.jwt.claims','{"role":"anon"}',true);
do $$ begin
  begin
    perform id from public.pedidos;
    raise exception 'FAIL acceso anónimo pedidos';
  exception when insufficient_privilege then null; end;
end $$;
reset role;

-- Integridad de dominio en servidor y registro de eventos.
do $$ begin
  begin
    update public.pedidos set estado='ENTREGADO' where id='00000000-0000-4000-8000-000000000301';
    raise exception 'FAIL transición inválida';
  exception when raise_exception then
    if sqlerrm <> 'Transición de pedido inválida' then raise; end if;
  end;
  update public.pedidos set estado='LISTO' where id='00000000-0000-4000-8000-000000000301';
  if (select revision from public.pedidos where id='00000000-0000-4000-8000-000000000301') <> 2 then raise exception 'FAIL revisión'; end if;
  if not exists(select 1 from public.pedido_eventos where pedido_id='00000000-0000-4000-8000-000000000301' and tipo='CAMBIO_ESTADO' and estado_nuevo='LISTO') then raise exception 'FAIL historial automático'; end if;
  begin
    update public.ingredientes set stock=-1 where nombre='Masa';
    raise exception 'FAIL stock negativo';
  exception when check_violation then null; end;
end $$;
select 'OK: aislamiento, permisos, cuentas, catálogo, historial y restricciones' as resultado;
rollback;
