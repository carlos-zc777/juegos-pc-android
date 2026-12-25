# Cambios respecto a WinXclipse

Base: WinXclipse 0.9.6, commit `cb50f19e7a83867a6678de96fa36c831d76c6045` (2026-11-04).

## 2026-12-25
- Importado el código sin modificar.
- `imagefs.tzst` y `proton-9.0-arm64ec.tzst` ya no se guardan con Git LFS: la compilación los toma del APK oficial de WinXclipse 0.9.6 y comprueba su SHA-256 (`componentes.sha256`).
- El README original pasó a `README-WinXclipse.md`.
- Una sola edición con identidad propia (`app.juegospc`); se quitaron las que usan el nombre de paquete de otras apps.
- Nombre provisional "Juegos PC", versión 0.1 y compilación en GitHub Actions.
- Pantalla principal nueva, "Mis juegos": agregar un juego eligiendo su carpeta, contenedor creado solo y tres modos (Ahorro, Equilibrado y Rendimiento). Código en `com/winlator/cmod/sencillo`. Las pantallas originales siguen en el menú.
- Versión 0.2. Si un juego se cierra enseguida, "Mis juegos" prueba sola otra configuración (hasta cuatro) y recuerda la que funciona; se eligen según con qué está hecho el juego (Unity, Unreal, Godot, Ren'Py, RPG Maker, GameMaker, Source).
- Controles en pantalla elegidos según el juego, con las distribuciones que ya traía WinXclipse.
- Agregar un juego desde un .zip.
- FPS de media de la última partida e informe local en `Descargas/Juegos PC/informes`.
- Desactivada la publicación de configuraciones en el servidor de la comunidad de WinXclipse. El catálogo se puede seguir leyendo.
- Ícono provisional propio.
- Versión 0.3. Corregido un fallo que venía de la base: los juegos con nombre de programa largo (16 letras o más) no se reconocían entre los procesos y la sesión se cerraba a los 2 minutos aunque estuvieran corriendo. Tampoco se pausaban ni se cerraban con los demás.
- Los procesos de Windows que ignoran la orden de cerrar ya no se acumulan entre partidas.
- Idioma del sistema sin país ("es_.UTF-8") corregido al abrir un juego.
- El informe incluye el diario propio de los juegos de Unity.
- Versión 0.4. El informe anota cada 5 segundos FPS, uso de gráficos y procesador, temperatura y los hilos que más trabajan, y se guarda uno por partida (los 12 últimos de cada juego). Todo se queda en el teléfono.
- Versión 0.5. "Buscar más FPS": durante una partida se turna tres repartos del juego entre los núcleos del procesador, compara los FPS y guarda el mejor para ese juego. Si ninguno mejora de verdad, no cambia nada.
- Las sesiones que mueren al arrancar se cierran solas. WineD3D ya no está entre las configuraciones que se prueban: con el compositor Vulkan no muestra imagen.
- Versión 0.6. En juegos de Unity, "Buscar más FPS" compara opciones de arranque del propio motor (una por partida corta) y guarda la más rápida para ese juego.
- Versión 0.7. Añadido DXVK 2.6.2 (gplasync, ARM64EC), tomado sin modificar de `Dxvk-2.6.2-arm64ec-gplasync.wcp` del catálogo de WinXclipse (SHA-256 `a1717c927765564820d1ecf9d2a222f8ba83aae011b02603b0a4670a7bbc97ac`) y vuelto a comprimir. DXVK es de Philip Rebohle y colaboradores (licencia zlib); parche gplasync de Ph42oN. El 1.10.3 que se usa por defecto parece compilado sin optimizar.
- "Buscar más FPS" empieza ahora por lo general: compara los dos DXVK en cualquier juego de DirectX 8 a 11. Después, lo propio de Unity y los núcleos. Si algo va más rápido pregunta si se veía bien antes de guardarlo.
- Al pasar a DXVK 2.x se reponen `d3d10.dll` y `d3d10_1.dll` de Wine, que esa versión ya no trae.
