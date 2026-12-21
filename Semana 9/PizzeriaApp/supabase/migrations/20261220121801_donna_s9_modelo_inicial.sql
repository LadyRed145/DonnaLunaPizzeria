-- Donna Luna Pizzería · EFT S9 · Modelo remoto inicial.
-- Diseñado para un proyecto nuevo e independiente. Sin credenciales ni datos personales.
-- Las escrituras sensibles de pedidos/inventario se incorporarán mediante RPC transaccionales.
create schema if not exists private;
revoke all on schema private from public, anon, authenticated;
grant usage on schema private to authenticated, service_role;

create type public.rol_donna as enum ('CLIENTE','PERSONAL','REPARTIDOR','ADMIN');
create type public.estado_pedido as enum ('EN_PREPARACION','LISTO','EN_CAMINO','ENTREGADO','RECHAZADO');
create type public.categoria_producto as enum ('PIZZA','BEBIDA','INGREDIENTE','CAFE','GASEOSA','BATIDO','JUGO','DONNA');
create type public.zona_entrega as enum ('Centro','Norte','Costa');

create table public.perfiles (
  id uuid primary key references auth.users(id) on delete cascade,
  rol public.rol_donna not null default 'CLIENTE',
  activo boolean not null default true,
  creado_en timestamptz not null default now()
);

create table public.clientes (
  id uuid primary key default gen_random_uuid(),
  usuario_id uuid unique references public.perfiles(id) on delete set null,
  nombre text not null check (char_length(btrim(nombre)) between 2 and 80),
  telefono text check (telefono is null or char_length(telefono) between 7 and 25),
  correo text check (correo is null or (char_length(correo) <= 254 and position('@' in correo) > 1)),
  direccion text not null check (char_length(btrim(direccion)) between 4 and 160),
  preferencias_compra text not null default '' check (char_length(preferencias_compra) <= 300),
  creado_en timestamptz not null default now(),
  actualizado_en timestamptz not null default now(),
  eliminado_en timestamptz
);

create table public.repartidores (
  id uuid primary key default gen_random_uuid(),
  usuario_id uuid unique references public.perfiles(id) on delete set null,
  nombre text not null unique check (char_length(btrim(nombre)) between 2 and 80),
  zona public.zona_entrega not null,
  activo boolean not null default true
);

create table public.productos (
  id uuid primary key default gen_random_uuid(),
  nombre text not null check (char_length(btrim(nombre)) between 1 and 100),
  categoria public.categoria_producto not null,
  activo boolean not null default true,
  unique (categoria,nombre)
);

create table public.variantes_producto (
  id uuid primary key default gen_random_uuid(),
  producto_id uuid not null references public.productos(id) on delete restrict,
  tamano text not null check (tamano in ('ESTANDAR','INDIVIDUAL','MEDIANA','FAMILIAR')),
  precio numeric(12,2) not null check (precio >= 0),
  activo boolean not null default true,
  unique (producto_id,tamano)
);

create table public.ingredientes (
  id uuid primary key default gen_random_uuid(),
  nombre text not null unique check (char_length(btrim(nombre)) between 1 and 100),
  stock bigint not null default 20 check (stock >= 0),
  actualizado_en timestamptz not null default now()
);

create table public.recetas (
  variante_id uuid not null references public.variantes_producto(id) on delete restrict,
  ingrediente_id uuid not null references public.ingredientes(id) on delete restrict,
  porciones integer not null check (porciones between 1 and 1000),
  primary key (variante_id,ingrediente_id)
);
create index recetas_ingrediente_idx on public.recetas(ingrediente_id);

create table public.promociones (
  id uuid primary key default gen_random_uuid(),
  nombre text not null unique,
  porcentaje integer not null check (porcentaje between 1 and 100),
  dias_iso smallint[] not null check (
    cardinality(dias_iso) between 1 and 7 and dias_iso <@ array[1,2,3,4,5,6,7]::smallint[] and array_position(dias_iso,null) is null
  ),
  activa boolean not null default true
);
create table public.promocion_productos (
  promocion_id uuid not null references public.promociones(id) on delete cascade,
  producto_id uuid not null references public.productos(id) on delete restrict,
  primary key (promocion_id,producto_id)
);
create index promocion_productos_producto_idx on public.promocion_productos(producto_id);

