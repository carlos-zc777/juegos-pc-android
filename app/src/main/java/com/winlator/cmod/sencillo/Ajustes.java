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

    // ---- Opciones de arranque (Unity): una por partida ----

    /** Qué opción toca probar, o -1 si no se está buscando. */
    static int opcion(Shortcut juego) {
        return juego.getExtra("opcionesSencillo").isEmpty() ? -1 : Opciones.leer(juego.getExtra("opcionesSencillo").substring(1)).size();
    }

    /** Si la persona escribió sus propios argumentos no se tocan: se comparan solo los núcleos. */
    static boolean pedirOpciones(Shortcut juego) {
        String propios = juego.getExtra("execArgs");
        boolean suyos = !propios.isEmpty() && !("," + juego.getExtra(PUESTOS) + ",").contains(",execArgs,");
        File exe = juego.resolveExecutableFile();
        if (suyos || exe == null || Motor.de(exe).tipo != Motor.Tipo.UNITY) return false;
        juego.putExtra("opcionesSencillo", ">");
        juego.putExtra(ARGUMENTOS, null);
        return aplicar(juego, Modo.de(juego), intento(juego));
    }

    /** Apunta la partida y prepara la siguiente. Devuelve "SIGUE:n", "FALTA" o "OPCION:n". */
    static String guardarOpcion(Shortcut juego, double fps, boolean noAbrio) {
        if (fps <= 0 && !noAbrio) return "FALTA";
        String lista = juego.getExtra("opcionesSencillo") + String.format(java.util.Locale.US, "%.1f;", fps);
        List<Double> resultados = Opciones.leer(lista.substring(1));
        if (resultados.size() < Opciones.UNITY.length) {
            juego.putExtra("opcionesSencillo", lista);
            juego.putExtra(ARGUMENTOS, Opciones.UNITY[resultados.size()]);
            aplicar(juego, Modo.de(juego), intento(juego));
            return "SIGUE:" + resultados.size();
        }
        int mejor = Opciones.mejor(resultados);
        juego.putExtra("opcionesSencillo", null);
        juego.putExtra("resultadosSencillo", lista);
        juego.putExtra(ARGUMENTOS, mejor == 0 ? null : Opciones.UNITY[mejor]);
        aplicar(juego, Modo.de(juego), intento(juego));
        return "OPCION:" + mejor;
    }

    /** Si la partida fue muy corta se deja pedida para la próxima. */
    static String guardarBusqueda(Shortcut juego, Reparto pruebas) {
        if (!pruebas.alcanza()) return "FALTA";
        Reparto.Forma mejor = pruebas.ganadora();
        juego.putExtra("nucleosSencillo", mejor == Reparto.Forma.NORMAL ? null : mejor.name());
        juego.putExtra("buscarSencillo", null);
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
