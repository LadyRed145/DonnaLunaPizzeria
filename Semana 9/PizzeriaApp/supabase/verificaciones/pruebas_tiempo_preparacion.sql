-- Prueba real con autenticación simulada a nivel SQL (JWT de fixture).
-- Todos los datos QA se revierten. No modifica existencias ni pedidos comerciales.
begin;
set local statement_timeout='30s';
do $$
begin
 if exists (
   select 1 from public.productos p
   where p.categoria='PIZZA' and p.activo and
     (select count(*) from public.variantes_producto v where v.producto_id=p.id
       and v.activo and v.tamano in ('ESTANDAR','INDIVIDUAL','MEDIANA','FAMILIAR'))<>4
 ) then raise exception 'FAIL tamaños de pizza'; end if;
 if exists (
   select 1 from public.variantes_producto v
   join public.productos p on p.id=v.producto_id
   join public.variantes_producto b on b.producto_id=p.id and b.tamano='ESTANDAR'
   join public.recetas r on r.variante_id=b.id
   left join public.recetas nueva on nueva.variante_id=v.id and nueva.ingrediente_id=r.ingrediente_id
   where p.categoria='PIZZA' and v.activo and v.tamano<>'ESTANDAR'
   and (nueva.porciones is distinct from ceil(r.porciones*case v.tamano when 'INDIVIDUAL' then 0.75 when 'FAMILIAR' then 1.5 else 1 end)::int
     or v.precio<>round(b.precio*case v.tamano when 'INDIVIDUAL' then 0.75 when 'FAMILIAR' then 1.5 else 1 end,0))
 ) then raise exception 'FAIL precio/receta de tamaño'; end if;
 if has_function_privilege('authenticated','private.donna_validar_cliente()','execute') or
    has_function_privilege('anon','private.donna_validar_pedido()','execute') then
    raise exception 'FAIL permisos de funciones privadas';
 end if;
end $$;
insert into auth.users(id,email,raw_user_meta_data,raw_app_meta_data,aud,role)
values('00000000-0000-4000-8000-000000000941','donna-tiempo-qa@example.invalid','{}','{}','authenticated','authenticated');
update public.perfiles set rol='PERSONAL' where id='00000000-0000-4000-8000-000000000941';
set local role authenticated;
select set_config('request.jwt.claim.sub','00000000-0000-4000-8000-000000000941',true);
select set_config('request.jwt.claims','{"sub":"00000000-0000-4000-8000-000000000941","role":"authenticated"}',true);
do $$
declare base jsonb; invalido jsonb; c uuid; v uuid; p uuid; k uuid; a jsonb; b jsonb; pedido jsonb; rev bigint;
begin
 base := '{"nombre":"María O’Connor","telefono":"+56 (9) 1234-5678","correo":"qa@example.invalid","direccion":"Calle ficticia 123","preferencias_compra":"Sin cebolla","propio":false}';
 for invalido in select x from (values
   (jsonb_set(base,'{nombre}','"12345"')),
   (jsonb_set(base,'{direccion}','"12345"')),
   (jsonb_set(base,'{telefono}','"-------"')),
   (jsonb_set(base,'{telefono}','"+56 12"')),
   (jsonb_set(base,'{correo}','"qa@x"')),
   (jsonb_set(base,'{preferencias_compra}',to_jsonb('QA'||chr(8203))))
 ) q(x) loop
   begin
     perform public.donna_operar(gen_random_uuid(),'cliente_crear',invalido);
     raise exception 'FAIL cliente inválido aceptado';
   exception when check_violation then null;
   end;
 end loop;
 k:=gen_random_uuid();
 a:=public.donna_operar(k,'cliente_crear',base);
 b:=public.donna_operar(k,'cliente_crear',base);
 if a<>b then raise exception 'FAIL replay cliente'; end if;
 c:=(a->>'id')::uuid;
 a:=public.donna_operar(gen_random_uuid(),'cliente_actualizar',(base-'propio')||jsonb_build_object('id',c,'revision',1,'nombre','María Luna'));
 if (a->>'revision')::int<>2 then raise exception 'FAIL editar cliente'; end if;
 select v1.id into strict v from public.variantes_producto v1 join public.productos pr on pr.id=v1.producto_id
 where pr.nombre='Margarita' and v1.tamano='MEDIANA';
 pedido:=jsonb_build_object('cliente_id',c,'zona','Costa','direccion_entrega','Calle ficticia 123','notas','Sin cebolla'||chr(10)||'Gracias',
   'lineas',jsonb_build_array(jsonb_build_object('variante_id',v,'cantidad',1)),'entrega_estimada_en',now()+interval '45 minutes','preparacion_estimada_en',now()+interval '20 minutes');
 for invalido in select x from (values
   (jsonb_set(pedido,'{direccion_entrega}','"12345"')),
   (jsonb_set(pedido,'{notas}',to_jsonb('QA'||chr(8203)))),
   (jsonb_set(pedido,'{preparacion_estimada_en}',to_jsonb(now()+interval '60 minutes')))
 ) q(x) loop
   begin
     perform public.donna_operar(gen_random_uuid(),'pedido_crear',invalido);
     raise exception 'FAIL pedido inválido aceptado';
   exception when check_violation then null;
   end;
 end loop;
 k:=gen_random_uuid();
 a:=public.donna_operar(k,'pedido_crear',pedido);
 b:=public.donna_operar(k,'pedido_crear',pedido);
 if a<>b or a->>'estado'<>'EN_PREPARACION' then raise exception 'FAIL crear pedido de tamaño/replay (revisar stock)'; end if;
 p:=(a->>'id')::uuid;
 if not exists(select 1 from public.pedido_items where pedido_id=p and tamano='MEDIANA' and cantidad=1) then raise exception 'FAIL detalle de tamaño'; end if;
 if not exists(select 1 from public.pedidos where id=p and preparacion_estimada_en=now()+interval '20 minutes' and entrega_estimada_en=now()+interval '45 minutes') then raise exception 'FAIL estimaciones guardadas'; end if;
 a:=public.donna_operar(gen_random_uuid(),'pedido_editar',(pedido-'cliente_id'-'preparacion_estimada_en')||jsonb_build_object('id',p,'revision',1,'notas','Nota actualizada'));
 if (a->>'revision')::int<>2 then raise exception 'FAIL editar pedido'; end if;
 if not exists(select 1 from public.pedidos where id=p and preparacion_estimada_en=now()+interval '20 minutes') then raise exception 'FAIL compatibilidad cliente anterior'; end if;
 a:=public.donna_operar(gen_random_uuid(),'pedido_archivar',jsonb_build_object('id',p,'revision',2));
 if not exists(select 1 from public.pedidos where id=p and eliminado_en is not null) then raise exception 'FAIL archivar pedido'; end if;
 a:=public.donna_operar(gen_random_uuid(),'cliente_archivar',jsonb_build_object('id',c,'revision',2));
 if not exists(select 1 from public.clientes where id=c and eliminado_en is not null) then raise exception 'FAIL archivar cliente'; end if;
end $$;
reset role;
rollback;
select 'OK: preparación y entrega separadas, orden cronológico, compatibilidad, CRUD y replay; transacción revertida' as resultado;
