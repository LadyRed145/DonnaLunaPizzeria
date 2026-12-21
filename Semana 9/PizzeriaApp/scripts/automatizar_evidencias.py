#!/usr/bin/env python3
"""EFT Donna Luna: capturas reales, informes por criterio y ZIP. Sin modificar fuentes ni datos remotos.
Ejecutar desde PizzeriaApp con el emulador abierto y la sesión de PERSONAL iniciada.
Sólo Python estándar, ADB y los APK ya aprobados. No pide claves ni vuelve a compilar.
"""
from __future__ import annotations
import argparse, datetime as dt, hashlib, html, importlib.util, json, os, re, shutil, struct, subprocess, sys, tempfile, time, uuid, zipfile, zlib
from pathlib import Path
import xml.etree.ElementTree as ET

APP='com.donnaluna.pizzeriaapp'
EXPECTED={'tests':145,'failures':0,'errors':0,'skipped':0}
ROOT=None
VALID=None
ADB=None
CAP=None
REPORT=None
ROWS=[]
OMISSIONS=[]
MARK='donna-evidencia-'+uuid.uuid4().hex[:10]
TITLES={
 '01_inicio':'Inicio y portada animada', '02_cliente':'Datos de cliente y validación', '03_menu':'Menú y selección de productos',
 '04_entrega':'Entrega y promociones', '05_confirmacion':'Confirmación del pedido', '06_jornada':'Jornada e historial local',
 '07_pedidos':'Activity de gestión de pedidos', '08_reparto':'Activity de reparto y transición de estado',
 '09_servicio_notificacion':'Notificación local publicada por el Service', '10_evento_wifi_real':'Broadcast Receiver: cambio real de Wi-Fi',
}

def esc(x): return html.escape(str(x),quote=True)
def say(x): print(x,flush=True)
def sha(p):
    h=hashlib.sha256()
    with p.open('rb') as f:
        for b in iter(lambda:f.read(1024*1024),b''):h.update(b)
    return h.hexdigest()
def check(b,msg):
    if not b: raise RuntimeError(msg)
