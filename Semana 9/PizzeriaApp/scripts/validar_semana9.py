#!/usr/bin/env python3
"""Validación reproducible de Donna Luna · EFT Semana 9 (línea base). No publica ni modifica fuentes."""
import argparse
import hashlib
import datetime as dt
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import time
import threading
import queue
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
APP = 'com.donnaluna.pizzeriaapp'
RUNNER = APP + '.test/androidx.test.runner.AndroidJUnitRunner'
MODULES = ('datos', 'utilidades', 'ui')
INSTRUMENTED_CLASSES = (APP + '.RegresionTemasTest', APP + '.TransicionesDonnaTest', APP + '.PersistenciaRoomTest', APP + '.ActivitiesDonnaTest', APP + '.AvisosDonnaTest', APP + '.ProveedorDonnaTest', APP + '.ReceptorWifiDonnaTest', APP + '.EnlacesDonnaTest', APP + '.BackendDonnaTest', APP + '.AccesoPortalDonnaTest', APP + '.RealtimeDonnaTest')
EXPECTED_BY_CLASS = {INSTRUMENTED_CLASSES[0]: 14, INSTRUMENTED_CLASSES[1]: 3, INSTRUMENTED_CLASSES[2]: 17, INSTRUMENTED_CLASSES[3]: 3, INSTRUMENTED_CLASSES[4]: 3, INSTRUMENTED_CLASSES[5]: 3, INSTRUMENTED_CLASSES[6]: 3, INSTRUMENTED_CLASSES[7]: 3, INSTRUMENTED_CLASSES[8]: 2, INSTRUMENTED_CLASSES[9]: 4, INSTRUMENTED_CLASSES[10]: 5}
EXPECTED_INSTRUMENTED = sum(EXPECTED_BY_CLASS.values())


# Archivos del proyecto que participan en la entrega; no se incluyen cachés o credenciales.
def archivos_fuentes():
    rutas=[]
    carpetas=['gradle','supabase','scripts']+[m+'/src' for m in ('app',*MODULES)]+[m+'/schemas' for m in ('app',*MODULES)]
    for nombre in carpetas:
        d=ROOT/nombre
        if d.is_dir():
            rutas.extend(p for p in d.rglob('*') if p.is_file() and not p.is_symlink() and
                '__pycache__' not in p.parts and p.suffix.lower() not in {'.pyc','.jks','.keystore','.pem','.p12','.key','.db','.sqlite','.sqlite3'} and
                p.name not in {'local.properties','secrets.properties','google-services.json','credentials.json','service-account.json'} and
                not p.name.startswith('.env'))
    for d in [ROOT]+[ROOT/m for m in ('app',*MODULES)]:
        for p in d.iterdir():
            if p.is_file() and not p.is_symlink() and (p.name in {'gradlew','gradlew.bat','gradle.properties','.gitignore','README.md'} or p.suffix in {'.kts','.pro','.gradle'}):
                rutas.append(p)
    return sorted(set(rutas),key=lambda p:p.relative_to(ROOT).as_posix())


def huella_fuentes():
    h=hashlib.sha256()
    for p in archivos_fuentes():
        h.update(p.relative_to(ROOT).as_posix().encode()+b'\0')
        h.update(hashlib.sha256(p.read_bytes()).digest())
    return h.hexdigest()


def sha256_archivo(p):
    h=hashlib.sha256()
    with p.open('rb') as f:
        for b in iter(lambda:f.read(1024*1024),b''):h.update(b)
    return h.hexdigest()


