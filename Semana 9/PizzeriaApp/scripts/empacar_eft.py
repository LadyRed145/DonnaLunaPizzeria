#!/usr/bin/env python3
"""Entrega EFT: fuentes reproducibles y APK comprobado. No publica ni elimina archivos."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import zipfile
from datetime import datetime
import validar_semana9 as val

ROOT=Path(__file__).resolve().parents[1]
SECRET_NAMES={"local.properties","secrets.properties","google-services.json",".env","credentials.json","service-account.json"}
SECRET_EXT={".jks",".keystore",".pem",".p12",".key",".db",".sqlite",".sqlite3"}
APK=ROOT/"app/build/outputs/apk/debug/app-debug.apk"

def seguro(p):
    return p.is_file() and not p.is_symlink() and p.name not in SECRET_NAMES and p.suffix.lower() not in SECRET_EXT and not p.name.startswith(".env")

def sha(p):
    h=hashlib.sha256()
    with p.open("rb") as f:
        for b in iter(lambda:f.read(1024*1024),b""): h.update(b)
    return h.hexdigest()

def main():
    ap=argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--salida", type=Path, default=ROOT.parent/"DonnaLunaPizzeria_Entrega_EFT.zip")
    ap.add_argument("--solo-simular",action="store_true")
    ap.add_argument("--sin-capturas",action="store_true",help="El automatizador añadirá sólo el lote actual.")
    args=ap.parse_args()
    archivo=args.salida.expanduser().resolve()
    if archivo.exists(): raise SystemExit("DETENIDO: el archivo de entrega ya existe; elige otra ruta con --salida.")
    if not APK.is_file(): raise SystemExit("DETENIDO: falta APK debug.")
    informes=sorted((ROOT/"evidencias/semana9/reportes").glob("*/resultado.json"),reverse=True)
    informe=None
    for p in informes:
        try: r=json.loads(p.read_text())
        except Exception: continue
        if r.get("estado")!="OK" or r.get("huella_fuentes")!=val.huella_fuentes() or r.get("apk_sha256")!=sha(APK):continue
        if r.get("total")!={"tests":145,"failures":0,"errors":0,"skipped":0}:continue
        if {x["tema"] for x in r.get("instrumentadas",[]) if x.get("exitosas")==60}!={"claro","oscuro"}:continue
        if len(r.get("lint",{}))!=4 or any(x.get("errors")!=0 for x in r["lint"].values()):continue
        informe=p; break
    if not informe:
        raise SystemExit("DETENIDO: falta matriz final válida (145 unitarias, 60 por tema, 0 errores Lint) correspondiente a las fuentes y APK actuales.")
    fuentes=val.archivos_fuentes()
    entradas={p:"PizzeriaApp/"+p.relative_to(ROOT).as_posix() for p in fuentes}
    for p in sorted(informe.parent.rglob("*")):
        if seguro(p):
            entradas[p]="PizzeriaApp/evidencias/semana9/reportes/final/"+p.relative_to(informe.parent).as_posix()
    # Adjuntar únicamente la medición final correspondiente a las mismas fuentes y APK.
    for p in informes:
        try: perf=json.loads(p.read_text())
        except Exception: continue
        if (perf.get("estado")=="OK" and perf.get("modo")=="perfil" and perf.get("etiqueta")=="despues"
            and perf.get("huella_fuentes")==val.huella_fuentes() and perf.get("apk_sha256")==sha(APK)):
            for f in sorted(p.parent.glob("*")):
                if seguro(f) and f.name in {"resultado.json","despues-arranque.txt","despues-gfxinfo.txt"}:
                    entradas[f]="PizzeriaApp/evidencias/semana9/rendimiento/"+f.name
            break
    # Evidencia adicional de conexión auténtica; no obliga a incluir una cuenta o contraseña.
    for p in informes:
        try: extra=json.loads(p.read_text())
        except Exception: continue
        if (extra.get("estado")=="OK" and extra.get("modo")=="realtime-autorizado" and extra.get("exitosas")==1
            and extra.get("huella_fuentes")==val.huella_fuentes() and extra.get("apk_sha256")==sha(APK)):
            for f in sorted(p.parent.glob("*")):
                if seguro(f) and f.name in {"resultado.json","realtime-autorizado.txt"}:
                    entradas[f]="PizzeriaApp/evidencias/semana9/realtime/"+f.name
            break
    # Sólo capturas que Natalia haya decidido conservar en la carpeta controlada; jamás capturar OTP.
    capturas=ROOT/"evidencias/semana9/capturas"
    if capturas.is_dir() and not args.sin_capturas:
        for p in sorted(capturas.rglob("*")):
            if seguro(p) and p.suffix.lower() in (".png",".jpg",".jpeg",".webp"):
                entradas[p]="PizzeriaApp/evidencias/semana9/capturas/"+p.relative_to(capturas).as_posix()
    entradas[APK]="DonnaLunaPizzeria.apk"
    # Los nombres de fuentes deben permanecer bajo la raíz; no seguir enlaces simbólicos.
    if any(not seguro(p) or ROOT not in p.resolve().parents for p in entradas):
        raise SystemExit("DETENIDO: archivo inesperado/fuera del proyecto.")
    for p in fuentes:
        if p.suffix.lower() in (".kt",".kts",".properties",".toml",".sql",".py",".json",".xml",".md",".txt"):
            txt=p.read_text(errors="replace")
            if re.search(r"sb_secret_[A-Za-z0-9_-]{12,}",txt) or ("-----BEGIN "+"PRIVATE KEY-----") in txt:
                raise SystemExit("DETENIDO: posible secreto en "+str(p.relative_to(ROOT)))
    print("Fuentes:",len(fuentes),"| Evidencias:",len(entradas)-len(fuentes)-1,"| APK:",APK.stat().st_size,"bytes")
    print("Informe validado:",informe.parent.name,"| SHA256 APK:",sha(APK))
    print("Salida:",archivo)
    if args.solo_simular:return
    if not archivo.parent.is_dir():raise SystemExit("DETENIDO: la carpeta de salida no existe.")
    # Modo exclusivo: no sobrescribir entrega existente.
    creado=False
    try:
        with zipfile.ZipFile(archivo,"x",compression=zipfile.ZIP_DEFLATED,compresslevel=6) as z:
            creado=True
            for p,n in sorted(entradas.items(),key=lambda x:x[1]):z.write(p,n)
            z.writestr("SHA256_APK.txt",sha(APK)+"  DonnaLunaPizzeria.apk\n")
        with zipfile.ZipFile(archivo) as z:
            if z.testzip() is not None:raise ValueError("ZIP dañado.")
            assert {"PizzeriaApp/settings.gradle.kts","PizzeriaApp/gradlew","PizzeriaApp/gradle/wrapper/gradle-wrapper.jar","DonnaLunaPizzeria.apk"}.issubset(z.namelist())
    except Exception:
        if creado and archivo.exists():archivo.unlink()
        raise
    print("ENTREGA EFT LISTA:",archivo,"| Bytes:",archivo.stat().st_size)
    print("El vídeo Kaltura de 5–10 minutos se entrega según la indicación del aula. No se incluye material privado.")

if __name__=="__main__":main()
