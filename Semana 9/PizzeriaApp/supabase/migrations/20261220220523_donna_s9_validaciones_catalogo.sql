-- Reglas del dominio, sin reescribir datos históricos.
create or replace function private.donna_texto_limpio(valor text, multilinea boolean default false)
returns boolean language sql immutable set search_path='' as $$
 select coalesce((case when multilinea then replace(valor,chr(10),'') else valor end)
 !~ U&'[[:cntrl:]\00AD\061C\180E\200B-\200F\2028-\202E\2060-\206F\FEFF]', true);
$$;
create or replace function private.donna_direccion_valida(valor text)
returns boolean language sql immutable set search_path='' as $$
 select char_length(btrim(valor)) between 4 and 160 and valor ~ '[[:alpha:]]'
 and position('@' in valor)=0 and private.donna_texto_limpio(valor);
$$;
create or replace function private.donna_validar_cliente()
returns trigger language plpgsql set search_path='' as $$
declare tel text; dig text;
begin
 if char_length(btrim(new.nombre)) not between 2 and 80 or
    char_length(regexp_replace(new.nombre,'[^[:alpha:]]','','g'))<2 or
    new.nombre !~ '^[[:alpha:] ''’-]+$' or not private.donna_texto_limpio(new.nombre) then
   raise exception using errcode='23514',message='Nombre de cliente inválido';
 end if;
 if not private.donna_direccion_valida(new.direccion) then
   raise exception using errcode='23514',message='Dirección de cliente inválida';
 end if;
 if new.telefono is not null and new.telefono<>'' then
   tel:=btrim(new.telefono); dig:=regexp_replace(tel,'[^0-9]','','g');
   if tel !~ '^\+?[0-9 ()-]+$' or not private.donna_texto_limpio(new.telefono) or
      not ((length(dig) in (9,10) and left(tel,1)<>'+') or
           (length(dig)=11 and left(dig,2)='56') or length(dig)=12) then
     raise exception using errcode='23514',message='Teléfono de cliente inválido';
   end if;
 end if;
 if new.correo is not null and new.correo<>'' and
    (not private.donna_texto_limpio(new.correo) or new.correo !~ '^[A-Za-z0-9_%+-]+(\.[A-Za-z0-9_%+-]+)*@([A-Za-z0-9]([A-Za-z0-9-]{0,61}[A-Za-z0-9])?\.)+[A-Za-z]{2,63}$') then
   raise exception using errcode='23514',message='Correo de cliente inválido';
 end if;
 if not private.donna_texto_limpio(new.preferencias_compra) then
   raise exception using errcode='23514',message='Preferencias inválidas';
 end if;
 return new;
end $$;
create or replace function private.donna_validar_pedido()
returns trigger language plpgsql set search_path='' as $$
begin
 if not private.donna_direccion_valida(new.direccion_entrega) then
   raise exception using errcode='23514',message='Dirección de pedido inválida';
 end if;
 if not private.donna_texto_limpio(new.notas,true) then
   raise exception using errcode='23514',message='Notas inválidas';
 end if;
 return new;
end $$;
revoke all on function private.donna_texto_limpio(text,boolean), private.donna_direccion_valida(text),
 private.donna_validar_cliente(), private.donna_validar_pedido() from public,anon,authenticated;
-- Triggers sólo en los campos editables; archivar y cambiar estado no revalida campos históricos.
drop trigger if exists donna_validar_cliente on public.clientes;
create trigger donna_validar_cliente before insert or update of nombre,telefono,correo,direccion,preferencias_compra
 on public.clientes for each row execute function private.donna_validar_cliente();
drop trigger if exists donna_validar_pedido on public.pedidos;
create trigger donna_validar_pedido before insert or update of direccion_entrega,notas
 on public.pedidos for each row execute function private.donna_validar_pedido();

-- Tamaños nuevos, sin cambiar precios/recetas ESTANDAR ni existencias actuales.
-- Se clonan sólo recetas de variantes nuevas; el nombre/tamaño es la clave natural.
with escalas(tamano,factor) as (values ('INDIVIDUAL',0.75::numeric),('MEDIANA',1::numeric),('FAMILIAR',1.5::numeric)),
nuevas as (
 insert into public.variantes_producto(producto_id,tamano,precio)
 select p.id,e.tamano,round(v.precio*e.factor,0)
 from public.productos p join public.variantes_producto v on v.producto_id=p.id and v.tamano='ESTANDAR'
 cross join escalas e where p.categoria='PIZZA' and p.activo and v.activo
   and exists(select 1 from public.recetas r where r.variante_id=v.id)
 on conflict (producto_id,tamano) do nothing
 returning id,producto_id,tamano
)
insert into public.recetas(variante_id,ingrediente_id,porciones)
select n.id,r.ingrediente_id,ceil(r.porciones*e.factor)::integer
from nuevas n join escalas e using(tamano)
join public.variantes_producto base on base.producto_id=n.producto_id and base.tamano='ESTANDAR'
join public.recetas r on r.variante_id=base.id
on conflict (variante_id,ingrediente_id) do nothing;