def run(args, log=None, check=True, timeout=None):
    print('>', ' '.join(map(str, args)), flush=True)
    start = time.monotonic()
    if log:
        with log.open('w', encoding='utf-8') as f:
            proc = subprocess.Popen(args, cwd=ROOT, stdout=subprocess.PIPE,
                                    stderr=subprocess.STDOUT, text=True, errors='replace')
            lines = queue.Queue()
            def read_lines():
                try:
                    for line in proc.stdout:
                        lines.put(line)
                finally:
                    lines.put(None)
            threading.Thread(target=read_lines, daemon=True).start()
            try:
                while True:
                    remaining = None if timeout is None else timeout - (time.monotonic() - start)
                    if remaining is not None and remaining <= 0:
                        raise subprocess.TimeoutExpired(args, timeout)
                    try:
                        line = lines.get(timeout=remaining)
                    except queue.Empty:
                        raise subprocess.TimeoutExpired(args, timeout)
                    if line is None:
                        break
                    print(line, end='', flush=True)
                    f.write(line)
                    f.flush()
                remaining = None if timeout is None else max(0.1, timeout - (time.monotonic() - start))
                code = proc.wait(timeout=remaining)
            except (subprocess.TimeoutExpired, KeyboardInterrupt):
                proc.kill()
                proc.wait()
                f.write('\nEjecución interrumpida o límite de tiempo excedido.\n')
                raise
    else:
        code = subprocess.run(args, cwd=ROOT, timeout=timeout).returncode
    elapsed = round(time.monotonic() - start, 3)
    if check and code:
        raise RuntimeError(f'Falló el comando ({code}): {args[0]}')
    return elapsed


def output(args):
    return subprocess.check_output(args, cwd=ROOT, text=True, stderr=subprocess.STDOUT).strip()


def find_adb():
    paths = [shutil.which('adb')]
    for var in ('ANDROID_HOME', 'ANDROID_SDK_ROOT'):
        if os.environ.get(var):
            paths.append(str(Path(os.environ[var]) / 'platform-tools/adb'))
    prop = ROOT / 'local.properties'
    if prop.exists():
        for line in prop.read_text().splitlines():
            if line.startswith('sdk.dir='):
                sdk = line.split('=', 1)[1].replace('\\:', ':').replace('\\ ', ' ')
                paths.append(str(Path(sdk) / 'platform-tools/adb'))
    paths.append(str(Path.home() / 'Android/Sdk/platform-tools/adb'))
    for path in paths:
        if path and Path(path).is_file():
            return path
    raise RuntimeError('No se encontró adb. Configura el SDK en Android Studio.')


def devices(adb, selected):
    connected = [line.split()[0] for line in output([adb, 'devices']).splitlines()[1:]
                 if len(line.split()) >= 2 and line.split()[1] == 'device']
    if selected:
        if selected not in connected:
            raise RuntimeError(f'Dispositivo {selected} no disponible.')
        return [selected]
    if not connected:
        raise RuntimeError('Enciende un AVD o conecta un dispositivo autorizado.')
    return connected


def unit_results(dest):
    result = {}
    for module in MODULES:
        folder = ROOT / module / 'build/test-results/testDebugUnitTest'
        files = sorted(folder.glob('TEST-*.xml'))
        if not files:
            raise RuntimeError(f'No hay XML de {module}.')
        sums = dict(tests=0, failures=0, errors=0, skipped=0, time=0.0)
        target = dest / 'xml' / module
        target.mkdir(parents=True, exist_ok=True)
        for file in files:
            suite = ET.parse(file).getroot()
            for key in ('tests', 'failures', 'errors', 'skipped'):
                sums[key] += int(suite.get(key, '0'))
            sums['time'] += float(suite.get('time', '0'))
            shutil.copy2(file, target / file.name)
        sums['time'] = round(sums['time'], 3)
        result[module] = sums
        print(module, sums)
    return result


