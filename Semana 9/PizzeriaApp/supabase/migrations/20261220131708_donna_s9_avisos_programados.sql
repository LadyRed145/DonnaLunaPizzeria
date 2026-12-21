-- Donna Luna EFT S9: alertas de entrega y promociones generadas en servidor.
-- Consumo desde la bandeja RLS y Android JobScheduler. Sin credenciales ni push FCM.
create extension if not exists pg_cron with schema pg_catalog;

create or replace function private.generar_avisos_donna(p_ahora timestamptz default now()) returns integer
language plpgsql set search_path='' as $$
declare v_nuevos integer; v_local timestamp := p_ahora at time zone 'America/Santiago';
begin
  with nuevos as (
    insert into public.notificaciones(usuario_id,pedido_id,tipo,titulo,mensaje,clave_deduplicacion)
    select c.usuario_id,p.id,'ENTREGA_PROXIMA','Tu pedido se acerca',
      'Pedido #'||p.numero||': entrega estimada dentro de los próximos 30 minutos.',
      'pedido:'||p.id||':entrega_proxima'
    from public.pedidos p join public.clientes c on c.id=p.cliente_id
      join public.perfiles u on u.id=c.usuario_id
    where p.eliminado_en is null and c.eliminado_en is null and u.activo
      and p.estado in ('EN_PREPARACION','LISTO','EN_CAMINO')
      and p.entrega_estimada_en > p_ahora and p.entrega_estimada_en <= p_ahora+interval '30 minutes'
    on conflict(clave_deduplicacion) do nothing returning id
  ), promo as (
    insert into public.notificaciones(usuario_id,tipo,titulo,mensaje,clave_deduplicacion)
    select u.id,'PROMOCION','Promoción Donna Luna',p.nombre||': '||p.porcentaje||'% de descuento en productos participantes.',
      'promo:'||p.id||':'||u.id||':'||date_trunc('week',v_local)::date
    from public.promociones p cross join public.perfiles u
    where p.activa and u.activo and u.rol='CLIENTE'
      and extract(isodow from v_local)::smallint=any(p.dias_iso)
      and extract(hour from v_local) between 9 and 20
    on conflict(clave_deduplicacion) do nothing returning id
  )
  insert into private.cola_notificaciones(notificacion_id)
    select id from nuevos union all select id from promo on conflict(notificacion_id) do nothing;
  get diagnostics v_nuevos = row_count;
  return v_nuevos;
end $$;
revoke all on function private.generar_avisos_donna(timestamptz) from public,anon,authenticated,service_role;
-- Nombre único: pg_cron actualiza el mismo trabajo si se vuelve a instalar.
select cron.schedule('donna_s9_avisos_programados','*/5 * * * *',
  'select private.generar_avisos_donna(now());');
