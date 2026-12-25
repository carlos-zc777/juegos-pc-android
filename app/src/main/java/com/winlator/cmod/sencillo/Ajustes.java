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
        juego.putExtra(PUESTOS, puestos.isEmpty() ? null : TextUtils.join(",", puestos));
        if (cual != intento(juego)) juego.putExtra(FUNCIONA, null);
        juego.putExtra(REPETIDO, null);
        juego.putExtra(INTENTO, cual == 0 ? null : String.valueOf(cual));
        return juego.saveData();
    }
}
