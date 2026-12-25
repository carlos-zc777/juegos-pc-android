package com.winlator.cmod.sencillo;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.Collections;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/**
 * Con qué está hecho un juego: el motor, si es de 32 o 64 bits y qué piezas de
 * Windows pide. Solo lee nombres y cabeceras; no ejecuta nada ni usa Android.
 */
public final class Motor {
    public enum Tipo { UNITY, UNREAL, GODOT3, GODOT4, RENPY, RPGMAKER, GAMEMAKER, SOURCE, OTRO }

    public final Tipo tipo;
    /** 16, 32 o 64; 0 si el archivo no se pudo leer. */
    public final int bits;
    /** Bibliotecas que pide el .exe, en minúsculas. */
    public final Set<String> dlls;

    private Motor(Tipo tipo, int bits, Set<String> dlls) {
        this.tipo = tipo;
        this.bits = bits;
        this.dlls = Collections.unmodifiableSet(dlls);
    }

    public static Motor de(File exe) {
        Set<String> dlls = new TreeSet<>();
        int bits = 0;
        try (RandomAccessFile f = new RandomAccessFile(exe, "r")) { bits = leer(f, dlls); }
        catch (IOException | RuntimeException error) { dlls.clear(); }
        return new Motor(tipo(exe), bits, dlls);
    }

    public boolean usa(String comienzo) {
        for (String dll : dlls) if (dll.startsWith(comienzo)) return true;
        return false;
    }

    private static Tipo tipo(File exe) {
        File carpeta = exe.getAbsoluteFile().getParentFile();
        String nombre = exe.getName().replaceFirst("(?i)\\.exe$", "");
        String bajo = nombre.toLowerCase(Locale.ROOT);
        if (new File(carpeta, "UnityPlayer.dll").isFile() || new File(carpeta, nombre + "_Data").isDirectory()) return Tipo.UNITY;
        File binarios = carpeta.getParentFile();
        if (bajo.endsWith("-shipping") || new File(carpeta, "Engine/Binaries").isDirectory()
                || binarios != null && binarios.getName().equalsIgnoreCase("Binaries")
                && binarios.getParentFile() != null && new File(binarios.getParentFile(), "Content/Paks").isDirectory()) return Tipo.UNREAL;
        if (new File(carpeta, "renpy").isDirectory() && new File(carpeta, "game").isDirectory()) return Tipo.RENPY;
        if (new File(carpeta, "data.win").isFile()) return Tipo.GAMEMAKER;
        if (new File(carpeta, "www/js/rpg_core.js").isFile() || new File(carpeta, "js/rmmz_core.js").isFile()
                || hay(carpeta, "(?i)(game\\.rgss.*|rgss.*\\.dll|rpg_rt\\.ldb)")
                || hay(new File(carpeta, "System"), "(?i)rgss.*\\.dll")) return Tipo.RPGMAKER;
        File paquete = new File(carpeta, nombre + ".pck");
        if (paquete.isFile()) {
            int version = versionGodot(paquete);
            if (version >= 4) return Tipo.GODOT4;
            if (version > 0) return Tipo.GODOT3;
        }
        if (new File(carpeta, "bin/engine.dll").isFile() || new File(carpeta, "bin/launcher.dll").isFile()) return Tipo.SOURCE;
        return Tipo.OTRO;
    }

    private static boolean hay(File carpeta, String patron) {
        String[] nombres = carpeta.list();
        if (nombres != null) for (String nombre : nombres) if (nombre.matches(patron)) return true;
        return false;
    }

    /** El .pck empieza con "GDPC", la versión del formato y la del motor. */
    private static int versionGodot(File paquete) {
        try (RandomAccessFile f = new RandomAccessFile(paquete, "r")) {
            if (u32(f, 0) != 0x43504447L) return 0;
            long version = u32(f, 8);
            return version > 0 && version < 100 ? (int) version : 0;
        }
        catch (IOException error) { return 0; }
    }

    // ---- Cabecera del .exe ----

    private static int leer(RandomAccessFile f, Set<String> dlls) throws IOException {
        if (u16(f, 0) != 0x5A4D) return 0;
        long pe = u32(f, 0x3C);
        if (pe <= 0 || pe + 24 > f.length()) return 16;
        if (u32(f, pe) != 0x4550) return 16;
        int secciones = u16(f, pe + 6);
        int tamano = u16(f, pe + 20);
        long opcional = pe + 24;
        int magia = u16(f, opcional);
        if (magia != 0x10B && magia != 0x20B) return 0;
        boolean grande = magia == 0x20B;
        long directorios = opcional + (grande ? 112 : 96);
        long tabla = opcional + tamano;
        nombres(f, tabla, secciones, u32(f, directorios + 8), 20, 12, dlls);
        // Las que se cargan más tarde (índice 13); ahí suele estar Direct3D.
        if (tamano >= (grande ? 112 : 96) + 14 * 8) nombres(f, tabla, secciones, u32(f, directorios + 13 * 8), 32, 4, dlls);
        return grande ? 64 : 32;
    }

    private static void nombres(RandomAccessFile f, long tabla, int secciones, long rva, int paso, int campo, Set<String> dlls) throws IOException {
        long lugar = lugar(f, tabla, secciones, rva);
        for (int i = 0; lugar > 0 && i < 300; i++, lugar += paso) {
            if (lugar + paso > f.length()) return;
            long nombre = u32(f, lugar + campo);
            if (nombre == 0) return;
            long texto = lugar(f, tabla, secciones, nombre);
            if (texto <= 0) return;
            f.seek(texto);
            StringBuilder letras = new StringBuilder();
            for (int c; letras.length() < 80 && (c = f.read()) > 0; ) letras.append((char) c);
            dlls.add(letras.toString().toLowerCase(Locale.ROOT));
        }
    }

    private static long lugar(RandomAccessFile f, long tabla, int secciones, long rva) throws IOException {
        if (rva == 0) return 0;
        for (int i = 0; i < Math.min(secciones, 96); i++) {
            long s = tabla + i * 40L;
            long inicio = u32(f, s + 12), largo = Math.max(u32(f, s + 8), u32(f, s + 16));
            if (rva >= inicio && rva < inicio + largo) return u32(f, s + 20) + rva - inicio;
        }
        return 0;
    }

    private static int u16(RandomAccessFile f, long lugar) throws IOException {
        f.seek(lugar);
        int a = f.readUnsignedByte();
        return a | f.readUnsignedByte() << 8;
    }

    private static long u32(RandomAccessFile f, long lugar) throws IOException {
        long bajo = u16(f, lugar);
        return bajo | (long) u16(f, lugar + 2) << 16;
    }
}