def lint_results(dest):
    result = {}
    for module in ('app', *MODULES):
        path = ROOT / module / 'build/reports/lint-results-debug.sarif'
        if not path.is_file():
            # Some library variants only produce the text/XML report.
            xml = path.with_suffix('.xml')
            if xml.is_file():
                issues = ET.parse(xml).getroot().findall('issue')
                levels = [i.get('severity', '').lower() for i in issues]
                result[module] = {'errors': sum(x in ('error', 'fatal') for x in levels),
                                  'warnings': levels.count('warning')}
                shutil.copy2(xml, dest / f'lint-{module}.xml')
            else:
                txt = path.with_suffix('.txt')
                if txt.is_file():
                    text = txt.read_text(errors='replace')
                    match = re.search(r'(\d+) errors?,\s*(\d+) warnings?', text, re.I)
                    if match:
                        result[module] = dict(errors=int(match[1]), warnings=int(match[2]))
                    else:
                        result[module] = {'estado': 'revisar reporte de texto'}
                    shutil.copy2(txt, dest / f'lint-{module}.txt')
                else:
                    result[module] = {'estado': 'sin reporte legible; revisar salida Gradle'}
            continue
        data = json.loads(path.read_text())
        issues = [i for r in data.get('runs', []) for i in r.get('results', [])]
        levels = [i.get('level', 'warning') for i in issues]
        result[module] = dict(errors=levels.count('error'), warnings=levels.count('warning'))
        shutil.copy2(path, dest / f'lint-{module}.sarif')
    return result


def instrument(adb, serial, dest):
    base = [adb, '-s', serial]
    model = output(base + ['shell', 'getprop', 'ro.product.model'])
    api = output(base + ['shell', 'getprop', 'ro.build.version.sdk'])
    label = re.sub(r'[^A-Za-z0-9_-]+', '_', f'{model}_{serial}')
    # Read original mode, restoring it after the matrix even on failure.
    original = output(base + ['shell', 'cmd', 'uimode', 'night'])
    mode = re.search(r'Night mode:\s*(yes|no|auto|custom)\b', original, re.I)
    if not mode or mode[1].lower() == 'custom':
        raise RuntimeError(f'Modo nocturno no restaurable automáticamente: {original}')
    apk = ROOT / 'app/build/outputs/apk/debug/app-debug.apk'
    testapk = ROOT / 'app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk'
    for path in (apk, testapk):
        if not path.is_file():
            raise RuntimeError(f'Falta el APK: {path}')
        run(base + ['install', '-r', str(path)])
    results = []
    try:
        for tema, night in [('claro', 'no'), ('oscuro', 'yes')]:
            run(base + ['shell', 'am', 'force-stop', APP])
            run(base + ['shell', 'cmd', 'uimode', 'night', night])
            log = dest / f'instrumentadas-{label}-{tema}.txt'
            evidencia = os.environ.get("DONNA_EVIDENCIA_ID")
            extras = ["-e", "evidenciaDonna", evidencia] if evidencia else []
            seconds = run(base + ['shell', 'am', 'instrument', '-w', '-r', *extras,
                                  '-e', 'temaEsperado', tema, '-e', 'class',
                                  ','.join(INSTRUMENTED_CLASSES), RUNNER], log, timeout=360)
            text = log.read_text(errors='replace')
            match = re.search(r'OK\s*\((\d+) tests?\)', text)
            passed = int(match[1]) if match else 0
            if passed != EXPECTED_INSTRUMENTED or not re.search(r'INSTRUMENTATION_CODE:\s*-1\b', text) or re.search(r'INSTRUMENTATION_STATUS_CODE:\s*-(?:1|2|3|4)\b|FAILURES!!!|INSTRUMENTATION_FAILED', text):
                raise RuntimeError(f'Validación instrumentada no aprobada: {model} {tema}. Revisa {log.name}.')
            completadas = {clase: 0 for clase in INSTRUMENTED_CLASSES}
            clase_actual = None
            for line in text.splitlines():
                if line.startswith('INSTRUMENTATION_STATUS: class='):
                    clase_actual = line.split('=', 1)[1].strip()
                elif line.strip() == 'INSTRUMENTATION_STATUS_CODE: 0' and clase_actual in completadas:
                    completadas[clase_actual] += 1
                    clase_actual = None
            if completadas != EXPECTED_BY_CLASS:
                raise RuntimeError(f'Faltan casos de alguna clase: {completadas}. Revisa {log.name}.')
            results.append(dict(modelo=model, serial=serial, api=api, tema=tema,
                                exitosas=passed, por_clase=completadas,
                                segundos=seconds, registro=log.name))
    finally:
        for paquete in (APP + '.test', APP):
            run(base + ['shell', 'am', 'force-stop', paquete], check=False, timeout=20)
        run(base + ['shell', 'cmd', 'uimode', 'night', mode[1].lower()], check=False, timeout=20)
    return results


