# Cambios respecto a WinXclipse

Base: WinXclipse 0.9.6, commit `cb50f19e7a83867a6678de96fa36c831d76c6045` (2026-11-04).

## 2026-12-25
- Importado el código sin modificar.
- `imagefs.tzst` y `proton-9.0-arm64ec.tzst` ya no se guardan con Git LFS: la compilación los toma del APK oficial de WinXclipse 0.9.6 y comprueba su SHA-256 (`componentes.sha256`).
- El README original pasó a `README-WinXclipse.md`.
- Una sola edición con identidad propia (`app.juegospc`); se quitaron las que usan el nombre de paquete de otras apps.
- Nombre provisional "Juegos PC", versión 0.1 y compilación en GitHub Actions.
- Pantalla principal nueva, "Mis juegos": agregar un juego eligiendo su carpeta, contenedor creado solo y tres modos (Ahorro, Equilibrado y Rendimiento). Código en `com/winlator/cmod/sencillo`. Las pantallas originales siguen en el menú.
