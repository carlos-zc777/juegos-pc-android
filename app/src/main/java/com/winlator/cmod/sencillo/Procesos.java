package com.winlator.cmod.sencillo;

import java.util.Locale;

/**
 * Reconoce los programas de Windows entre los procesos. Linux corta el nombre a
 * 15 letras ("3DPlatformer.exe" queda "3DPlatformer.ex") y un juego puede
 * cambiarlo, así que también se mira cómo se abrió. No usa Android.
 */
public final class Procesos {
    private Procesos() {}

    /**
     * @param corto   el nombre que da /proc/N/stat
     * @param orden   /proc/N/cmdline, con sus partes separadas por ceros
     * @param binario a dónde apunta /proc/N/exe
     */
    public static boolean esDeWine(String corto, String orden, String binario) {
        String bajo = corto.toLowerCase(Locale.ROOT);
        return bajo.contains("wine") || bajo.contains("exe") || !programa(orden).isEmpty()
                || binario.matches(".*/wine[^/]*");
    }

    public static String nombre(String corto, String orden) {
        if (corto.toLowerCase(Locale.ROOT).endsWith(".exe")) return corto;
        String entero = programa(orden);
        return entero.isEmpty() ? corto : entero;
    }

    /** "C:\Juego\Mi Juego.exe" queda "Mi Juego.exe"; vacío si no se abrió un .exe. */
    private static String programa(String orden) {
        int fin = orden.indexOf('\0');
        String primero = (fin < 0 ? orden : orden.substring(0, fin)).trim();
        String nombre = primero.substring(Math.max(primero.lastIndexOf('\\'), primero.lastIndexOf('/')) + 1);
        return nombre.toLowerCase(Locale.ROOT).endsWith(".exe") ? nombre : "";
    }
}
