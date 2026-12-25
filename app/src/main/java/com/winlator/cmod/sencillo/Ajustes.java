package com.winlator.cmod.sencillo;

import android.text.TextUtils;

import com.winlator.cmod.container.Shortcut;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Junta el modo elegido con la configuración que toca probar y lo guarda en el juego. */
public final class Ajustes {
    private static final String INTENTO = "intentoSencillo";
    private static final String PUESTOS = "ajustesSencillos";
    private static final String FUNCIONA = "funcionaSencillo";
    private static final String REPETIDO = "repetidoSencillo";
    private static final String ARGUMENTOS = "argumentosSencillo";
    private static final String DXVK = "dxvkSencillo";
    private static final String BUSQUEDA = "opcionesSencillo";
    private static final String RESULTADOS = "resultadosSencillo";
    private static final String HECHAS = "hechasSencillo";

    private Ajustes() {}

    /** 0 es la recomendada. */
    public static int intento(Shortcut juego) {
        try { return Math.max(0, Integer.parseInt(juego.getExtra(INTENTO, "0"))); }
        catch (NumberFormatException error) { return 0; }
    }

    public static boolean funciona(Shortcut juego) { return "1".equals(juego.getExtra(FUNCIONA)); }

    public static void marcarQueFunciona(Shortcut juego, boolean si) {
        juego.putExtra(FUNCIONA, si ? "1" : null);
        juego.saveData();
    }

    /** Una sola vez por configuración: true si toca repetir la misma en vez de pasar a otra. */
    public static boolean repetir(Shortcut juego) {
        if ("1".equals(juego.getExtra(REPETIDO))) return false;
        juego.putExtra(REPETIDO, "1");
        return juego.saveData();
    }

    /** "es_.UTF-8" no existe: sin país, los programas pierden acentos y formatos. */
    public static String region(String idioma) {
        if (idioma == null || !idioma.matches("[a-z]{2,3}_\\..*")) return idioma;
        String lengua = idioma.substring(0, idioma.indexOf('_'));
        String pais = lengua.equals("en") ? "US" : lengua.equals("pt") ? "BR" : lengua.equals("zh") ? "CN" : lengua.toUpperCase(java.util.Locale.ROOT);
        return lengua + "_" + pais + idioma.substring(idioma.indexOf('.'));
    }

    /**
     * Una versión nueva puede arreglar lo que fallaba: los juegos que quedaron en
     * otra configuración sin que nadie confirmara que servía vuelven a la recomendada.
     */
    static void alActualizar(android.content.Context app, List<Shortcut> juegos) {
        android.content.SharedPreferences datos = app.getSharedPreferences("mis_juegos_version", android.content.Context.MODE_PRIVATE);
        if (datos.getInt("version", 0) == com.winlator.cmod.BuildConfig.VERSION_CODE) return;
        for (Shortcut juego : juegos) if (!juego.getExtra("modoSencillo").isEmpty() && !funciona(juego)) aplicar(juego, Modo.de(juego), 0);
        datos.edit().putInt("version", com.winlator.cmod.BuildConfig.VERSION_CODE).apply();
    }

    static Reparto.Forma reparto(Shortcut juego) {
        String guardada = juego.getExtra("nucleosSencillo");
        for (Reparto.Forma forma : Reparto.Forma.values()) if (forma.name().equals(guardada)) return forma;
        return Reparto.Forma.NORMAL;
    }

    static boolean buscaFps(Shortcut juego) { return "1".equals(juego.getExtra("buscarSencillo")); }

    static boolean pedirBusqueda(Shortcut juego) {
        juego.putExtra("buscarSencillo", "1");
        return juego.saveData();
    }

    // ---- Comparar jugando: una opción por partida ----

    private static boolean esSuyo(Shortcut juego, String clave) {
        return !juego.getExtra(clave).isEmpty() && !("," + juego.getExtra(PUESTOS) + ",").contains("," + clave + ",");
    }

    /** Qué opción toca probar, o -1 si no se está buscando. */
    static int opcion(Shortcut juego) {
        String guardado = juego.getExtra(BUSQUEDA);
        return guardado.isEmpty() ? -1 : Opciones.leer(guardado.substring(1)).size();
    }

    static Opciones.Tanda tanda(Shortcut juego) { return Opciones.Tanda.de(juego.getExtra(BUSQUEDA)); }

    /**
     * Qué toca comparar: primero lo general, luego lo propio de Unity y al final los
     * núcleos (null). Lo que la persona escribió a mano no se toca. Lee el .exe.
     */
    static Opciones.Tanda siguienteTanda(Shortcut juego) {
        if (opcion(juego) >= 0) return tanda(juego);
        File exe = juego.resolveExecutableFile();
        if (exe == null) return null;
        Motor motor = Motor.de(exe);
        String hechas = juego.getExtra(HECHAS);
        if (!hechas.contains("P") && Opciones.usaDirectX(motor) && !esSuyo(juego, "dxwrapperConfig")) return Opciones.Tanda.PIEZAS;
        if (!hechas.contains("U") && motor.tipo == Motor.Tipo.UNITY && !esSuyo(juego, "execArgs")) return Opciones.Tanda.UNITY;
        return null;
    }

