#!/usr/bin/env python3
"""Cuentas públicas de demostración EFT: sólo en el proyecto Donna Luna.
La clave administrativa se solicita localmente, no se guarda ni se imprime.
Se comprueban las cuentas con la API Auth normal y RLS al terminar.
"""
import argparse, base64, getpass, json, re, sys, uuid
from pathlib import Path
from urllib.request import Request, build_opener, HTTPRedirectHandler
from urllib.parse import urlencode
from urllib.error import HTTPError, URLError

ROOT=Path(__file__).resolve().parents[1]
URL='https://egbasnchzzqbbrtgbaig.supabase.co'
PUB=re.search(r'CLAVE_PUBLICABLE\s*=\s*"([^"]+)"',(ROOT/'datos/src/main/java/remoto/ConfiguracionDonnaRemota.kt').read_text())[1]
DEMO=json.loads((ROOT/'app/src/debug/assets/cuentas_donna_demo.json').read_text())
CUENTAS=DEMO['cuentas']
MARCA=DEMO['version']
assert {x['rol'] for x in CUENTAS}=={'PERSONAL','CLIENTE','REPARTIDOR'} and len(CUENTAS)==3

class SinRedirecciones(HTTPRedirectHandler):
    def redirect_request(self,*args,**kwargs):return None

OPENER=build_opener(SinRedirecciones())

class Fallo(RuntimeError):
    def __init__(self,status,operacion):
        self.status=status
        super().__init__(f'{operacion}: HTTP {status}. No se muestra información privada.')

def api(path,key,method='GET',data=None,token=None,prefer=None,params=None):
    if params:path+='?'+urlencode(params)
    headers={'apikey':key,'Accept':'application/json','Content-Type':'application/json','User-Agent':'DonnaEFT-LocalSetup/1'}
    if token:headers['Authorization']='Bearer '+token
    elif key.count('.')==2:headers['Authorization']='Bearer '+key # Sólo legacy service_role JWT
    if prefer:headers['Prefer']=prefer
    # No redirección a otro servicio, no registro de payload, clave o token.
    req=Request(URL+path,headers=headers,data=None if data is None else json.dumps(data).encode(),method=method)
    try:
        with OPENER.open(req,timeout=25) as res:
            if not res.geturl().startswith(URL+'/'):raise RuntimeError('Destino inesperado.')
            body=res.read()
            return json.loads(body) if body else None
    except HTTPError as e:
        raise Fallo(e.code,method+' '+path.split('?')[0]) from None
    except URLError:
        raise RuntimeError('No se pudo conectar al proyecto Donna Luna.') from None

def login(c):
    r=api('/auth/v1/token',PUB,'POST',{'email':c['correo'],'password':c['clave']},params={'grant_type':'password'})
    return r['user']['id'],r['access_token']

def verificar():
    for c in CUENTAS:
        uid,tok=login(c)
        p=api('/rest/v1/perfiles',PUB,token=tok,params={'select':'id,rol,activo','id':'eq.'+uid})
        if len(p)!=1 or p[0]['rol']!=c['rol'] or not p[0]['activo']:raise RuntimeError('Perfil demo no está configurado: '+c['rol'])
        if c['rol']=='CLIENTE':
            filas=api('/rest/v1/clientes',PUB,token=tok,params={'select':'id,nombre,usuario_id','usuario_id':'eq.'+uid,'eliminado_en':'is.null'})
            if len(filas)!=1 or filas[0]['nombre']!='Cliente EFT Demo':raise RuntimeError('Cliente demo no vinculado.')
        if c['rol']=='REPARTIDOR':
            filas=api('/rest/v1/repartidores',PUB,token=tok,params={'select':'id,nombre,usuario_id','usuario_id':'eq.'+uid,'activo':'eq.true'})
            if len(filas)!=1 or filas[0]['nombre']!='Repartidor EFT Demo':raise RuntimeError('Repartidor demo no vinculado.')
        # Revocar la sesión de verificación, no la contraseña ni la cuenta.
        try:api('/auth/v1/logout',PUB,'POST',token=tok,params={'scope':'local'})
        except Fallo:pass
        print('OK acceso real y RLS:',c['rol'],flush=True)

def admin_key():
    print('Proyecto Donna Luna → Settings → API Keys → Secret key (o legacy service_role).')
    print('Pégala sólo aquí en tu terminal; no se mostrará, guardará ni incluirá en el APK.')
    k=getpass.getpass('Clave administrativa de Donna Luna: ').strip()
    if k.startswith('sb_secret_'):return k
    try:
        b=k.split('.')[1];p=json.loads(base64.urlsafe_b64decode(b+'='*((4-len(b)%4)%4)))
        if p.get('role')=='service_role' and p.get('ref')=='egbasnchzzqbbrtgbaig':return k
    except (ValueError,IndexError,KeyError):pass
    raise RuntimeError('La clave no corresponde a una secret key o service_role de Donna Luna.')