create table public.pedidos (
  id uuid primary key default gen_random_uuid(),
  numero bigint generated always as identity (start with 1001) unique,
  cliente_id uuid not null references public.clientes(id) on delete restrict,
  repartidor_id uuid references public.repartidores(id) on delete restrict,
  idempotencia uuid not null unique,
  estado public.estado_pedido not null default 'EN_PREPARACION',
  zona public.zona_entrega not null,
  direccion_entrega text not null check (char_length(btrim(direccion_entrega)) between 4 and 160),
  notas text not null default '' check (char_length(notas) <= 300),
  subtotal numeric(12,2) not null check (subtotal >= 0),
  descuento_volumen numeric(12,2) not null default 0 check (descuento_volumen >= 0),
  descuento_promocion numeric(12,2) not null default 0 check (descuento_promocion >= 0),
  total numeric(12,2) generated always as (subtotal-descuento_volumen-descuento_promocion) stored,
  creado_en timestamptz not null default now(),
  actualizado_en timestamptz not null default now(),
  entrega_estimada_en timestamptz,
  eliminado_en timestamptz,
  revision bigint not null default 1 check (revision >= 1),
  check (descuento_volumen + descuento_promocion <= subtotal),
  check (estado not in ('EN_CAMINO','ENTREGADO') or repartidor_id is not null)
);
create index pedidos_cliente_fecha_idx on public.pedidos(cliente_id,creado_en desc);
create index pedidos_estado_fecha_idx on public.pedidos(estado,creado_en desc) where eliminado_en is null;
create index pedidos_zona_fecha_idx on public.pedidos(zona,creado_en desc) where eliminado_en is null;
create index pedidos_repartidor_fecha_idx on public.pedidos(repartidor_id,creado_en desc) where repartidor_id is not null;
-- Una reserva activa por repartidor; pedidos terminales y archivados no bloquean futuros repartos.
create unique index pedidos_repartidor_reserva_uq on public.pedidos(repartidor_id)
  where repartidor_id is not null and eliminado_en is null and estado in ('EN_PREPARACION','LISTO','EN_CAMINO');

create table public.pedido_items (
  id uuid primary key default gen_random_uuid(),
  pedido_id uuid not null references public.pedidos(id) on delete restrict,
  variante_id uuid not null references public.variantes_producto(id) on delete restrict,
  producto_nombre text not null,
  categoria public.categoria_producto not null,
  tamano text not null check (tamano in ('ESTANDAR','INDIVIDUAL','MEDIANA','FAMILIAR')),
  cantidad integer not null check (cantidad between 1 and 100),
  precio_unitario numeric(12,2) not null check (precio_unitario >= 0),
  ingredientes jsonb not null default '{}'::jsonb check (jsonb_typeof(ingredientes) = 'object'),
  unique (pedido_id,variante_id)
);
create index pedido_items_variante_idx on public.pedido_items(variante_id);

create table public.pedido_eventos (
  id uuid primary key default gen_random_uuid(),
  pedido_id uuid not null references public.pedidos(id) on delete restrict,
  actor_id uuid references public.perfiles(id) on delete set null,
  tipo text not null check (tipo in ('CREADO','ACTUALIZADO','CAMBIO_ESTADO','ASIGNACION','ELIMINADO')),
  estado_anterior public.estado_pedido,
  estado_nuevo public.estado_pedido,
  ocurrido_en timestamptz not null default now()
);
create index pedido_eventos_pedido_fecha_idx on public.pedido_eventos(pedido_id,ocurrido_en desc);
create index pedido_eventos_actor_idx on public.pedido_eventos(actor_id) where actor_id is not null;

create table public.notificaciones (
  id uuid primary key default gen_random_uuid(),
  usuario_id uuid not null references public.perfiles(id) on delete cascade,
  pedido_id uuid references public.pedidos(id) on delete set null,
  tipo text not null check (tipo in ('ESTADO','ENTREGA_PROXIMA','PROMOCION','RECORDATORIO')),
  titulo text not null check (char_length(titulo) between 1 and 120),
  mensaje text not null check (char_length(mensaje) between 1 and 500),
  clave_deduplicacion text not null unique,
  creado_en timestamptz not null default now(),
  leido_en timestamptz
);
create index notificaciones_usuario_fecha_idx on public.notificaciones(usuario_id,creado_en desc);
create index notificaciones_pedido_idx on public.notificaciones(pedido_id) where pedido_id is not null;

