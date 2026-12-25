package com.winlator.cmod.sencillo;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Las configuraciones que se prueban con un juego, de la recomendada a la más
 * cuidadosa. Cada una son ajustes por juego que el motor ya sabe leer.
 * No usa Android, así que se puede probar en cualquier lado.
 */
public final class Plan {
    /** Bibliotecas de Windows originales en vez de las de Wine. */
    static final String COMPONENTES = "direct3d=1,directsound=1,directmusic=1,directshow=1,directplay=1,xaudio=1,vcrun2010=1,opengl=0";
    static final String OTRO_DXVK = "async-1.10.3";

    private Plan() {}

    /** @param dxvk la configuración de DXVK que tiene el contenedor, para cambiarle solo la versión. */
    public static List<Map<String, String>> para(Motor motor, String dxvk) {
        boolean godot = motor.tipo == Motor.Tipo.GODOT3 || motor.tipo == Motor.Tipo.GODOT4;
        boolean ddraw = motor.usa("ddraw");
        List<Map<String, String>> lista = new ArrayList<>();

        Map<String, String> base = new LinkedHashMap<>();
        // Unreal elige DirectX 12 si puede; por DirectX 11 pasa por DXVK.
        if (motor.tipo == Motor.Tipo.UNREAL) base.put("execArgs", "-dx11");
        lista.add(base);

        Map<String, String> compatible = new LinkedHashMap<>(base);
        compatible.put("fexcorePreset", "COMPATIBILITY");
        compatible.put("wincomponents", COMPONENTES);
        if (ddraw) compatible.put("ddrawrapper", "cnc-ddraw");
        if (motor.tipo == Motor.Tipo.UNITY) compatible.put("execArgs", "-force-d3d11");
        if (motor.tipo == Motor.Tipo.GODOT4) compatible.put("execArgs", "--rendering-method mobile");
        if (motor.tipo == Motor.Tipo.GODOT3) compatible.put("execArgs", "--video-driver GLES2");
        lista.add(compatible);

        Map<String, String> otro = new LinkedHashMap<>(compatible);
        if (motor.tipo == Motor.Tipo.GODOT4) otro.put("execArgs", "--rendering-driver opengl3");
        else otro.put("dxwrapperConfig", conVersion(dxvk, OTRO_DXVK));
        if (motor.tipo == Motor.Tipo.UNITY) otro.put("execArgs", "-force-d3d11 -force-gfx-direct");
        if (ddraw) otro.put("ddrawrapper", "dd7to9");
        // Godot 3 no usa DirectX: cambiar DXVK no le haría nada.
        if (motor.tipo != Motor.Tipo.GODOT3) lista.add(otro);

        Map<String, String> cuidadosa = new LinkedHashMap<>();
        cuidadosa.put("fexcorePreset", "STABILITY");
        cuidadosa.put("wincomponents", COMPONENTES);
        if (godot) cuidadosa.put("execArgs", compatible.get("execArgs"));
        else {
            cuidadosa.put("dxwrapper", "wined3d");
            if (motor.tipo == Motor.Tipo.UNREAL) cuidadosa.put("execArgs", "-dx11");
        }
        lista.add(cuidadosa);
        return lista;
    }

    static String conVersion(String config, String version) {
        String resto = config == null ? "" : config.replaceAll("(^|,)version=[^,]*", "").replaceFirst("^,", "");
        return "version=" + version + (resto.isEmpty() ? "" : "," + resto);
    }
}