def profile(adb, serial, dest, label):
    base = [adb, '-s', serial]
    run(base + ['shell', 'am', 'force-stop', APP])
    start = output(base + ['shell', 'am', 'start', '-W', '-n', APP + '/.AccesoDonnaActivity'])
    (dest / f'{label}-arranque.txt').write_text(start + '\n')
    output(base + ['shell', 'dumpsys', 'gfxinfo', APP, 'reset'])
    input('Inicia sesión autorizada y recorre Inicio → Clientes → Pedidos → Historial → Avisos. Al terminar pulsa Enter aquí. ')
    data = output(base + ['shell', 'dumpsys', 'gfxinfo', APP])
    (dest / f'{label}-gfxinfo.txt').write_text(data + '\n')
    print('\n'.join(line for line in data.splitlines() if re.search(r'Total frames rendered|Janky frames|\d+th percentile', line)))
    print('Usa mismo AVD, tema y recorrido para comparar; no grabes video durante la medición.')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--rapido', action='store_true', help='Solo unitarias incrementales; no matriz ni lint.')
    parser.add_argument('--reanudar', action='store_true', help='Reutiliza reportes unitarios y Lint existentes; recompila APK de pruebas incrementalmente.')
    parser.add_argument('--dispositivo', help='Serial adb; por defecto, todos los dispositivos activos.')
    parser.add_argument('--realtime-autorizado', action='store_true', help='Comprueba suscripción real usando sesión de demostración ya iniciada.')
    parser.add_argument('--perfil', choices=('antes', 'despues'), help='Mide una app ya instalada; no compila ni instala.')
    args = parser.parse_args()
    if sum(bool(x) for x in (args.reanudar,args.rapido,args.perfil,args.realtime_autorizado))>1:
        parser.error('Selecciona un único modo de validación.')
    stamp = dt.datetime.now().strftime('%Y%m%d-%H%M%S-%f')
    dest = ROOT / 'evidencias/semana9/reportes' / stamp
    dest.mkdir(parents=True)
    report = {'fecha': stamp, 'modo': 'rapido' if args.rapido else 'completo'}
    try:
        if args.reanudar:
            report.update(modo='reanudar', unitarias_reutilizadas=True, lint_reutilizado=True)
        if args.realtime_autorizado:
            adb=find_adb()
            serials=devices(adb,args.dispositivo)
            if len(serials)!=1: raise RuntimeError('Selecciona un único AVD.')
            base=[adb,'-s',serials[0]]
            apk=ROOT/'app/build/outputs/apk/debug/app-debug.apk'
            testapk=ROOT/'app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk'
            huella=huella_fuentes()
            apksha=sha256_archivo(apk)
            # La prueba sólo utiliza una versión que ya superó la matriz principal.
            informes=(ROOT/'evidencias/semana9/reportes').glob('*/resultado.json')
            def coincide(p):
                try: r=json.loads(p.read_text())
                except Exception:return False
                return (r.get('estado')=='OK' and r.get('huella_fuentes')==huella and r.get('apk_sha256')==apksha
                        and r.get('total',{}).get('tests')==145 and r.get('ejecuciones_instrumentadas_exitosas',0)>=120)
            if not any(coincide(p) for p in informes):
                raise RuntimeError('Primero aprueba la matriz completa de esta revisión.')
            for path in (apk,testapk):run(base+['install','-r',str(path)],timeout=60)
            log=dest/'realtime-autorizado.txt'
            segundos=run(base+['shell','am','instrument','-w','-r','-e','class',APP+'.RealtimeAutorizadoDonnaTest',RUNNER],log,timeout=90)
            contenido=log.read_text(errors='replace')
            if (not re.search(r'OK\s*\(1 tests?\)',contenido) or not re.search(r'INSTRUMENTATION_CODE:\s*-1\b',contenido)
                or re.search(r'INSTRUMENTATION_STATUS_CODE:\s*-(?:1|2|3|4)\b|FAILURES!!!|INSTRUMENTATION_FAILED',contenido)):
                raise RuntimeError('Suscripción real no confirmada. Comprueba que hayas iniciado sesión con una cuenta autorizada.')
            report.update(estado='OK',modo='realtime-autorizado',exitosas=1,segundos=segundos,huella_fuentes=huella,apk_sha256=apksha)
            print('Realtime autorizado: 1/1. Reportes:',dest)
            return
        if args.perfil:
            adb = find_adb()
            serials = devices(adb, args.dispositivo)
            if len(serials) != 1:
                raise RuntimeError('Usa --dispositivo SERIAL para medir un solo AVD.')
            profile(adb, serials[0], dest, args.perfil)
            report.update(estado='OK', modo='perfil', etiqueta=args.perfil, dispositivo=serials[0],
                          huella_fuentes=huella_fuentes(), apk_sha256=sha256_archivo(ROOT/'app/build/outputs/apk/debug/app-debug.apk'))
            return
        tasks = [f':{m}:testDebugUnitTest' for m in MODULES]
        if args.reanudar:
            tasks = [':app:assembleDebug', ':app:assembleDebugAndroidTest']
        elif not args.rapido:
            tasks += [':app:assembleDebug', ':app:assembleDebugAndroidTest', 'lintDebug']
        flags = ['--no-configuration-cache', '--console=plain']
        if not args.rapido and not args.reanudar:
            flags += ['--rerun-tasks', '--no-build-cache']
        report['gradle_segundos'] = run(['bash', './gradlew', *tasks, *flags], dest / 'gradle.txt')
        report['unitarias'] = unit_results(dest)
        totals = {key: sum(v[key] for v in report['unitarias'].values()) for key in ('tests', 'failures', 'errors', 'skipped')}
        report['total'] = totals
        expected = {'datos': 90, 'utilidades': 17, 'ui': 38}
        if any(report['unitarias'][m]['tests'] != n for m,n in expected.items()) or any(totals[k] for k in ('failures', 'errors', 'skipped')):
            raise RuntimeError(f'Resultados no esperados: {totals}')
        if not args.rapido:
            report['lint'] = lint_results(dest)
            if len(report['lint']) != 4 or any(v.get('errors') != 0 for v in report['lint'].values()):
                raise RuntimeError('Se encontraron errores de Lint.')
            adb = find_adb()
            report['instrumentadas'] = []
            for serial in devices(adb, args.dispositivo):
                report['instrumentadas'].extend(instrument(adb, serial, dest))
            report['ejecuciones_instrumentadas_exitosas'] = sum(x['exitosas'] for x in report['instrumentadas'])
        report['estado'] = 'OK'
        if not args.rapido:
            report['huella_fuentes']=huella_fuentes()
            report['apk_sha256']=sha256_archivo(ROOT/'app/build/outputs/apk/debug/app-debug.apk')
        print('Validación aprobada:', totals, '\nReportes:', dest)
    except KeyboardInterrupt:
        report.update(estado='INTERRUMPIDO', motivo='Cancelado por el usuario')
        raise SystemExit(130)
    except Exception as e:
        report['estado'] = 'ERROR'
        report['motivo'] = str(e)
        print(f'ERROR: {e}')
        raise SystemExit(1)
    finally:
        (dest / 'resultado.json').write_text(json.dumps(report, indent=2, ensure_ascii=False) + '\n', encoding='utf-8')

if __name__ == '__main__':
    main()
