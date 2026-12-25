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

tocar("Add game|Agregar juego"); time.sleep(3); foto("3-selector")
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
open(f"{SALIDA}/registro.txt", "w").write(adb("logcat", "-d", "-t", "4000"))
print("TODO BIEN")