-- Datos de envío y cola fuera del esquema expuesto: sólo acceso servidor.
create table private.dispositivos_push (
  id uuid primary key default gen_random_uuid(),
  usuario_id uuid not null references public.perfiles(id) on delete cascade,
  token text not null unique check (char_length(token) between 1 and 4096),
  activo boolean not null default true,
  actualizado_en timestamptz not null default now()
);
create index dispositivos_usuario_idx on private.dispositivos_push(usuario_id);
create table private.cola_notificaciones (
  id uuid primary key default gen_random_uuid(),
  notificacion_id uuid not null unique references public.notificaciones(id) on delete cascade,
  disponible_en timestamptz not null default now(),
  intentos integer not null default 0 check (intentos >= 0),
  enviado_en timestamptz,
  ultimo_error text
);
create index cola_disponible_idx on private.cola_notificaciones(disponible_en) where enviado_en is null;

-- La asignación de rol nunca proviene de user_metadata ni del APK.
create function private.crear_perfil() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  insert into public.perfiles(id,rol) values(new.id,'CLIENTE');
  return new;
end $$;
revoke all on function private.crear_perfil() from public, anon, authenticated;
create trigger donna_auth_perfil after insert on auth.users
for each row execute function private.crear_perfil();

create function private.es_personal() returns boolean
language sql stable security definer set search_path = '' as $$
  select exists(select 1 from public.perfiles p
    where p.id = (select auth.uid()) and p.activo and p.rol in ('ADMIN','PERSONAL'));
$$;
create function private.es_cuenta_activa() returns boolean
language sql stable security definer set search_path = '' as $$
  select exists(select 1 from public.perfiles p where p.id = (select auth.uid()) and p.activo);
$$;
create function private.puede_ver_pedido(p_cliente uuid,p_repartidor uuid,p_eliminado timestamptz) returns boolean
language sql stable security definer set search_path = '' as $$
  select (select private.es_personal()) or (
    p_eliminado is null and (select private.es_cuenta_activa()) and
    (exists(select 1 from public.clientes c where c.id=p_cliente and c.usuario_id=(select auth.uid()) and c.eliminado_en is null)
      or exists(select 1 from public.repartidores r join public.perfiles p on p.id=r.usuario_id
         where r.id=p_repartidor and r.usuario_id=(select auth.uid()) and r.activo and p.rol='REPARTIDOR' and p.activo))
  );
$$;
create function private.puede_ver_pedido_id(p_id uuid) returns boolean
language sql stable security definer set search_path = '' as $$
  select exists(select 1 from public.pedidos p where p.id=p_id
    and private.puede_ver_pedido(p.cliente_id,p.repartidor_id,p.eliminado_en));
$$;
revoke all on function private.es_personal(), private.es_cuenta_activa(),
  private.puede_ver_pedido(uuid,uuid,timestamptz), private.puede_ver_pedido_id(uuid) from public, anon;
grant execute on function private.es_personal(), private.es_cuenta_activa(),
  private.puede_ver_pedido(uuid,uuid,timestamptz), private.puede_ver_pedido_id(uuid) to authenticated;

-- Historial generado por el servidor, sin permitir falsificarlo desde el APK.
create function private.registrar_evento_pedido() returns trigger
language plpgsql security definer set search_path = '' as $$
declare v_tipo text; v_anterior public.estado_pedido;
begin
  if tg_op='INSERT' then
    v_tipo := 'CREADO';
  else
    v_anterior := old.estado;
    v_tipo := case when old.eliminado_en is null and new.eliminado_en is not null then 'ELIMINADO'
      when old.estado is distinct from new.estado then 'CAMBIO_ESTADO'
      when old.repartidor_id is distinct from new.repartidor_id then 'ASIGNACION' else 'ACTUALIZADO' end;
  end if;
  insert into public.pedido_eventos(pedido_id,actor_id,tipo,estado_anterior,estado_nuevo)
  values(new.id,auth.uid(),v_tipo,v_anterior,new.estado);
  return new;
