-- Sólo datos ficticios; todo se revierte. Se prueba una fecha de promoción activa.
begin;
alter sequence public.pedidos_numero_seq restart with 9000001;
insert into auth.users(id,email,raw_user_meta_data,raw_app_meta_data,aud,role) values
('00000000-0000-4000-8000-000000000701','eft-aviso-qa@example.invalid','{}','{}','authenticated','authenticated'),
('00000000-0000-4000-8000-000000000702','eft-aviso-no@example.invalid','{}','{}','authenticated','authenticated');
update public.perfiles set activo=false where id='00000000-0000-4000-8000-000000000702';
do $$
declare u uuid:='00000000-0000-4000-8000-000000000701'; c uuid; p uuid; t timestamptz:='2026-12-18 12:00:00-03';
begin
  insert into public.clientes(usuario_id,nombre,direccion) values(u,'QA avisos','Calle QA 123') returning id into c;
  insert into public.pedidos(cliente_id,idempotencia,zona,direccion_entrega,estado,subtotal,entrega_estimada_en)
    values(c,gen_random_uuid(),'Costa','Calle QA 123','EN_PREPARACION',1000,t+interval '20 minutes') returning id into p;
  perform private.generar_avisos_donna(t);
  perform private.generar_avisos_donna(t);
  if (select count(*) from public.notificaciones where pedido_id=p and tipo='ENTREGA_PROXIMA')<>1 then raise exception 'FAIL entrega deduplicada'; end if;
  if (select count(*) from public.notificaciones where usuario_id=u and tipo='PROMOCION')<>1 then raise exception 'FAIL promo deduplicada'; end if;
  if (select count(*) from public.notificaciones where usuario_id='00000000-0000-4000-8000-000000000702')<>0 then raise exception 'FAIL cuenta inactiva'; end if;
  if (select count(*) from private.cola_notificaciones q join public.notificaciones n on n.id=q.notificacion_id where n.usuario_id=u)<>2 then raise exception 'FAIL outbox'; end if;
  if has_function_privilege('authenticated','private.generar_avisos_donna(timestamptz)','EXECUTE') then raise exception 'FAIL permisos'; end if;
end $$;
rollback;
select 'OK: entrega, promoción, deduplicación, cuenta inactiva, outbox y permisos' as prueba;
