#!/usr/bin/env python3
"""Demostración EFT reproducible, con operaciones reales de los tres perfiles ficticios.
Inicia Kaltura antes de ejecutar. No graba ni sube el video; conserva resultados reales.
El recorrido modifica sólo registros ficticios, conserva un pedido entregado y consume su stock.
"""
import argparse
import datetime as dt
import html
import hashlib
import json
import re
import subprocess
import sys
import uuid
import zipfile
from pathlib import Path
import automatizar_evidencias as ev
import validar_semana9 as val

ROOT=Path(__file__).resolve().parents[1]
APP=val.APP
ORDEN=[
 ('recuperacion','Pantalla de recuperación (sin envío de correo ficticio)'),
 ('accesos_demo','Accesos rápidos de demostración'),('acceso_personal_1','Ingreso de personal'),
 ('inicio','Inicio'),('clientes','Consulta de clientes'),('cliente_creado','Alta de cliente temporal'),
 ('cliente_editado','Edición'),('cliente_archivado','Archivo lógico de cliente'),
 ('tiempos','Tiempos de preparación y entrega'),('tiempos_invalidos','Validación de estimaciones'),
 ('catalogo','Selección de producto y tamaño'),('detalle','Detalle, receta e historial'),
 ('asignado','Edición y asignación'),('listo','Pedido listo'),('acceso_repartidor_1','Ingreso de repartidor'),
 ('reparto','Pedido en camino'),('acceso_cliente_1','Ingreso de cliente'),
 ('historial_cliente','Historial del cliente'),('aviso_camino','Aviso de cambio de estado'),
 ('recordatorio_real','Recordatorio real de entrega próxima'),
 ('acceso_repartidor_2','Segundo ingreso de repartidor'),('entregado','Confirmación de entrega'),
 ('acceso_personal_2','Gestión final de personal'),('cierre_personal','Pedido completado'),
 ('pedido_archivado','Archivo de un pedido temporal'),('acceso_cliente_2','Consulta final del cliente'),
 ('historial_final','Historial final'),('avisos_final','Aviso de entrega'),('aviso_android','Notificación Android')]
OPCIONALES={'recordatorio_real','aviso_android'}