def write_json(p,d): p.write_text(json.dumps(d,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
def adb(*args,raw=False,timeout=35,check=True):
    r=subprocess.run([*ADB,*map(str,args)],stdout=subprocess.PIPE,stderr=subprocess.PIPE,timeout=timeout)
    if check and r.returncode!=0: raise RuntimeError('ADB falló en '+str(args[0])+' (código '+str(r.returncode)+')')
    return r.stdout if raw else r.stdout.decode('utf-8','replace').strip()
def load_validator(root):
    s=importlib.util.spec_from_file_location('validar_semana9',root/'scripts/validar_semana9.py')
    m=importlib.util.module_from_spec(s);s.loader.exec_module(m);return m

def read_reports(root,valid):
    apk=root/'app/build/outputs/apk/debug/app-debug.apk'
    testapk=root/'app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk'
    check(apk.is_file() and testapk.is_file(),'Faltan los APK ya compilados.')
    h=valid.huella_fuentes(); ah=valid.sha256_archivo(apk)
    out={}
    for p in sorted((root/'evidencias/semana9/reportes').glob('*/resultado.json'),reverse=True):
        try:r=json.loads(p.read_text())
        except (OSError,ValueError):continue
        if r.get('estado')!='OK' or r.get('huella_fuentes')!=h or r.get('apk_sha256')!=ah:continue
        if (r.get('total')==EXPECTED and {x['tema'] for x in r.get('instrumentadas',[]) if x.get('exitosas')==60}=={'claro','oscuro'} and len(r.get('lint',{}))==4 and all(x.get('errors')==0 for x in r['lint'].values())): out.setdefault('matriz',(p,r))
        if r.get('modo')=='realtime-autorizado' and r.get('exitosas')==1:out.setdefault('realtime',(p,r))
        if r.get('modo')=='perfil' and r.get('etiqueta')=='despues' and (p.parent/'despues-gfxinfo.txt').is_file():out.setdefault('perfil',(p,r))
    check('matriz' in out,'No hay matriz aprobada que coincida con las fuentes y APK actuales. No se mezclan versiones.')
    return out,h,ah,apk,testapk

# PNG RGB/RGBA de screencap: redacción por rectángulos de texto desconocido, sin dependencias.
def paeth(a,b,c):
    p=a+b-c;aa=abs(p-a);bb=abs(p-b);cc=abs(p-c)
    return a if aa<=bb and aa<=cc else b if bb<=cc else c

def png_read(buf):
    check(buf[:8]==b'\x89PNG\r\n\x1a\n','Captura no es PNG.')
    pos=8; parts=[]; header=None
    while pos+12<=len(buf):
        n=struct.unpack_from('>I',buf,pos)[0];kind=buf[pos+4:pos+8];d=buf[pos+8:pos+8+n];pos+=n+12
        if kind==b'IHDR':header=struct.unpack('>IIBBBBB',d)
        if kind==b'IDAT':parts.append(d)
        if kind==b'IEND':break
    check(header is not None,'PNG sin cabecera.')
    w,h,depth,ctype,comp,filt,inter=header
    check(depth==8 and ctype in (2,6) and not inter and w*h<=12_000_000,'Formato de captura no compatible con redacción.')
    bpp=3 if ctype==2 else 4;stride=w*bpp;raw=zlib.decompress(b''.join(parts));check(len(raw)==h*(stride+1),'PNG truncado.')
    rows=[];prev=bytearray(stride)
    for y in range(h):
        off=y*(stride+1);f=raw[off];row=bytearray(raw[off+1:off+stride+1])
        if f:
            check(f in (1,2,3,4),'Filtro PNG no soportado.')
            if f==2:
                for i in range(stride):row[i]=(row[i]+prev[i])&255
            else:
                for i in range(stride):
                    a=row[i-bpp] if i>=bpp else 0;b=prev[i];c=prev[i-bpp] if i>=bpp else 0
                    row[i]=(row[i]+(a if f==1 else (a+b)//2 if f==3 else paeth(a,b,c)))&255
        rows.append(row);prev=row
    return w,h,bpp,rows

def png_write(w,h,bpp,rows):
    def chunk(t,d):return struct.pack('>I',len(d))+t+d+struct.pack('>I',zlib.crc32(t+d)&0xffffffff)
    # PNG Sub filter: keeps screenshots small, no image content generated.
    data=bytearray()
    for row in rows:
        data.append(1);data.extend(row[:bpp]);data.extend((row[i]-row[i-bpp])&255 for i in range(bpp,len(row)))
    return b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack('>IIBBBBB',w,h,8,2 if bpp==3 else 6,0,0,0))+chunk(b'IDAT',zlib.compress(data,6))+chunk(b'IEND',b'')

def bounds(n):
    m=re.fullmatch(r'\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]',n.attrib.get('bounds',''))
    return tuple(map(int,m.groups())) if m else (0,0,0,0)

SAFE_TEXT = {
 'Inicio','Clientes','Pedidos','Avisos','Actualizar','Salir','Registrar cliente','Completar mis datos','Nuevo cliente','Editar cliente',
 'Nombre*','Teléfono','Correo','Dirección*','Preferencias','Guardar','Cancelar','Nuevo pedido','Editar pedido','Confirmar pedido',
 'Buscar nombre, teléfono o preferencia','Buscar número, cliente o dirección','Sin clientes registrados.','No hay coincidencias.',
 'No hay pedidos disponibles.','No tienes avisos todavía.','Detalle e historial','Archivar','Editar','Cerrar','Productos','Historial',
 'Activar avisos del dispositivo','Marcar leído','Leído','Seguimiento en tiempo real','Avisos en tiempo real','Sincronización automática · conexión alternativa',
 'Sin actualización: se conservan los datos anteriores.','Una luna. Mil sabores.','Pizzas artesanales bajo la luz de la luna.',
 '✦ DONNA LUNA · ENCHANTED EDITION ✦','☾ Donna Luna Pizzería','✦ Personal · Conexión remota','✦ Administración · Conexión remota',
 'Completa nombre y dirección; revisa correo y teléfono si los ingresaste.','El servidor calcula precios, promociones y existencias.',
 'Agregar / actualizar producto','Categoría','Cantidad','PIZZA','BATIDO','BEBIDA','GASEOSA','JUGO','CAFE','DONNA','INGREDIENTE','Notas','Entrega estimada (minutos)','Quitar','LISTO','EN CAMINO','ENTREGADO','RECHAZADO',
 'Todos','Todas','Centro','Norte','Costa','A–Z','Z–A','Número ascendente','Número descendente','Recientes primero','Antiguos primero',
 'EN PREPARACION','Sin asignar','Pedido asignado','Operación confirmada por el servidor.',
 'Bienvenida a Donna Luna','Olvidé mi contraseña','Recuperar sesión guardada','Iniciar sesión','Correo electrónico','Contraseña',
}
SAFE_PATTERNS=[r'Categoría: (PIZZA|BATIDO|BEBIDA|GASEOSA|JUGO|CAFE|DONNA|INGREDIENTE)',r'Producto: (?:Margarita|Italiana|Pepperoni|Hawaiana|Vegetariana) · (?:ESTANDAR|INDIVIDUAL|MEDIANA|FAMILIAR)',r'Estado: (Todos|EN PREPARACION|LISTO|EN CAMINO|ENTREGADO|RECHAZADO)',r'Zona: (Todas|Centro|Norte|Costa)',r'Orden: (A–Z|Z–A|Número ascendente|Número descendente|Recientes primero|Antiguos primero)',r'Evento: Todos',r'Pedido #\d+(?: · (?:EN PREPARACION|LISTO|EN CAMINO|ENTREGADO|RECHAZADO))?',r'Total: CLP [\d.,]+',r'🍕 Pizza [A-Za-zÁÉÍÓÚáéíóúñÑ ]{1,35}',r'\d{1,2}:\d\d',r'\d{1,3}%',r'\d{2}/\d{2}/\d{4} \d{2}:\d{2} · (?:CREADO|ACTUALIZADO|CAMBIO ESTADO|ASIGNACION|ELIMINADO)(?: (?:EN PREPARACION|LISTO|EN CAMINO|ENTREGADO|RECHAZADO))?']

def safe(s):return s in SAFE_TEXT or any(re.fullmatch(p,s) for p in SAFE_PATTERNS)
def mask_png(buf,tree,modo='lista'):
    # Screenshots are taken only from the app. Unknown text and non-app overlays are obscured.
    w,h,bpp,rows=png_read(buf);rect=[]
    for n in tree.iter('node'):
        txt=n.get('text','').strip();desc=n.get('content-desc','').strip();pkg=n.get('package','')
        if (txt and not safe(txt)) or (modo!='inicio' and desc and not safe(desc) and not txt and n.get('clickable')!='true') or (pkg and pkg!=APP and (txt or desc)):
            r=bounds(n)
            if r[2]>r[0] and r[3]>r[1]:rect.append(r)
    if modo in ('dialogo','menu'):
        # UIAutomator may expose only the active window. The obscured list behind a
        # dialog is not in that tree: never retain that screen area by assumption.
        nodos=[n for n in tree.iter('node') if n.get('package')==APP and
               (n.get('text') or n.get('content-desc')) and bounds(n)[2]>bounds(n)[0] and bounds(n)[3]>bounds(n)[1]]
        check(nodos,'Ventana de diálogo sin controles verificables.')
        cajas=[bounds(n) for n in nodos]
        x0=max(0,min(r[0] for r in cajas)-6); y0=max(0,min(r[1] for r in cajas)-6)
        x1=min(w,max(r[2] for r in cajas)+6); y1=min(h,max(r[3] for r in cajas)+6)
        if x0<0.03*w or x1>0.97*w or y0<0.12*h or y1>0.98*h:
            raise RuntimeError('No se pudo aislar la ventana superpuesta; captura omitida por privacidad.')
        rect.extend([(0,0,w,y0),(0,y1,w,h),(0,y0,x0,y1),(x1,y0,w,y1)])
    # Solid neutral bars. No unredacted remote screenshots are stored.
    for x0,y0,x1,y1 in rect:
        x0=max(0,x0-2);y0=max(0,y0-2);x1=min(w,x1+2);y1=min(h,y1+2)
        if x1<=x0 or y1<=y0:continue
        bar=bytes((73,66,83,255)[:bpp])*(x1-x0)
        for y in range(y0,y1):rows[y][x0*bpp:x1*bpp]=bar
    return png_write(w,h,bpp,rows),len(rect)

class Ui:
    def __init__(self):self.remote='/data/local/tmp/'+MARK+'.xml'
    def tree(self):
        for _ in range(3):
            try:
                adb('shell','uiautomator','dump',self.remote,timeout=14)
                s=adb('exec-out','cat',self.remote,raw=True)
                root=ET.fromstring(s)
                adb('shell','rm','-f',self.remote,check=False)
                if list(root.iter('node')):return root
            except (RuntimeError,ET.ParseError,subprocess.TimeoutExpired):time.sleep(.5)
        raise RuntimeError('No se obtuvo el árbol accesible de Android.')
    def clean(self):adb('shell','rm','-f',self.remote,check=False)
    @staticmethod
    def nodes(t,txt):return [n for n in t.iter('node') if n.get('package')==APP and (n.get('text')==txt or n.get('content-desc')==txt) and bounds(n)[2]>bounds(n)[0] and bounds(n)[3]>bounds(n)[1]]
    def wait(self,txt,seconds=20):
        end=time.monotonic()+seconds
        while time.monotonic()<end:
            t=self.tree()
            if self.nodes(t,txt):return t
            time.sleep(.5)
        raise RuntimeError('No apareció el control esperado: '+txt)
    def tap(self,txt,seconds=20,unique=True):
        t=self.wait(txt,seconds);ns=self.nodes(t,txt)
        if unique:check(len(ns)==1,'Control ambiguo: '+txt)
        n=ns[0];x,y,X,Y=bounds(n);adb('shell','input','tap',(x+X)//2,(y+Y)//2);time.sleep(.4)
    def tab(self,txt):
        self.tap(txt)
        time.sleep(.8)
    def screenshot(self,name,title,theme,expected,modo='lista'):
        t=self.wait(expected)
        # Screen+tree close in time; no typing/scrolling during capture.
        buf=adb('exec-out','screencap','-p',raw=True)
        buf,masks=mask_png(buf,t,modo)
        path=CAP/(name+'_'+theme+'.png');path.write_bytes(buf)
        ROWS.append(dict(archivo=path.name,titulo=title,tema=theme,origen='Portal remoto real',redacciones=masks))
        say('  OK captura '+path.name)
    def back(self):adb('shell','input','keyevent','4');time.sleep(.4)
    def open(self):
        adb('shell','am','force-stop',APP);adb('shell','am','start','-W','-n',APP+'/.AccesoDonnaActivity',timeout=30)
        t=self.wait('Inicio',30)
        check(any(n.get(k) in ('✦ Personal · Conexión remota','✦ Administración · Conexión remota') for n in t.iter('node') for k in ('text','content-desc')),'No se restauró sesión de personal. No se solicitan credenciales.')

# Existing APK tests already contain capture hooks; replay exactly the chosen methods.
def test_batch(theme,session,extra):
    tests=[APP+'.RegresionTemasTest#inicio_real_y_navegacion_validada',APP+'.RegresionTemasTest#pedido_real_actualiza_panel_y_avanza_hasta_entregado',APP+'.ActivitiesDonnaTest#intents_explicitos_comparten_pedido_y_repartidor']
    if extra:tests += [APP+'.AvisosDonnaTest#servicio_real_respeta_permiso_y_no_duplica',APP+'.EventoWifiRealTest#evento_wifi_real_actualiza_interfaz_y_restaura_estado']
    log=REPORT/('capturas-instrumentadas-'+theme+'.txt')
    args=[*ADB,'shell','am','instrument','-w','-r','-e','evidenciaDonna',session,'-e','temaEsperado',theme,'-e','perfilDonna','normal','-e','class',','.join(tests),VALID.RUNNER]
    start=time.monotonic()
    shade_safe=False
    if extra:
        # Android's notification list is checked without dumping bodies or titles.
        try:
            r=subprocess.run([*ADB,'shell','cmd','notification','list'],capture_output=True,text=True,timeout=15)
            shade_safe=(r.returncode==0 and not r.stdout.strip() and not r.stderr.strip())
        except subprocess.TimeoutExpired:pass
    with log.open('wb') as f:r=subprocess.run(args,stdout=f,stderr=subprocess.STDOUT,timeout=300)
    s=log.read_text(errors='replace');passed=re.search(r'OK\s*\((\d+) tests?\)',s)
    good=r.returncode==0 and passed and int(passed[1])==len(tests) and bool(re.search(r'INSTRUMENTATION_CODE:\s*-1\b',s)) and not re.search(r'INSTRUMENTATION_STATUS_CODE:\s*-(?:1|2|3|4)\b|FAILURES!!!|INSTRUMENTATION_FAILED',s)
    check(good,'Pruebas de capturas de '+theme+' no aprobadas; consulta '+log.name)
    say(f'  {len(tests)}/{len(tests)} comprobaciones de captura ({theme}) en {time.monotonic()-start:.1f}s')
    expected=list(TITLES)[:8]+(list(TITLES)[8:] if extra else [])
    for key in expected:
        src=f'files/evidencia_donna_{session}/normal_{theme}_{key}.png'
        try:buf=adb('exec-out','run-as',APP,'cat',src,raw=True)
        except RuntimeError:buf=b''
        if not buf.startswith(b'\x89PNG\r\n\x1a\n'):
            OMISSIONS.append(f'{theme}: {TITLES[key]} sin captura (notificación puede estar denegada).');continue
        redactions=0
        if key=='09_servicio_notificacion' and not shade_safe:
            OMISSIONS.append('Notificación: prueba aprobada; captura de la cortina omitida por notificaciones preexistentes o lista no verificable.')
            continue
        if key=='10_evento_wifi_real':
            # This test uses the existing local Room. Preserve the header/status only, not any customer/order cards.
            w,h,bpp,rs=png_read(buf)
            bar=bytes((73,66,83,255)[:bpp])*w
            for yy in range(int(h*.26),h):rs[yy][:]=bar
            buf=png_write(w,h,bpp,rs);redactions=1
        p=CAP/('20_'+key+'_'+theme+'.png');p.write_bytes(buf)
        ROWS.append(dict(archivo=p.name,titulo=TITLES[key],tema=theme,origen='Instrumentación Android, datos de prueba' if key not in ('09_servicio_notificacion','10_evento_wifi_real') else 'Instrumentación Android, componente del dispositivo',redacciones=redactions))
    return len(tests)

def remote_flow(theme):
    ui=Ui()
    try:
        ui.open()
        def stage(name,act):
            try:act()
            except (RuntimeError,subprocess.TimeoutExpired,ET.ParseError) as e:
                OMISSIONS.append(f'{theme} · {name}: {e}');say('  AVISO '+OMISSIONS[-1]);return False
            return True
        stage('Inicio',lambda:ui.screenshot('01_portal_inicio','Inicio del portal con sesión de personal',theme,'Una luna. Mil sabores.',modo='inicio'))
        def clients():
            ui.tab('Clientes');ui.screenshot('02_portal_clientes','CRUD: lista, búsqueda y orden de clientes',theme,'Registrar cliente')
            ui.tap('Registrar cliente');ui.screenshot('03_portal_formulario','Validación: formulario vacío, datos obligatorios',theme,'Nuevo cliente',modo='dialogo');ui.tap('Cancelar')
        stage('Clientes y validación',clients)
        # Restart after each flow to ensure a failed dialog will not interfere with other screens.
        def orders():
            ui.open();ui.tab('Pedidos');ui.screenshot('04_portal_pedidos','Pedidos, filtros y conexión Realtime',theme,'Seguimiento en tiempo real')
            t=ui.tree()
            if ui.nodes(t,'Estado: Todos'):
                ui.tap('Estado: Todos');ui.screenshot('05_portal_filtros','Categorías de estado de pedidos',theme,'EN PREPARACION',modo='menu');ui.back()
            t=ui.tree()
            if not ui.nodes(t,'Detalle e historial') and not ui.nodes(t,'No hay pedidos disponibles.') and not ui.nodes(t,'No hay coincidencias.'):
                for _ in range(3):
                    # Scroll only the list. No clicks on mutations.
                    rootnode=next(t.iter('node'),None);x,y,X,Y=bounds(rootnode) if rootnode is not None else (0,0,0,0)
                    if X<=x or Y<=y:break
                    adb('shell','input','swipe',(x+X)//2,y+int((Y-y)*.83),(x+X)//2,y+int((Y-y)*.36),'450')
                    time.sleep(.5);t=ui.tree()
                    if ui.nodes(t,'Detalle e historial'):break
            if ui.nodes(t,'Detalle e historial'):
                ui.tap('Detalle e historial',unique=False)
                ui.screenshot('06_portal_historial','Detalle e historial del pedido existente (datos protegidos)',theme,'Historial',modo='dialogo');ui.tap('Cerrar')
            else:OMISSIONS.append(f'{theme} · Historial remoto: ninguna fila con detalle visible; historial local y SQL sí comprobados.')
        stage('Pedidos e historial',orders)
        def catalogo():
            ui.open();ui.tab('Pedidos');ui.tap('Nuevo pedido')
            ui.wait('Confirmar pedido')
            # Sólo consultar el formulario. No se ejecuta ninguna mutación.
            ui.screenshot('06b_portal_nuevo_pedido','Formulario de pedido con selección de categoría y tamaño',theme,'Confirmar pedido',modo='dialogo')
            ui.tap('Cancelar')
        stage('Formulario y catálogo',catalogo)
        def notices():
            ui.open();ui.tab('Avisos');ui.screenshot('07_portal_avisos','Avisos remotos y suscripción Realtime',theme,'Avisos en tiempo real')
        stage('Avisos',notices)
    finally:ui.clean()

def medir_perfil(h,ah,serial):
    ui=Ui()
    dest=ROOT/'evidencias/semana9/reportes'/dt.datetime.now().strftime('%Y%m%d-%H%M%S-%f')
    dest.mkdir(parents=True,exist_ok=False)
    try:
        adb('shell','am','force-stop',APP)
        arranque=adb('shell','am','start','-W','-n',APP+'/.AccesoDonnaActivity',timeout=40)
        (dest/'despues-arranque.txt').write_text(arranque+'\n')
        ui.wait('Una luna. Mil sabores.',30)
        adb('shell','dumpsys','gfxinfo',APP,'reset')
        ui.tab('Clientes');ui.wait('Registrar cliente')
        ui.tab('Pedidos');ui.wait('Nuevo pedido')
        t=ui.tree()
        if not ui.nodes(t,'Detalle e historial'):
            for _ in range(3):
                n=next(t.iter('node'),None)
                if n is None:break
                x,y,X,Y=bounds(n)
                if X<=x or Y<=y:break
                adb('shell','input','swipe',(x+X)//2,y+int((Y-y)*.83),(x+X)//2,y+int((Y-y)*.36),'450')
                time.sleep(.5);t=ui.tree()
                if ui.nodes(t,'Detalle e historial'):break
        if ui.nodes(t,'Detalle e historial'):
            ui.tap('Detalle e historial',unique=False);ui.wait('Historial');ui.tap('Cerrar')
            historial=True
        else:
            historial=False
        ui.tab('Avisos');ui.wait('Activar avisos del dispositivo')
        datos=adb('shell','dumpsys','gfxinfo',APP,timeout=30)
        check(re.search(r'Total frames rendered:\s*[1-9][0-9]*',datos),'No se registraron frames en el recorrido.')
        (dest/'despues-gfxinfo.txt').write_text(datos+'\n')
        resultado=dict(estado='OK',modo='perfil',etiqueta='despues',dispositivo=serial,
            huella_fuentes=h,apk_sha256=ah,recorrido='Inicio → Clientes → Pedidos → '+('Historial → ' if historial else '')+'Avisos',
            metodo='ADB automatizado, sin captura durante medición')
        write_json(dest/'resultado.json',resultado)
        say('Perfil automatizado: '+resultado['recorrido'])
        return dest/'resultado.json',resultado
    finally:ui.clean()

def metricas(reports):
    if 'perfil' not in reports:return 'Sin medición de la versión actual.'
    p,_=reports['perfil'];s=(p.parent/'despues-gfxinfo.txt').read_text(errors='replace')
    return '\n'.join(l.strip() for l in s.splitlines() if re.match(r'\s*(?:Total frames rendered|Janky frames(?: \(legacy\))?|\d+th percentile):',l)) or 'Consultar reporte gfxinfo.'

def make_index(reports,extra_count,href_prefix='',local=False):
    mat=reports['matriz'][1];ln=mat['lint'];realtime='realtime' in reports;perf='perfil' in reports
    def link(kind,name):
        if local:
            if kind=='sql':target=ROOT/'supabase/verificaciones'/name
            else:target=reports[kind][0].parent/name
            return esc(Path(os.path.relpath(target,CAP)).as_posix())
        return esc({'matriz':'reportes/final/','realtime':'realtime/','perfil':'rendimiento/','sql':'../../supabase/verificaciones/'}[kind]+name)
    parts=['<!doctype html><html lang="es"><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1"><title>Donna Luna · Evidencias EFT</title><style>body{font-family:system-ui,sans-serif;margin:auto;max-width:1050px;background:#f8f6fa;color:#30233e;padding:28px}header{background:#382444;color:white;padding:24px;border-radius:16px}h1,h2,h3{line-height:1.25}table{width:100%;border-collapse:collapse;background:white}td,th{text-align:left;padding:9px;border-bottom:1px solid #e4dae9;vertical-align:top}figure{margin:0;border:1px solid #e4dae9;border-radius:12px;background:white;padding:12px;break-inside:avoid}figure img{width:100%;height:auto;max-height:720px;object-fit:contain}figcaption{font-size:.92rem;margin:8px 0}.gallery{display:grid;grid-template-columns:repeat(auto-fit,minmax(225px,1fr));gap:12px}.note{background:#fff3d9;padding:12px;border-radius:8px}code,pre{white-space:pre-wrap;overflow-wrap:anywhere}a{color:#613383}@media print{body{padding:0;background:white}.gallery{grid-template-columns:repeat(2,1fr)}figure img{max-height:480px}}</style><body>']
    a=parts.append
    a('<header><h1>☾ Donna Luna Pizzería · EFT Semana 9</h1><p>Evidencias de ejecución en el emulador, ordenadas por flujo funcional.</p></header>')
    a(f'<h2>1. Resultado técnico</h2><p><strong>{265+int(realtime)}/{265+int(realtime)} ejecuciones de la matriz y Realtime aprobadas</strong> (145 unitarias; 60 instrumentadas por tema; {int(realtime)} integración autenticada). Se realizaron además {extra_count} ejecuciones dirigidas de captura; son repeticiones/casos adicionales y no se suman a la matriz.</p>')
    a('<table><tr><th>Módulo</th><th>Unitarias</th><th>Errores Lint</th><th>Advertencias Lint</th></tr>')
    for key in ('app','datos','utilidades','ui'):a(f'<tr><td>{key}</td><td>{mat["unitarias"].get(key,{}).get("tests","—")}</td><td>{ln[key].get("errors","—")}</td><td>{ln[key].get("warnings","—")}</td></tr>')
    a('</table><p>Versión de APK (SHA-256): <code>'+esc(mat['apk_sha256'])+'</code></p>')
    a('<p><a href="{}">Matriz y resultados por clase</a> · <a href="{}">Compilación y Lint</a>'.format(link('matriz','resultado.json'),link('matriz','gradle.txt')))
    if realtime:a(' · <a href="{}">Prueba Realtime autenticada</a>'.format(link('realtime','realtime-autorizado.txt')))
    a(' · <a href="{}">Prueba SQL de roles y avisos</a></p>'.format(link('sql','resultado_cierre_roles_avisos.json')))
    a('<p><a href="{}">Prueba adicional de validaciones, tamaños, CRUD e idempotencia</a></p>'.format(link('sql','resultado_validaciones_catalogo.json')))
    a('<h2>2. Portal remoto: sesión, navegación y seguimiento</h2><p>Las pantallas se capturan desde la aplicación instalada. Se cubre texto variable o privado con barras; no se alteran los resultados. Revisar visualmente que no quede información privada. Los formularios se recorren sin guardar datos de terceros.</p>')
    def gallery(rows):
        a('<div class="gallery">')
        for d in sorted(rows,key=lambda x:(x['archivo'].rsplit('_',1)[0],0 if x['tema']=='oscuro' else 1)):
            src=href_prefix+d['archivo'];a(f'<figure><a href="{esc(src)}"><img loading="lazy" src="{esc(src)}" alt="{esc(d["titulo"])}"></a><figcaption><strong>{esc(d["titulo"])}</strong> · {esc(d["tema"])}<br>{esc(d["origen"])}'+(f' · {d["redacciones"]} zonas protegidas' if d['redacciones'] else '')+'</figcaption></figure>')
        a('</div>')
    gallery([d for d in ROWS if d['origen']=='Portal remoto real'])
    a('<h2>3. Flujo local de regresión: inicio → cliente → productos → entrega → gestión y avisos</h2><p>Datos ficticios aislados por las pruebas de instrumentación; no representan datos de producción ni sustituyen los ensayos remotos.</p>')
    gallery([d for d in ROWS if d['origen']!='Portal remoto real'])
    a('<h2>4. Backend, seguridad y rendimiento</h2><p>Resultado SQL registrado: aislamiento por roles, transiciones, recordatorios, idempotencia, historial, avisos y publicación Realtime; fixtures de QA revertidos. Los scripts de RPC y aislamiento están incluidos en <code>supabase/verificaciones</code>.</p><pre>'+esc(metricas(reports))+'</pre><p>Medición posterior, no comparación antes/después si no existe una referencia equivalente. Las dos métricas de jank se conservan tal como las informa Android.</p>')
    if perf:a('<p><a href="{}">Registro completo de rendimiento</a></p>'.format(link('perfil','despues-gfxinfo.txt')))
    a('<h2>5. Trazabilidad y límites</h2><table><tr><th>Criterio del README</th><th>Evidencia disponible</th><th>Límite</th></tr>')
    for row in [
      ('Autenticación y recuperación (10)','AccesoPortalDonnaTest, sesión autenticada, PKCE y credenciales inválidas','Recuperación por correo completa requiere cuenta y enlace legítimos.'),
      ('CRUD, listas y categorías (15)','Formularios y filtros remotos; SQL RPC/idempotencia; flujo local','CRUD remoto probado con la RPC real en transacción revertida; la captura de formulario no es una escritura.'),
      ('Registro y seguimiento (15)','SQL de historial, Realtime autenticado, pantalla real si disponible','Cambio propagado entre dos sesiones no se acredita con una sola suscripción.'),
      ('Notificaciones (10)','Servicio local, permiso según AVD, SQL y Realtime de avisos','No prueba una entrega push inmediata en segundo plano; JobScheduler está sujeto a Android.'),
      ('Interfaz (10)','Capturas en tema claro y oscuro; pruebas de regresión','Revisar visualmente las capturas.'),
      ('Animaciones (10)','TransicionesDonnaTest y portada real','Imágenes fijas no demuestran movimiento; mostrarlo en la presentación.'),
      ('Errores (10)','Validación, credenciales inválidas, receptor Wi-Fi, SQL','Consultar registros y casos concretos.'),
      ('Optimización (5)','Perfil posterior y Lint','No afirmar una mejora porcentual sin medición previa comparable.'),
      ('Presentación (10)','Este índice sirve de guía','Kaltura de 5–10 min pendiente de grabación y entrega.'),
      ('Código y APK (5)','Fuentes, APK debug y huella comprobada','La evaluación corresponde al docente.')]:a('<tr>'+''.join('<td>'+esc(v)+'</td>' for v in row)+'</tr>')
    a('</table><h3>Capturas no obtenidas o incidencias</h3>')
    if OMISSIONS:a('<ul class="note">'+''.join('<li>'+esc(x)+'</li>' for x in OMISSIONS)+'</ul>')
    else:a('<p>Sin incidencias de captura registradas.</p>')
    a('<p>Las pruebas que dependen de correo, contraseñas y otra sesión no se simulan ni se declaran aprobadas. El índice no contiene credenciales.</p>')
    a('<h2>6. Guía breve para la presentación Kaltura (6–8 minutos)</h2><ol><li>0:00–0:45: presentar Donna Luna, propósito, módulos y arquitectura MVVM.</li><li>0:45–1:45: acceso y recuperación; explicar PKCE y mostrar sólo pantallas sin credenciales.</li><li>1:45–3:15: clientes, pedidos, filtros y CRUD de un registro ficticio si está disponible.</li><li>3:15–4:30: seguimiento, historial, Realtime, avisos y funcionamiento del receptor Wi-Fi.</li><li>4:30–5:30: temas, animaciones y validaciones de entradas.</li><li>5:30–6:30: pruebas, resultado de Lint, medición de rendimiento y entrega.</li></ol><p>Esta guía no sustituye la grabación real. No presentar las acciones no ejecutadas como pruebas aprobadas.</p></body></html>')
    return ''.join(parts)

def package(reports,apk,ah,run_id,index,manifest,script,out):
    # Delegate original integrity/security gate, then include only this batch of screenshots.
    with tempfile.TemporaryDirectory(prefix='donna-entrega-') as tmp:
        initial=Path(tmp)/'original.zip'
        r=subprocess.run([sys.executable,str(ROOT/'scripts/empacar_eft.py'),'--salida',str(initial),'--sin-capturas'],cwd=ROOT)
        check(r.returncode==0 and initial.is_file(),'El empaquetador oficial no aprobó el proyecto.')
        # No overwriting existing submission; ZIP is only published after validation.
        building=Path(tmp)/'final.zip'
        pre='PizzeriaApp/evidencias/semana9/'
        with zipfile.ZipFile(initial) as src, zipfile.ZipFile(building,'w',zipfile.ZIP_DEFLATED,compresslevel=6) as dst:
            for x in src.infolist():
                if x.filename.startswith(pre+'capturas/'):continue
                # Preserve original sources/report bytes; discard unrelated captures.
                with src.open(x) as f,dst.open(x.filename,'w') as t:shutil.copyfileobj(f,t)
            for d in ROWS:dst.write(CAP/d['archivo'],pre+'capturas/'+d['archivo'])
            dst.writestr(pre+'Indice_evidencias.html',index)
            dst.write(manifest,pre+'manifest_capturas.json')
            for p in sorted(REPORT.glob('capturas-instrumentadas-*.txt')):dst.write(p,pre+'reportes/capturas/'+p.name)
            # El automatizador ya se incluye una sola vez bajo scripts/.
        with zipfile.ZipFile(building) as z:
            check(z.testzip() is None,'ZIP final corrupto.')
            check(len(z.namelist())==len(set(z.namelist())),'ZIP con duplicados.')
            check(hashlib.sha256(z.read('DonnaLunaPizzeria.apk')).hexdigest()==ah,'El APK final difiere del validado.')
            for d in ROWS:check(pre+'capturas/'+d['archivo'] in z.namelist(),'Falta una captura en ZIP.')
        check(out.parent.is_dir(),'La carpeta de salida no existe.')
        # Publish atomically on the destination filesystem, exclusive and no partial submission.
        tempout=None
        try:
            with tempfile.NamedTemporaryFile(dir=out.parent,prefix='.donna-entrega-',suffix='.tmp',delete=False) as t:
                tempout=Path(t.name)
                with building.open('rb') as f:shutil.copyfileobj(f,t)
                t.flush();os.fsync(t.fileno())
            check(sha(tempout)==sha(building),'La copia final no coincide con el paquete validado.')
            os.link(tempout,out)
        finally:
            if tempout is not None:tempout.unlink(missing_ok=True)
    say('ZIP VERIFICADO: '+str(out))

def main():
    global ROOT,VALID,ADB,CAP,REPORT
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('--proyecto',type=Path,default=Path.cwd());p.add_argument('--dispositivo',default='emulator-5554');p.add_argument('--salida',type=Path);p.add_argument('--solo-capturas',action='store_true');p.add_argument('--simular',action='store_true');args=p.parse_args()
    ROOT=args.proyecto.resolve();check((ROOT/'scripts/validar_semana9.py').is_file(),'Ejecuta desde la carpeta PizzeriaApp.')
    VALID=load_validator(ROOT);reports,h,ah,apk,testapk=read_reports(ROOT,VALID)
    say('Matriz vigente: 145 unitarias + 120 instrumentadas. Realtime: '+('1/1' if 'realtime' in reports else 'sin informe compatible')+'. Perfil: '+('disponible' if 'perfil' in reports else 'pendiente'))
    if args.simular:return
    adb_exe=VALID.find_adb();serials=VALID.devices(adb_exe,args.dispositivo);check(len(serials)==1 and serials[0].startswith('emulator-'),'La auditoría de Wi-Fi se limita a un emulador.')
    ADB=[adb_exe,'-s',serials[0]]
    start=dt.datetime.now().strftime('%Y%m%d-%H%M%S')+'-'+uuid.uuid4().hex[:6];base=ROOT/'evidencias/semana9'; CAP=base/'capturas'/start;REPORT=base/'auditoria_capturas'/start
    out=(args.salida or ROOT.parent/('DonnaLunaPizzeria_Entrega_EFT.zip')).expanduser().resolve()
    if not args.solo_capturas and out.exists():out=out.with_name(out.stem+'_'+start+out.suffix)
    CAP.mkdir(parents=True,exist_ok=False);REPORT.mkdir(parents=True,exist_ok=False)
    initial=adb('shell','cmd','uimode','night');m=re.search(r'Night mode:\s*(yes|no|auto)\b',initial,re.I);check(m,'Tema original no restaurable; no se cambia el modo.')
    original=m[1].lower(); count=0
    wifi_original=adb('shell','settings','get','global','wifi_on',check=False)
    check(wifi_original in ('0','1'),'No se pudo verificar el estado inicial de Wi-Fi del emulador.')
    try:
        for a in (apk,testapk):adb('install','-r',a,timeout=90)
        if 'perfil' not in reports:
            try:reports['perfil']=medir_perfil(h,ah,serials[0])
            except (RuntimeError,subprocess.TimeoutExpired,ET.ParseError) as e:
                OMISSIONS.append('Perfil automatizado: '+str(e))
        # Remote screenshots first: keep the existing authenticated personal account.
        for theme,mode in [('oscuro','yes'),('claro','no')]:
            say('\n--- Portal '+theme+' ---');adb('shell','cmd','uimode','night',mode);time.sleep(.7)
            try:remote_flow(theme)
            except (RuntimeError,subprocess.TimeoutExpired,ET.ParseError) as e:OMISSIONS.append(f'{theme} · Portal: {e}');say('AVISO '+OMISSIONS[-1])
            say('\n--- Regresiones con capturas '+theme+' ---')
            adb('shell','am','force-stop',APP)
            try:count+=test_batch(theme,start,theme=='oscuro')
            except (RuntimeError,subprocess.TimeoutExpired) as e:OMISSIONS.append(f'{theme} · Instrumentación: {e}');say('AVISO '+OMISSIONS[-1])
    finally:
        for a in (APP+'.test',APP):adb('shell','am','force-stop',a,check=False)
        adb('shell','cmd','uimode','night',original,check=False)
        if adb('shell','settings','get','global','wifi_on',check=False)!=wifi_original:
            adb('shell','svc','wifi','enable' if wifi_original=='1' else 'disable',check=False)
        adb('shell','cmd','statusbar','collapse',check=False)
        # Only delete our own temporary evidence from sandbox on emulator, never project files.
        adb('shell','run-as',APP,'rm','-rf','files/evidencia_donna_'+start,check=False)
        adb('shell','am','start','-W','-n',APP+'/.AccesoDonnaActivity',check=False)
    check(VALID.huella_fuentes()==h and VALID.sha256_archivo(apk)==ah,'Fuentes/APK cambiaron durante las capturas.')
    check(ROWS,'No se obtuvo ninguna captura; se conservan los reportes.')
    data={'fecha':start,'matriz':reports['matriz'][0].parent.name,'huella_fuentes':h,'apk_sha256':ah,'pruebas_dirigidas_aprobadas':count,'capturas':[dict(d,sha256=sha(CAP/d['archivo'])) for d in ROWS],'incidencias':OMISSIONS,'alcance':'Sin escrituras remotas durante la captura; formularios y listas reales, texto privado protegido; las ventanas no verificables se omiten.'}
    manifest=REPORT/'manifest_capturas.json';write_json(manifest,data)
    index=make_index(reports,count,'capturas/')
    local_index=CAP/'Indice_evidencias.html';local_index.write_text(make_index(reports,count,'',local=True),encoding='utf-8')
    say(f'\nCAPTURAS: {len(ROWS)} | Incidencias: {len(OMISSIONS)} | Comprobaciones adicionales: {count}')
    say('Índice local: '+str(local_index))
    if not args.solo_capturas:package(reports,apk,ah,start,index,manifest,Path(__file__).resolve(),out)
    if OMISSIONS:say('Revisa las incidencias en el índice. No se han marcado como aprobadas las capturas ausentes.')
    say('La recuperación de contraseña por correo y el video Kaltura siguen requiriendo intervención humana.')

if __name__=='__main__':
    try:main()
    except (RuntimeError, OSError, subprocess.TimeoutExpired, ValueError) as e:
        say('DETENIDO: '+str(e));sys.exit(1)
