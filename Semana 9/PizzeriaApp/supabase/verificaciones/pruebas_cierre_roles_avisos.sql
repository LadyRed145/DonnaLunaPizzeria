-- Donna Luna · EFT: prueba de integración sobre la instancia real, incluso con pedidos existentes.
-- Todas las modificaciones se realizan en UNA transacción revertida. No reiniciar secuencias.
begin;
set local statement_timeout = '30s';
insert into auth.users(id,email,raw_user_meta_data,raw_app_meta_data,aud,role) values
('00000000-0000-4000-8000-000000000811','donna-final-qa-cliente@example.invalid','{}','{}','authenticated','authenticated'),
('00000000-0000-4000-8000-000000000812','donna-final-qa-repartidor@example.invalid','{}','{}','authenticated','authenticated'),
('00000000-0000-4000-8000-000000000813','donna-final-qa-ajeno@example.invalid','{}','{}','authenticated','authenticated');
update public.perfiles set rol='REPARTIDOR' where id='00000000-0000-4000-8000-000000000812';
insert into public.repartidores(id,usuario_id,nombre,zona)
values('00000000-0000-4000-8000-000000000821','00000000-0000-4000-8000-000000000812','QA final temporal','Costa');
insert into public.clientes(id,usuario_id,nombre,direccion) values
('00000000-0000-4000-8000-000000000831','00000000-0000-4000-8000-000000000811','QA final cliente','Calle ficticia QA'),
('00000000-0000-4000-8000-000000000832','00000000-0000-4000-8000-000000000813','QA final ajeno','Calle ficticia QA');
insert into public.pedidos(id,numero,cliente_id,repartidor_id,idempotencia,estado,zona,direccion_entrega,subtotal,entrega_estimada_en) overriding system value values
('00000000-0000-4000-8000-000000000841',-9000811,'00000000-0000-4000-8000-000000000831','00000000-0000-4000-8000-000000000821','00000000-0000-4000-8000-000000000851','LISTO','Costa','Calle ficticia QA',1000,now()+interval '20 minutes'),
('00000000-0000-4000-8000-000000000842',-9000812,'00000000-0000-4000-8000-000000000832',null,'00000000-0000-4000-8000-000000000852','LISTO','Costa','Calle ficticia QA',1000,null);
-- El cron se comprueba dos veces: debería crear un solo recordatorio de la entrega de prueba.
select private.generar_avisos_donna(now());
select private.generar_avisos_donna(now());
do $$ begin
 if (select count(*) from public.notificaciones where pedido_id='00000000-0000-4000-8000-000000000841' and tipo='ENTREGA_PROXIMA')<>1 then
    raise exception 'FAIL recordatorio próximo idempotente'; end if;
 if (select count(*) from public.notificaciones where pedido_id='00000000-0000-4000-8000-000000000842' and tipo='ENTREGA_PROXIMA')<>0 then
    raise exception 'FAIL pedido sin ETA'; end if;
end $$;
set local role authenticated;
select set_config('request.jwt.claim.sub','00000000-0000-4000-8000-000000000812',true);
select set_config('request.jwt.claims','{"sub":"00000000-0000-4000-8000-000000000812","role":"authenticated"}',true);
do $$
declare k uuid := '00000000-0000-4000-8000-000000000861'; a jsonb; b jsonb; d jsonb;
begin
 if (select count(*) from public.pedidos)<>1 or exists(select 1 from public.pedidos where id='00000000-0000-4000-8000-000000000842') then raise exception 'FAIL aislamiento repartidor'; end if;
 if exists(select 1 from public.clientes) then raise exception 'FAIL clientes privados'; end if;
 begin
   perform public.donna_operar(gen_random_uuid(),'pedido_estado',jsonb_build_object('id','00000000-0000-4000-8000-000000000842','revision',1,'estado','EN_CAMINO'));
   raise exception 'FAIL pedido ajeno';
 exception when insufficient_privilege then null;
 end;
 d:=jsonb_build_object('id','00000000-0000-4000-8000-000000000841','revision',1,'estado','EN_CAMINO');
 a:=public.donna_operar(k,'pedido_estado',d);
 b:=public.donna_operar(k,'pedido_estado',d);
 if a<>b or (a->>'revision')::int<>2 then raise exception 'FAIL transición idempotente'; end if;
 if (select count(*) from public.pedido_eventos where pedido_id='00000000-0000-4000-8000-000000000841' and estado_nuevo='EN_CAMINO')<>1 then raise exception 'FAIL historial duplicado'; end if;
 perform public.donna_operar(gen_random_uuid(),'pedido_estado',jsonb_build_object('id','00000000-0000-4000-8000-000000000841','revision',2,'estado','ENTREGADO'));
end $$;
select set_config('request.jwt.claim.sub','00000000-0000-4000-8000-000000000811',true);
select set_config('request.jwt.claims','{"sub":"00000000-0000-4000-8000-000000000811","role":"authenticated"}',true);
do $$ declare n uuid; k uuid:=gen_random_uuid(); a jsonb; b jsonb;
begin
 if (select count(*) from public.pedidos)<>1 or not exists(select 1 from public.pedidos where estado='ENTREGADO') then raise exception 'FAIL consulta cliente'; end if;
 if (select count(*) from public.notificaciones where tipo='ESTADO' and pedido_id='00000000-0000-4000-8000-000000000841')<>2 then raise exception 'FAIL avisos de estado'; end if;
 select id into strict n from public.notificaciones where pedido_id='00000000-0000-4000-8000-000000000841' and tipo='ENTREGA_PROXIMA';
 a:=public.donna_operar(k,'aviso_leer',jsonb_build_object('id',n));
 b:=public.donna_operar(k,'aviso_leer',jsonb_build_object('id',n));
 if a<>b or not exists(select 1 from public.notificaciones where id=n and leido_en is not null) then raise exception 'FAIL lectura de aviso idempotente'; end if;
end $$;
reset role;
do $$ begin
 if (select count(*) from pg_publication_tables where pubname='supabase_realtime' and schemaname='public' and tablename in ('pedidos','pedido_eventos','notificaciones'))<>3 then raise exception 'FAIL publicación realtime'; end if;
 if (select count(*) from private.cola_notificaciones q join public.notificaciones n on n.id=q.notificacion_id where n.pedido_id='00000000-0000-4000-8000-000000000841')<>3 then raise exception 'FAIL outbox'; end if;
end $$;
rollback;
select 'OK: recordatorio, aislamiento, repartidor, transiciones, idempotencia, historial, avisos y publicación; transacción revertida' as resultado;
