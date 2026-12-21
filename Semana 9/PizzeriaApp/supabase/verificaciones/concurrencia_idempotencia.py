#!/usr/bin/env python3
"""Prueba dos sesiones PostgreSQL concurrentes contra Donna Luna (requiere psql y conexión configurada).
No pases contraseñas al script: configura PGHOST, PGPORT, PGDATABASE, PGUSER y .pgpass
(o las variables libpq en tu terminal). No ejecuta contra otra referencia de proyecto.
Crea sólo una cuenta ficticia y la elimina al finalizar; no crea pedidos ni consume numeración.
"""
import concurrent.futures
import datetime
import json
import os
import shutil
import subprocess
import time
import uuid

PROYECTO = 'egbasnchzzqbbrtgbaig'

def consulta(sql):
    p = subprocess.run(['psql','-X','-q','-A','-t','-v','ON_ERROR_STOP=1'],
                       input=sql,text=True,capture_output=True,timeout=70)
    if p.returncode:
        raise RuntimeError(p.stderr.strip() or 'psql falló')
    return p.stdout.strip()

def literal(x):
    return "'"+x.replace("'","''")+"'"

def fecha(s):
    return datetime.datetime.fromisoformat(s.replace('Z','+00:00'))

def main():
    if not shutil.which('psql'):
        raise SystemExit('Se requiere psql instalado.')
    if PROYECTO not in (os.environ.get('PGHOST','')+' '+os.environ.get('PGUSER','')):
        raise SystemExit('DETENIDO: configura libpq para la referencia exclusiva de Donna Luna.')
    actor=str(uuid.uuid4()); clave=str(uuid.uuid4())
    email=f'eft-concurrencia-{actor}@example.invalid'
    nombre='Concurrencia ficticia '+actor
    datos=json.dumps(dict(nombre=nombre,telefono=None,correo=None,direccion='Dirección ficticia',
                          preferencias_compra='',propio=True),ensure_ascii=False)
    claims=literal(json.dumps({'sub':actor,'role':'authenticated'}))
    actor_sql=literal(actor); clave_sql=literal(clave); datos_sql=literal(datos)
    def llamada(pausa):
        sql=f"""begin;
set local role authenticated;
select set_config('request.jwt.claim.sub',{actor_sql},true);
select set_config('request.jwt.claims',{claims},true);
with inicio as materialized(select clock_timestamp() inicio),
op as materialized(select inicio,public.donna_operar({clave_sql}::uuid,'cliente_crear',{datos_sql}::jsonb) resultado from inicio),
espera as materialized(select op.*,pg_sleep({pausa}) from op)
select jsonb_build_object('inicio',inicio,'fin',clock_timestamp(),'resultado',resultado) from espera;
commit;"""
        return json.loads(consulta(sql).splitlines()[-1])
    creado=False
    try:
        consulta(f"""insert into auth.users(id,email,raw_user_meta_data,raw_app_meta_data,aud,role)
values({actor_sql}::uuid,{literal(email)},'{{}}','{{}}','authenticated','authenticated');""")
        creado=True
        with concurrent.futures.ThreadPoolExecutor(max_workers=2) as ex:
            primero=ex.submit(llamada,5)
            time.sleep(0.5)
            segundo=ex.submit(llamada,0)
            a,b=primero.result(),segundo.result()
        if a['resultado']!=b['resultado']:
            raise RuntimeError('Las respuestas no son idénticas.')
        if max(fecha(a['inicio']),fecha(b['inicio'])) >= min(fecha(a['fin']),fecha(b['fin'])):
            raise RuntimeError('No existió solapamiento temporal de las sesiones; repetir la prueba.')
        recuentos=json.loads(consulta(f"""select jsonb_build_object(
'clientes',(select count(*) from public.clientes where usuario_id={actor_sql}::uuid),
'claves',(select count(*) from private.operaciones_idempotentes where actor_id={actor_sql}::uuid and clave={clave_sql}::uuid));"""))
        if recuentos!={'clientes':1,'claves':1}:raise RuntimeError('Recuento incorrecto: '+str(recuentos))
        print('OK: sesiones solapadas, mismo resultado, un cliente y una clave.')
        print(json.dumps({'primera':a,'segunda':b,'recuentos':recuentos},ensure_ascii=False))
    finally:
        if creado:
            consulta(f"""begin;
delete from public.clientes where usuario_id={actor_sql}::uuid and nombre={literal(nombre)};
delete from auth.users where id={actor_sql}::uuid and email={literal(email)};
commit;""")
            print('Fixture ficticia retirada.')

if __name__=='__main__':main()