    static boolean pedirTanda(Shortcut juego, Opciones.Tanda tanda) {
        if (tanda == null) return pedirBusqueda(juego);
        if (opcion(juego) >= 0) return true;
        juego.putExtra(BUSQUEDA, tanda.letra);
        juego.putExtra("buscarSencillo", null);
        return elegir(juego, tanda, 0);
    }

    private static boolean elegir(Shortcut juego, Opciones.Tanda tanda, int opcion) {
        juego.putExtra(tanda == Opciones.Tanda.PIEZAS ? DXVK : ARGUMENTOS, opcion == 0 ? null : tanda.opciones()[opcion]);
        return aplicar(juego, Modo.de(juego), intento(juego));
    }

    /** Apunta la partida y prepara la siguiente. Devuelve "SIGUE:n", "FALTA" o "OPCION:n". */
    static String guardarOpcion(Shortcut juego, double fps, boolean noSirvio) {
        if (fps <= 0 && !noSirvio) return "FALTA";
        Opciones.Tanda tanda = tanda(juego);
        String lista = juego.getExtra(BUSQUEDA) + String.format(java.util.Locale.US, "%.1f;", noSirvio ? 0 : fps);
        List<Double> resultados = Opciones.leer(lista.substring(1));
        if (resultados.size() < tanda.opciones().length) {
            juego.putExtra(BUSQUEDA, lista);
            elegir(juego, tanda, resultados.size());
            return "SIGUE:" + resultados.size();
        }
        int mejor = Opciones.mejor(resultados);
        juego.putExtra(BUSQUEDA, null);
        juego.putExtra(RESULTADOS, lista);
        juego.putExtra(HECHAS, juego.getExtra(HECHAS) + tanda.letra);
        elegir(juego, tanda, mejor);
        return "OPCION:" + mejor;
    }

    /** FPS de antes y de la mejor opción en la última tanda terminada. */
    static int[] antesYDespues(Shortcut juego) {
        String guardado = juego.getExtra(RESULTADOS);
        List<Double> lista = guardado.isEmpty() ? new ArrayList<>() : Opciones.leer(guardado.substring(1));
        if (lista.isEmpty()) return new int[]{0, 0};
        return new int[]{(int) Math.round(lista.get(0)), (int) Math.round(lista.get(Opciones.mejor(lista)))};
    }

    /** Iba más rápido pero se veía mal: vuelve a lo de antes. */
    static boolean descartar(Shortcut juego) { return elegir(juego, Opciones.Tanda.de(juego.getExtra(RESULTADOS)), 0); }

    /** Si la partida fue muy corta se deja pedida para la próxima. */
    static String guardarBusqueda(Shortcut juego, Reparto pruebas) {
        if (!pruebas.alcanza()) return "FALTA";
        Reparto.Forma mejor = pruebas.ganadora();
        juego.putExtra("nucleosSencillo", mejor == Reparto.Forma.NORMAL ? null : mejor.name());
        juego.putExtra("buscarSencillo", null);
        // Ya se comparó todo: la próxima búsqueda empieza de nuevo.
        juego.putExtra(HECHAS, null);
        juego.saveData();
        return mejor.name();
    }

    /** Lee el .exe: no llamar desde el hilo de la pantalla. */
    public static List<Map<String, String>> plan(Shortcut juego) {
        File exe = juego.resolveExecutableFile();
        Motor motor = Motor.de(exe != null ? exe : new File("/no-existe.exe"));
        return Plan.para(motor, juego.container.getDXWrapperConfig());
    }

    public static boolean aplicar(Shortcut juego, Modo modo, int intento) {
        List<Map<String, String>> plan = plan(juego);
        int cual = intento >= 0 && intento < plan.size() ? intento : 0;
        // Se quita solo lo que puso esta clase la vez anterior: lo demás es de la persona.
        for (String clave : juego.getExtra(PUESTOS).split(",")) if (!clave.isEmpty()) juego.putExtra(clave, null);
        modo.poner(juego);
        List<String> puestos = new ArrayList<>();
        for (Map.Entry<String, String> ajuste : plan.get(cual).entrySet()) {
            String clave = ajuste.getKey();
            if (cual == 0 && !juego.getExtra(clave).isEmpty()) continue;
            juego.putExtra(clave, ajuste.getValue());
            if (!clave.equals("fexcorePreset")) puestos.add(clave);
        }
        String pieza = juego.getExtra(DXVK);
        if (!pieza.isEmpty() && juego.getExtra("dxwrapperConfig").isEmpty()) {
            juego.putExtra("dxwrapperConfig", Plan.conVersion(juego.container.getDXWrapperConfig(), pieza));
            puestos.add("dxwrapperConfig");
        }
        String extra = juego.getExtra(ARGUMENTOS);
        if (!extra.isEmpty() && (juego.getExtra("execArgs").isEmpty() || puestos.contains("execArgs"))) {
            juego.putExtra("execArgs", (juego.getExtra("execArgs") + " " + extra).trim());
            if (!puestos.contains("execArgs")) puestos.add("execArgs");
        }
        juego.putExtra(PUESTOS, puestos.isEmpty() ? null : TextUtils.join(",", puestos));
        if (cual != intento(juego)) juego.putExtra(FUNCIONA, null);
        juego.putExtra(REPETIDO, null);
        juego.putExtra(INTENTO, cual == 0 ? null : String.valueOf(cual));
        return juego.saveData();
    }
}