end $$;
revoke all on function private.registrar_evento_pedido() from public, anon, authenticated;
create trigger pedido_historial after insert or update on public.pedidos
for each row execute function private.registrar_evento_pedido();

-- Guardas de transición, revisión y tiempo de modificación para el futuro RPC.
create function private.validar_actualizacion_pedido() returns trigger
language plpgsql set search_path = '' as $$
begin
  if new.id is distinct from old.id or new.numero is distinct from old.numero or
     new.idempotencia is distinct from old.idempotencia or new.creado_en is distinct from old.creado_en then
    raise exception 'La identidad del pedido es inmutable';
  end if;
  if old.estado is distinct from new.estado and not (
    (old.estado='EN_PREPARACION' and new.estado in ('LISTO','RECHAZADO')) or
    (old.estado='LISTO' and new.estado='EN_CAMINO') or
    (old.estado='EN_CAMINO' and new.estado='ENTREGADO')
  ) then raise exception 'Transición de pedido inválida';
  end if;
  if old.eliminado_en is not null then raise exception 'Pedido archivado'; end if;
  new.revision := old.revision + 1;
  new.actualizado_en := now();
  return new;
end $$;
revoke all on function private.validar_actualizacion_pedido() from public,anon,authenticated;
create trigger pedido_actualizacion before update on public.pedidos
for each row execute function private.validar_actualizacion_pedido();

-- Revocar privilegios por defecto y exponer únicamente lecturas permitidas.
-- No hay INSERT/UPDATE/DELETE sobre pedidos, inventario o perfiles para el cliente REST.
do $$
declare t text;
begin
  foreach t in array array['perfiles','clientes','repartidores','productos','variantes_producto','ingredientes','recetas',
       'promociones','promocion_productos','pedidos','pedido_items','pedido_eventos','notificaciones'] loop
    execute format('alter table public.%I enable row level security',t);
    execute format('revoke all on table public.%I from public,anon,authenticated',t);
    execute format('grant select on table public.%I to authenticated',t);
    execute format('grant all on table public.%I to service_role',t);
  end loop;
end $$;
revoke all on sequence public.pedidos_numero_seq from public,anon,authenticated;
grant usage,select on sequence public.pedidos_numero_seq to service_role;
alter table private.dispositivos_push enable row level security;
alter table private.cola_notificaciones enable row level security;
revoke all on table private.dispositivos_push,private.cola_notificaciones from public,anon,authenticated;
grant all on table private.dispositivos_push,private.cola_notificaciones to service_role;

create policy perfil_propio on public.perfiles for select to authenticated using(id=(select auth.uid()));
create policy clientes_lectura on public.clientes for select to authenticated
using ((select private.es_personal()) or (usuario_id=(select auth.uid()) and eliminado_en is null and (select private.es_cuenta_activa())));
create policy repartidores_lectura on public.repartidores for select to authenticated
using ((select private.es_personal()) or (usuario_id=(select auth.uid()) and activo and (select private.es_cuenta_activa())));
create policy productos_lectura on public.productos for select to authenticated
using ((select private.es_personal()) or (activo and (select private.es_cuenta_activa())));
create policy variantes_lectura on public.variantes_producto for select to authenticated
using ((select private.es_personal()) or (activo and (select private.es_cuenta_activa())
  and exists(select 1 from public.productos p where p.id=producto_id and p.activo)));
create policy ingredientes_lectura on public.ingredientes for select to authenticated using((select private.es_personal()));
create policy recetas_lectura on public.recetas for select to authenticated using((select private.es_personal()));
create policy promociones_lectura on public.promociones for select to authenticated
using ((select private.es_personal()) or (activa and (select private.es_cuenta_activa())));
create policy promocion_productos_lectura on public.promocion_productos for select to authenticated
using (exists(select 1 from public.promociones p where p.id=promocion_id)
   and exists(select 1 from public.productos p where p.id=producto_id));
