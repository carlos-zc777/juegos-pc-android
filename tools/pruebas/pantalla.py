"""Prueba de la pantalla sencilla en un emulador: abre la app, espera la
instalación, agrega un juego inventado y revisa que quede en la lista."""
import os, re, subprocess, sys, time, xml.etree.ElementTree as ET

APP = "app.juegospc"
SALIDA = "capturas"
os.makedirs(SALIDA, exist_ok=True)

def adb(*args, bien=True, bytes_=False):
    r = subprocess.run(["adb", *args], capture_output=True, timeout=300)
    if bien and r.returncode: print("adb", args, r.stderr.decode()[-300:])
    return r.stdout if bytes_ else r.stdout.decode(errors="replace")

def foto(nombre):
    open(f"{SALIDA}/{nombre}.png", "wb").write(adb("exec-out", "screencap", "-p", bytes_=True))
    print("captura", nombre, flush=True)

def _nodos():
    adb("shell", "uiautomator dump /sdcard/v.xml", bien=False)
    try: return list(ET.fromstring(adb("exec-out", "cat", "/sdcard/v.xml")).iter("node"))
    except ET.ParseError: return []

def nodos():
    """Como _nodos, pero cierra antes los avisos de otras apps del simulador."""
    n = _nodos()
    for _ in range(3):
        t = [x.get("text", "") for x in n]
        ajeno = [x for x in t if re.search(r"isn.t responding", x) and not re.search("Juegos PC", x)]
        espera = [x for x in n if x.get("text") == "Wait"]
        if not ajeno or not espera: break
        print("aviso ajeno:", ajeno[0], flush=True)
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", espera[0].get("bounds")))
        adb("shell", f"input tap {(x1+x2)//2} {(y1+y2)//2}"); time.sleep(3); n = _nodos()
    return n

def tocar(patron, espera=30, exigir=True):
    fin = time.time() + espera
    while time.time() < fin:
        for n in nodos():
            if re.fullmatch(patron, n.get("text", "") or n.get("content-desc", ""), re.I):
                x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
                adb("shell", f"input tap {(x1+x2)//2} {(y1+y2)//2}")
                print("toqué", patron, flush=True); time.sleep(2); return True
        time.sleep(1)
    if exigir:
        foto("fallo"); print("textos:", [n.get("text") for n in nodos() if n.get("text")]); salir(f"no apareció {patron}")
    return False

def salir(motivo):
    open(f"{SALIDA}/registro.txt", "w").write(adb("logcat", "-d", "-t", "4000"))
    print("FALLO:", motivo); sys.exit(1)

def viva(donde):
    if not adb("shell", "pidof", APP, bien=False).strip(): foto("cerrada"); salir("la app se cerró: " + donde)

print("procesadores:", adb("shell", "getprop ro.product.cpu.abilist").strip())
r = subprocess.run(["adb", "install", "-g", "--abi", "arm64-v8a", "JuegosPC.apk"], capture_output=True, text=True)
print("instalar:", r.stdout.strip(), r.stderr.strip()[-200:], flush=True)
if r.returncode: foto("sin-instalar"); salir("no se instaló")
adb("shell", "appops set app.juegospc MANAGE_EXTERNAL_STORAGE allow")
adb("shell", "mkdir -p /sdcard/Download/Muck/Muck_Data")
adb("shell", "head -c 650000 /dev/zero > /sdcard/Download/Muck/Muck.exe; head -c 1100000 /dev/zero > /sdcard/Download/Muck/UnityCrashHandler64.exe")
adb("logcat", "-c")
adb("shell", "monkey -p app.juegospc -c android.intent.category.LAUNCHER 1")
time.sleep(12); foto("1-abre"); viva("al abrir")

ini = time.time()
while time.time() - ini < 900:
    viva("instalando")
    listo = adb("shell", f"run-as {APP} ls files/imagefs 2>/dev/null", bien=False)
    if any(re.fullmatch("Add game|Agregar juego", n.get("text", "")) for n in nodos()): break
    time.sleep(8)
else: foto("fallo"); salir("la instalación no terminó")
print("instalación:", round(time.time() - ini), "s"); time.sleep(5); foto("2-lista-vacia")

import zipfile
with zipfile.ZipFile("Prueba.zip", "w", zipfile.ZIP_DEFLATED) as z:
    z.writestr("Aventura/Aventura.exe", bytes(700000)); z.writestr("Aventura/data.win", b"x" * 5000)
adb("push", "Prueba.zip", "/sdcard/Download/Prueba.zip")
tocar("Add game|Agregar juego"); foto("3a-origen"); tocar("In a folder|En una carpeta"); time.sleep(3); foto("3-selector")
tocar("Muck"); foto("4-carpeta")
tocar("Use this folder|Usar esta carpeta"); tocar("Allow|Permitir", 10, False)
time.sleep(4); foto("5-preparando")
ini = time.time()
while time.time() - ini < 300:
    viva("agregando")
    textos = [n.get("text") for n in nodos()]
    if "Muck" in textos and any(re.fullmatch("Play|Jugar", t or "") for t in textos): break
    time.sleep(4)
else: foto("fallo"); print(textos); salir("el juego no quedó en la lista")
print("agregado en", round(time.time() - ini), "s"); foto("6-agregado")
tocar("Muck"); foto("7-opciones"); tocar("(Mode|Modo): .*"); foto("8-modos")
tocar("(Performance|Rendimiento)[\\s\\S]*"); time.sleep(3); foto("9-modo-cambiado")
if not any(re.fullmatch("(Mode: Performance|Modo: Rendimiento)", n.get("text", "")) for n in nodos()): salir("el modo no cambió")
adb("shell", f"am force-stop {APP}"); adb("shell", f"monkey -p {APP} -c android.intent.category.LAUNCHER 1")
time.sleep(12); foto("10-reabierta"); viva("al reabrir")
if "Muck" not in [n.get("text") for n in nodos()]: salir("el juego no se guardó")
def textos(): return [n.get("text") or "" for n in nodos()]
def hay(patron): return any(re.fullmatch(patron, t) for t in textos())