def usuarios(key):
    found={}
    objetivos={x['correo'] for x in CUENTAS}
    for page in range(1,101):
        r=api('/auth/v1/admin/users',key,params={'page':page,'per_page':100})
        filas=r.get('users',[])
        for u in filas:
            if u.get('email') in objetivos:
                if u.get('app_metadata',{}).get('donna_eft_demo')!=MARCA:
                    raise RuntimeError('Correo demo ya utilizado por una cuenta no creada por este instalador. No se modifica.')
                found[u['email']]=u
        if len(filas)<100 or len(found)==3:break
    else:raise RuntimeError('Demasiados usuarios; se detiene sin tocar cuentas ajenas.')
    return found

def provisionar(key,revocar=False):
    conocidos=usuarios(key)
    if revocar:
        for c in CUENTAS:
            u=conocidos.get(c['correo'])
            if not u:continue
            api('/rest/v1/perfiles',key,'PATCH',{'activo':False},params={'id':'eq.'+u['id']})
            print('Revocado:',c['rol'])
        return
    for c in CUENTAS:
        u=conocidos.get(c['correo'])
        if u is None:
            u=api('/auth/v1/admin/users',key,'POST',{'email':c['correo'],'password':c['clave'],'email_confirm':True,
                 'app_metadata':{'donna_eft_demo':MARCA}})
            # API admin puede devolver el usuario directo o bajo user.
            u=u.get('user',u)
        else:
            # Únicamente restablecer las cuentas marcadas por ESTE instalador cuando el login ya no funcione.
            try:login(c)
            except Fallo as e:
                if e.status not in (400,401,403):raise
                api('/auth/v1/admin/users/'+u['id'],key,'PUT',{'password':c['clave'],'email_confirm':True})
        uid=str(uuid.UUID(u['id']))
        p=api('/rest/v1/perfiles',key,'PATCH',{'rol':c['rol'],'activo':True},prefer='return=representation',params={'id':'eq.'+uid})
        if len(p)!=1 or p[0]['rol']!=c['rol']:raise RuntimeError('Perfil no creado automáticamente.')
        if c['rol']=='CLIENTE':
            filas=api('/rest/v1/clientes',key,params={'select':'id,nombre,eliminado_en','usuario_id':'eq.'+uid})
            if not filas:
                api('/rest/v1/clientes',key,'POST',{'usuario_id':uid,'nombre':'Cliente EFT Demo','correo':c['correo'],
                    'direccion':'Calle Demo 123','preferencias_compra':'Sin cebolla'})
            elif len(filas)!=1 or filas[0]['nombre']!='Cliente EFT Demo' or filas[0]['eliminado_en'] is not None:
                raise RuntimeError('Ficha demo existente distinta o archivada; no se sobrescribe.')
        if c['rol']=='REPARTIDOR':
            filas=api('/rest/v1/repartidores',key,params={'select':'id,nombre,activo','usuario_id':'eq.'+uid})
            if not filas:
                api('/rest/v1/repartidores',key,'POST',{'usuario_id':uid,'nombre':'Repartidor EFT Demo','zona':'Costa'})
            elif len(filas)!=1 or filas[0]['nombre']!='Repartidor EFT Demo' or not filas[0]['activo']:
                raise RuntimeError('Repartidor demo existente distinto o inactivo; no se sobrescribe.')
        print('Preparado:',c['rol'],flush=True)

def main():
    ap=argparse.ArgumentParser(description=__doc__)
    ap.add_argument('--revocar',action='store_true',help='Desactivar únicamente los tres perfiles demo después de la evaluación.')
    ap.add_argument('--solo-verificar',action='store_true')
    a=ap.parse_args()
    if a.revocar:
        provisionar(admin_key(),True);return
    try:
        verificar()
        print('Las tres cuentas ya funcionan. No se necesitan claves administrativas.')
        return
    except (Fallo,RuntimeError) as e:
        if a.solo_verificar:raise
        if isinstance(e,Fallo) and e.status not in (400,401,403,404):raise
        print('Falta preparar las cuentas demo o sus perfiles.')
    k=admin_key()
    try:provisionar(k)
    finally:del k
    verificar()
    print('DEMO LISTA. Sólo cuentas ficticias; credenciales administrativas no guardadas.')

if __name__=='__main__':
    try:main()
    except (RuntimeError,ValueError,OSError) as e:
        print('DETENIDO:',e,file=sys.stderr);sys.exit(1)