create policy pedidos_lectura on public.pedidos for select to authenticated
using(private.puede_ver_pedido(cliente_id,repartidor_id,eliminado_en));
create policy items_lectura on public.pedido_items for select to authenticated using(private.puede_ver_pedido_id(pedido_id));
create policy eventos_lectura on public.pedido_eventos for select to authenticated using(private.puede_ver_pedido_id(pedido_id));
create policy notificaciones_lectura on public.notificaciones for select to authenticated
using(usuario_id=(select auth.uid()) and (select private.es_cuenta_activa()));
grant update(leido_en) on public.notificaciones to authenticated;
create policy notificaciones_marcar_leida on public.notificaciones for update to authenticated
using(usuario_id=(select auth.uid()) and (select private.es_cuenta_activa()))
with check(usuario_id=(select auth.uid()) and (select private.es_cuenta_activa()));

-- Catálogo original y recetas, con tamaño sin especificar ESTANDAR como línea base.
insert into public.productos(nombre,categoria) values
('Italiana','PIZZA'),
('Margarita','PIZZA'),
('Pepperoni','PIZZA'),
('Cuatro Quesos','PIZZA'),
('Hawaiana','PIZZA'),
('Espresso','CAFE'),
('Cappuccino','CAFE'),
('Coca-Cola','GASEOSA'),
('Coca-Cola Zero','GASEOSA'),
('Fanta','GASEOSA'),
('Sprite','GASEOSA'),
('Batido de frutilla','BATIDO'),
('Batido de chocolate','BATIDO'),
('Batido de vainilla','BATIDO'),
('Batido de plátano','BATIDO'),
('Jugo de naranja','JUGO'),
('Jugo de piña','JUGO'),
('Jugo de mango','JUGO'),
('Jugo de frutilla','JUGO'),
('Donna de chocolate','DONNA'),
('Donna de vainilla glaseada','DONNA'),
('Donna de frambuesa','DONNA'),
('Donna de manjar','DONNA');
insert into public.variantes_producto(producto_id,tamano,precio)
select p.id,'ESTANDAR',x.precio from public.productos p join (values
('Italiana','PIZZA',8500),
('Margarita','PIZZA',7500),
('Pepperoni','PIZZA',9500),
('Cuatro Quesos','PIZZA',10500),
('Hawaiana','PIZZA',9000),
('Espresso','CAFE',1800),
('Cappuccino','CAFE',2800),
('Coca-Cola','GASEOSA',1500),
('Coca-Cola Zero','GASEOSA',1500),
('Fanta','GASEOSA',1500),
('Sprite','GASEOSA',1500),
('Batido de frutilla','BATIDO',3500),
('Batido de chocolate','BATIDO',3500),
('Batido de vainilla','BATIDO',3200),
('Batido de plátano','BATIDO',3500),
('Jugo de naranja','JUGO',2500),
('Jugo de piña','JUGO',2500),
('Jugo de mango','JUGO',2800),
('Jugo de frutilla','JUGO',2800),
('Donna de chocolate','DONNA',1800),
('Donna de vainilla glaseada','DONNA',1700),
('Donna de frambuesa','DONNA',1900),
('Donna de manjar','DONNA',1900)) x(nombre,categoria,precio) on p.nombre=x.nombre and p.categoria::text=x.categoria;
insert into public.ingredientes(nombre) values
('Albahaca'),
('Café en grano'),
('Chocolate'),
('Coca-Cola Zero unidad'),
('Coca-Cola unidad'),
('Donna base'),
('Fanta unidad'),
('Frambuesa'),
('Frutilla'),
('Glaseado de vainilla'),
('Helado de vainilla'),
('Jamón'),
('Leche'),
('Mango'),
('Manjar'),
('Masa'),
('Naranja'),
('Pepperoni'),
('Piña'),
('Plátano'),
('Queso azul'),
('Queso cheddar'),
('Queso mozzarella'),
('Queso parmesano'),
('Salsa de tomate'),
('Sprite unidad'),
('Tomate');
insert into public.recetas(variante_id,ingrediente_id,porciones)
select v.id,i.id,x.porciones from (values
('Italiana','PIZZA','Masa',1),
('Italiana','PIZZA','Salsa de tomate',1),
('Italiana','PIZZA','Queso mozzarella',1),
('Italiana','PIZZA','Jamón',1),
('Italiana','PIZZA','Tomate',1),
('Margarita','PIZZA','Masa',1),
('Margarita','PIZZA','Salsa de tomate',1),
('Margarita','PIZZA','Queso mozzarella',1),
('Margarita','PIZZA','Albahaca',1),
('Pepperoni','PIZZA','Masa',1),
('Pepperoni','PIZZA','Salsa de tomate',1),
('Pepperoni','PIZZA','Queso mozzarella',1),
('Pepperoni','PIZZA','Pepperoni',1),
('Cuatro Quesos','PIZZA','Masa',1),
('Cuatro Quesos','PIZZA','Salsa de tomate',1),
('Cuatro Quesos','PIZZA','Queso mozzarella',1),
('Cuatro Quesos','PIZZA','Queso cheddar',1),
('Cuatro Quesos','PIZZA','Queso azul',1),
('Cuatro Quesos','PIZZA','Queso parmesano',1),
('Hawaiana','PIZZA','Masa',1),
('Hawaiana','PIZZA','Salsa de tomate',1),
('Hawaiana','PIZZA','Queso mozzarella',1),
('Hawaiana','PIZZA','Jamón',1),
('Hawaiana','PIZZA','Piña',1),
('Espresso','CAFE','Café en grano',1),
('Cappuccino','CAFE','Café en grano',1),
('Cappuccino','CAFE','Leche',1),
('Coca-Cola','GASEOSA','Coca-Cola unidad',1),
('Coca-Cola Zero','GASEOSA','Coca-Cola Zero unidad',1),
('Fanta','GASEOSA','Fanta unidad',1),
('Sprite','GASEOSA','Sprite unidad',1),
('Batido de frutilla','BATIDO','Leche',1),
('Batido de frutilla','BATIDO','Helado de vainilla',1),
('Batido de frutilla','BATIDO','Frutilla',1),
('Batido de chocolate','BATIDO','Leche',1),
('Batido de chocolate','BATIDO','Helado de vainilla',1),
('Batido de chocolate','BATIDO','Chocolate',1),
('Batido de vainilla','BATIDO','Leche',1),
('Batido de vainilla','BATIDO','Helado de vainilla',1),
('Batido de plátano','BATIDO','Leche',1),
('Batido de plátano','BATIDO','Helado de vainilla',1),
('Batido de plátano','BATIDO','Plátano',1),
('Jugo de naranja','JUGO','Naranja',1),
('Jugo de piña','JUGO','Piña',1),
('Jugo de mango','JUGO','Mango',1),
('Jugo de frutilla','JUGO','Frutilla',1),
('Donna de chocolate','DONNA','Donna base',1),
('Donna de chocolate','DONNA','Chocolate',1),
('Donna de vainilla glaseada','DONNA','Donna base',1),
('Donna de vainilla glaseada','DONNA','Glaseado de vainilla',1),
('Donna de frambuesa','DONNA','Donna base',1),
('Donna de frambuesa','DONNA','Frambuesa',1),
('Donna de manjar','DONNA','Donna base',1),
('Donna de manjar','DONNA','Manjar',1)) x(nombre,categoria,ingrediente,porciones) join public.productos p on p.nombre=x.nombre and p.categoria::text=x.categoria join public.variantes_producto v on v.producto_id=p.id and v.tamano='ESTANDAR' join public.ingredientes i on i.nombre=x.ingrediente;
insert into public.promociones(nombre,porcentaje,dias_iso) values
('Promoción semanal',15,array[1,2,3]::smallint[]),
('Promoción fin de semana',18,array[5,6,7]::smallint[]);
insert into public.promocion_productos(promocion_id,producto_id)
select pr.id,p.id from public.promociones pr cross join public.productos p
where p.categoria='PIZZA' and p.nombre in ('Margarita','Pepperoni','Cuatro Quesos');
insert into public.repartidores(nombre,zona) values ('Carlos','Centro'),('Paula','Norte'),('Diego','Costa');

-- Realtime autorizado mediante las políticas SELECT. No emitir datos de tokens ni inventario.
alter publication supabase_realtime add table public.pedidos,public.pedido_eventos,public.notificaciones;
