package com.winlator.cmod.sencillo;

import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipFile;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.channels.SeekableByteChannel;
import java.util.Enumeration;
import java.util.function.IntConsumer;

/** Descomprime un juego en una carpeta nueva. Si algo falla, borra solo lo que creó. */
public final class Zip {
    public static final class SinEspacio extends IOException {}
    public static final class ConClave extends IOException {}
    private static final long RESERVA = 300L << 20;

    private Zip() {}

    /** @return la carpeta del juego: si el zip trae una sola carpeta dentro, es esa. */
    public static File extraer(SeekableByteChannel origen, File padre, String nombre, IntConsumer avance) throws IOException {
        try (ZipFile zip = new ZipFile(origen)) {
            long total = 0;
            for (Enumeration<ZipArchiveEntry> e = zip.getEntries(); e.hasMoreElements(); ) {
                ZipArchiveEntry entrada = e.nextElement();
                if (entrada.getGeneralPurposeBit().usesEncryption()) throw new ConClave();
                if (!zip.canReadEntryData(entrada)) throw new IOException("Compresión no admitida: " + entrada.getName());
                total += Math.max(0, entrada.getSize());
            }
            if (!padre.isDirectory() && !padre.mkdirs()) throw new IOException("No se pudo crear " + padre);
            if (padre.getUsableSpace() < total + RESERVA) throw new SinEspacio();
            File destino = new File(padre, nombre);
            for (int n = 2; destino.exists(); n++) destino = new File(padre, nombre + " " + n);
            if (!destino.mkdir()) throw new IOException("No se pudo crear " + destino);
            try { copiar(zip, destino, total, avance); }
            catch (IOException | RuntimeException error) { borrar(destino); throw error; }
            return entrar(destino);
        }
    }

    private static void copiar(ZipFile zip, File destino, long total, IntConsumer avance) throws IOException {
        String raiz = destino.getCanonicalPath() + File.separator;
        byte[] bloque = new byte[1 << 17];
        long escrito = 0;
        int ultimo = -1;
        for (Enumeration<ZipArchiveEntry> e = zip.getEntries(); e.hasMoreElements(); ) {
            ZipArchiveEntry entrada = e.nextElement();
            if (entrada.isUnixSymlink()) continue;
            File archivo = new File(destino, entrada.getName().replace('\\', '/'));
            // Un zip malintencionado podría querer escribir fuera de su carpeta.
            if (!(archivo.getCanonicalPath() + File.separator).startsWith(raiz)) throw new IOException("Ruta no permitida: " + entrada.getName());
            if (entrada.isDirectory()) { archivo.mkdirs(); continue; }
            File carpeta = archivo.getParentFile();
            if (!carpeta.isDirectory() && !carpeta.mkdirs()) throw new IOException("No se pudo crear " + carpeta);
            try (InputStream entra = zip.getInputStream(entrada); OutputStream sale = new FileOutputStream(archivo)) {
                for (int leido; (leido = entra.read(bloque)) > 0; ) {
                    sale.write(bloque, 0, leido);
                    escrito += leido;
                    if (escrito > total + (1L << 20)) throw new IOException("El zip es más grande de lo que dice");
                    int ahora = total > 0 ? (int) (100 * escrito / total) : 0;
                    if (ahora != ultimo) avance.accept(ultimo = Math.min(100, ahora));
                }
            }
        }
    }

    private static File entrar(File carpeta) {
        for (int i = 0; i < 4; i++) {
            File[] hijos = carpeta.listFiles();
            if (hijos == null || hijos.length != 1 || !hijos[0].isDirectory()) break;
            carpeta = hijos[0];
        }
        return carpeta;
    }

    static void borrar(File archivo) {
        File[] hijos = archivo.listFiles();
        if (hijos != null) for (File hijo : hijos) borrar(hijo);
        archivo.delete();
    }
}