def juntar_zip(base,salida,dest,apk_sha):
    if not base.is_file():raise RuntimeError('No está el ZIP EFT de esta revisión. Ejecuta primero el instalador completo.')
    if salida.exists():raise RuntimeError('Ya existe el ZIP con demostración; elige otra ruta con --salida.')
    if not salida.parent.is_dir():raise RuntimeError('No existe la carpeta de salida.')
    with zipfile.ZipFile(base) as z:
        if z.testzip() is not None or len(set(z.namelist()))!=len(z.namelist()):raise RuntimeError('ZIP base dañado o duplicado.')
        if hashlib.sha256(z.read('DonnaLunaPizzeria.apk')).hexdigest()!=apk_sha:raise RuntimeError('El APK del ZIP no coincide.')
        for p in val.archivos_fuentes():
            if z.read('PizzeriaApp/'+p.relative_to(ROOT).as_posix())!=p.read_bytes():raise RuntimeError('ZIP base desactualizado: '+p.name)
        pref='PizzeriaApp/evidencias/semana9/demostracion/'
        # Preservar sólo las evidencias vigentes: no se mezclan dos demostraciones.
        creado=False
        try:
            with zipfile.ZipFile(salida,'x',compression=zipfile.ZIP_DEFLATED,compresslevel=6) as out:
                creado=True
                for info in z.infolist():
                    if not info.filename.startswith(pref):out.writestr(info,z.read(info))
                for p in sorted(dest.iterdir()):
                    if p.is_file():out.write(p,pref+p.name)
            with zipfile.ZipFile(salida) as out:
                if out.testzip() is not None or len(set(out.namelist()))!=len(out.namelist()):raise RuntimeError('No se pudo verificar el ZIP nuevo.')
        except BaseException:
            if creado:salida.unlink(missing_ok=True)
            raise
    print('ZIP FINAL CON DEMOSTRACIÓN VERIFICADO:',salida,flush=True)

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('--dispositivo',default='emulator-5554')
    p.add_argument('--pausa',type=int,default=7,choices=range(0,16),metavar='0..15')
    p.add_argument('--espera-cron',type=int,default=80,choices=range(0,301),metavar='0..300')
    p.add_argument('--sin-zip',action='store_true')
    p.add_argument('--salida',type=Path,default=ROOT.parent/'DonnaLunaPizzeria_Entrega_EFT_DEMO_VIDEO.zip')
    a=p.parse_args()
    if not re.fullmatch(r'emulator-\d+',a.dispositivo):raise RuntimeError('Este recorrido debe ejecutarse sólo en el emulador de demostración.')
    reports,h,ah,apk,testapk=ev.read_reports(ROOT,val)
    if 'realtime' not in reports:raise RuntimeError('Falta Realtime autenticado de esta versión: ejecuta el instalador.')
    base=ROOT.parent/'DonnaLunaPizzeria_Entrega_EFT_DEMO.zip'
    if not a.sin_zip and (not base.is_file() or a.salida.exists()):raise RuntimeError('Falta el ZIP base o ya existe la salida; usa --sin-zip o --salida con otra ruta.')
    subprocess.run([sys.executable,str(ROOT/'scripts/provisionar_demo.py'),'--solo-verificar'],cwd=ROOT,check=True)
    adb=val.find_adb();val.devices(adb,a.dispositivo);cmd=[adb,'-s',a.dispositivo]
    val.run(cmd+['install','-r',str(apk)],timeout=120)
    val.run(cmd+['install','-r',str(testapk)],timeout=120)
    rid=dt.datetime.now().strftime('%Y%m%d-%H%M%S')+'-'+uuid.uuid4().hex[:6]
    dest=ROOT/'evidencias/semana9/demostracion'/rid;dest.mkdir(parents=True)
    log=dest/'ejecucion.txt';folder='files/evidencia_donna_'+rid
    resultado={'estado':'FALLO','huella_fuentes':h,'apk_sha256':ah,'testapk_sha256':val.sha256_archivo(testapk),'matriz':reports['matriz'][0].parent.name}
    def shell(*args,check=True):
        r=subprocess.run(cmd+list(args),stdout=subprocess.PIPE,stderr=subprocess.PIPE,check=check,timeout=30)
        return r.stdout
    permission=False
    try:
        sdk=int(shell('shell','getprop','ro.build.version.sdk').strip())
        if sdk>=33:
            package=shell('shell','dumpsys','package',APP).decode(errors='replace')
            permission=bool(re.search(r'android\.permission\.POST_NOTIFICATIONS:\s*granted=false',package))
            if permission:
                shell('shell','pm','grant',APP,'android.permission.POST_NOTIFICATIONS')
        print('=== COMIENZA RECORRIDO REAL PARA KALTURA ===',flush=True)
        print('Narración: acceso → clientes → pedido y tiempos → reparto → cliente → avisos → historial y cierre.',flush=True)
        duracion=val.run(cmd+['shell','am','instrument','-w','-r','-e','class',APP+'.DemoFlujoDonnaTest',
                        '-e','permitirDemoRemota','true','-e','pausaDemo',str(a.pausa),'-e','esperaCron',str(a.espera_cron),
                        '-e','perfilDonna','demo','-e','temaEsperado','sistema','-e','evidenciaDonna',rid,val.RUNNER],log=log,timeout=900)
        salida=log.read_text()
        if not (re.search(r'OK \(1 test\)',salida) and re.search(r'INSTRUMENTATION_CODE:\s*-1\b',salida) and 'DEMO CONFIRMADO:' in salida) or re.search(r'FAILURES!!!|INSTRUMENTATION_FAILED|INSTRUMENTATION_STATUS_CODE:\s*-(?:1|2|3|4)\b',salida):
            raise RuntimeError('El recorrido no se completó. No se generará evidencia aprobada ni se reintentará a ciegas.')
        disponibles=set(shell('shell','run-as',APP,'ls',folder).decode().splitlines())
        manifest=[]
        for i,(name,title) in enumerate(ORDEN,1):
            remoto='demo_sistema_'+name+'.png'
            if remoto not in disponibles:
                if name in OPCIONALES:continue
                raise RuntimeError('Captura de etapa obligatoria ausente: '+name)
            data=shell('exec-out','run-as',APP,'cat',folder+'/'+remoto)
            if not data.startswith(b'\x89PNG\r\n\x1a\n'):raise RuntimeError('Captura PNG inválida: '+name)
            local=dest/(f'{i:02d}_{name}.png');local.write_bytes(data)
            manifest.append({'archivo':local.name,'etapa':title,'sha256':val.sha256_archivo(local)})
        resultado.update(estado='OK',exitosas=1,segundos=duracion,capturas=manifest,
            recordatorio_real='Próxima entrega: confirmada' in salida,
            notificacion_android='notificación Android real comprobada' in salida)
        cuerpo=''.join(f'<figure><img loading="lazy" src="{x["archivo"]}" alt="{html.escape(x["etapa"])}"><figcaption>{html.escape(x["etapa"])}</figcaption></figure>' for x in manifest)
        (dest/'Indice_demostracion.html').write_text('<!doctype html><html lang="es"><meta charset="utf-8"><title>Donna Luna · Demostración EFT</title><style>body{font:17px system-ui;background:#201629;color:#fff;padding:24px}main{display:grid;grid-template-columns:repeat(auto-fit,minmax(220px,1fr));gap:14px}figure{margin:0;padding:12px;background:#352047;border-radius:12px}img{width:100%;height:auto}figcaption{margin-top:8px}</style><h1>Donna Luna · Recorrido de los tres perfiles</h1><p>1/1 flujo real aprobado. Recordatorio cron: '+('confirmado' if resultado['recordatorio_real'] else 'no observado en la ventana de prueba')+'. Notificación Android: '+('comprobada con JobScheduler' if resultado['notificacion_android'] else 'no confirmada')+'.</p><main>'+cuerpo+'</main></html>',encoding='utf-8')
    finally:
        (dest/'resultado.json').write_text(json.dumps(resultado,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
        shell('shell','run-as',APP,'rm','-rf',folder,check=False)
        if permission:shell('shell','pm','revoke',APP,'android.permission.POST_NOTIFICATIONS',check=False)
        shell('shell','am','start','-n',APP+'/.AccesoDonnaActivity',check=False)
    print('RECORRIDO: 1/1 | Capturas:',len(resultado['capturas']),'| Índice:',dest/'Indice_demostracion.html',flush=True)
    if not resultado['recordatorio_real']:print('Recordatorio del cron no observado; no se declara un resultado falso.',flush=True)
    if not resultado['notificacion_android']:print('Notificación Android no confirmada; consultar el informe y permisos.',flush=True)
    if not a.sin_zip:juntar_zip(base,a.salida.expanduser().resolve(),dest,ah)
    print('Detén Kaltura cuando termines tu explicación de pruebas, arquitectura y conclusiones.',flush=True)
    print('Tras el video, restaura el cron cada cinco minutos con supabase/verificaciones/restaurar_cron_despues_demo.sql.',flush=True)

if __name__=='__main__':
    try:main()
    except (RuntimeError,ValueError,OSError,subprocess.SubprocessError,KeyError) as e:
        print('DETENIDO:',e,file=sys.stderr);sys.exit(1)