# Controles y configuración
tocar("Muck"); tocar("(Controls|Controles): .*"); foto("11-controles")
tocar("On-screen gamepad|Mando en pantalla"); time.sleep(2)
tocar("Muck")
if not hay("(Controls: On-screen gamepad|Controles: Mando en pantalla)"): foto("fallo"); salir("los controles no cambiaron")
tocar("(Setup|Configuración): .*"); foto("12-configuracion"); tocar("(Alternative|Alternativa) 2"); time.sleep(2)
if not hay("(Mode: Performance|Modo: Rendimiento)"): foto("fallo"); salir("cambiar la configuración perdió el modo")
tocar("Muck")
if not hay("(Setup: Alternative|Configuración: Alternativa) 2"): foto("fallo"); salir("la configuración no cambió")
tocar("(Setup|Configuración): .*"); tocar("Recommended|Recomendada"); time.sleep(2)

tocar("Muck"); tocar("Find more FPS|Buscar más FPS"); foto("12b-buscar-fps"); tocar("Cancel|Cancelar"); time.sleep(1)

# Desde un zip
tocar("Add game|Agregar juego"); tocar("In a .zip file|En un archivo .zip"); time.sleep(3); foto("13-elegir-zip")
for vez in range(5):
    # El selector de Android 11 no hace caso de un toque instantáneo: se prueba uno más largo y en la imagen.
    z = [n for n in nodos() if n.get("text") == "Prueba.zip"]
    if z:
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", z[0].get("bounds")))
        x, y = (x1 + x2) // 2, (y1 + y2) // 2 - (280 if vez % 2 else 0)
        adb("shell", f"input tap {x} {y}" if vez == 0 else f"input swipe {x} {y} {x+2} {y+2} 90"); print("toque", vez, x, y, flush=True)
    time.sleep(8)
    if "Aventura" in textos(): break
foto("14-desde-zip")
if "Aventura" not in textos(): salir("el juego del zip no quedó en la lista")
if "Aventura.exe" not in adb("shell", "ls '/sdcard/Download/Juegos PC/Prueba/Aventura'"): salir("el zip no se descomprimió")
tocar("Aventura"); time.sleep(1)
if not hay("(Controls: Arrows and keys|Controles: Flechas y teclas)"): foto("fallo"); salir("no reconoció con qué está hecho")
adb("shell", "input keyevent 4"); time.sleep(1)

# Jugar: el .exe es falso, así que debe volver y probar otra configuración sola.
def jugar_falso():
    ini = time.time(); n = 0; vistas = set()
    b = [x for x in nodos() if re.fullmatch("Play|Jugar", x.get("text", ""))]
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", b[0].get("bounds")))
    adb("shell", f"input tap {(x1+x2)//2} {(y1+y2)//2}")
    while time.time() - ini < 560:
        time.sleep(4); viva("jugando"); t = " | ".join(x for x in textos() if x)
        clave = re.sub(r"\d+", "#", t)
        if clave not in vistas and n < 25: vistas.add(clave); n += 1; foto(f"15-jugar-{n:02d}"); print(round(time.time() - ini), "s:", t[:300], flush=True)
        if re.search("none opened|ninguna abrió", t): return "probó todas"
        for boton in ("OK", "Got it"):
            if boton in t.split(" | "): tocar(boton, 3, False)
    return "se acabó el tiempo"
print("JUGAR:", jugar_falso())
for boton in ("OK", "Got it"):
    if boton in textos(): tocar(boton, 3, False)

# Comparar el traductor de DirectX: aquí ningún juego abre, pero debe instalar el nuevo, descartarlo y volver.
def comparar():
    tocar("Muck"); tocar("Find more FPS|Buscar más FPS"); time.sleep(2); foto("16-comparar")
    if not any("newer graphics translator" in t or "traductor de gráficos más nuevo" in t for t in textos()): return "no ofreció comparar el traductor"
    tocar("Play|Jugar"); ini = time.time(); n = 0; vistas = set()
    while time.time() - ini < 420:
        time.sleep(4); viva("comparando"); t = " | ".join(x for x in textos() if x)
        clave = re.sub(r"\d+", "#", t)
        if clave not in vistas and n < 15: vistas.add(clave); n += 1; foto(f"17-comparar-{n:02d}"); print(round(time.time() - ini), "s:", t[:300], flush=True)
        if re.search("nothing clearly beats|nada mejora con claridad", t): return "terminó"
        if re.search("Go on with the next one|Vamos con la siguiente", t): tocar("Continue|Seguir", 5, False)
        for boton in ("OK", "Got it"):
            if boton in t.split(" | "): tocar(boton, 3, False)
    return "se acabó el tiempo"
print("COMPARAR:", comparar())
puestos = adb("logcat", "-d", "-s", "DXWrapperExtraction", bien=False); print("INSTALADOS:", re.findall(r"Installed (\S+)", puestos or ""))
os.makedirs(f"{SALIDA}/informes", exist_ok=True)
print(adb("shell", "ls -l '/sdcard/Download/Juegos PC/informes'", bien=False))
adb("pull", "/sdcard/Download/Juegos PC/informes", SALIDA, bien=False)
open(f"{SALIDA}/registro.txt", "w").write(adb("logcat", "-d", "-t", "15000"))
print("TODO BIEN")
