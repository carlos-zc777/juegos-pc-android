package com.winlator.cmod.sencillo;

import android.content.Context;
import android.system.Os;
import android.system.OsConstants;
import android.util.Log;

import com.winlator.cmod.core.CpuTelemetry;
import com.winlator.cmod.core.ProcessHelper;
import com.winlator.cmod.widget.HudDataSource;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Anota cada pocos segundos qué limita al juego: FPS, gráficos, procesador y
 * temperatura. Sirve para el informe, que se queda en el teléfono.
 */
final class Medidor {
    private static final int CADA_MS = 5000;
    private static final int MAX = 240;
    private static final java.util.Set<String> DE_WINDOWS = new java.util.HashSet<>(java.util.Arrays.asList("start.exe", "services.exe",
            "winedevice.exe", "wineboot.exe", "explorer.exe", "plugplay.exe", "svchost.exe", "rpcss.exe", "winhandler.exe", "wfm.exe",
            "tabtip.exe", "winemenubuilder.exe", "winedbg.exe", "conhost.exe", "cmd.exe"));

    private final HudDataSource datos;
    private final List<String> filas = new ArrayList<>();
    private final Hilos juego, servidor, app;
    private String procesoJuego, procesoServidor;
    private volatile boolean sigue = true;

    Medidor(Context contexto) {
        long tictac = Os.sysconf(OsConstants._SC_CLK_TCK);
        juego = new Hilos(tictac);
        servidor = new Hilos(tictac);
        app = new Hilos(tictac);
        datos = new HudDataSource(contexto);
        datos.start();
        Thread hilo = new Thread(this::correr, "Medidor");
        hilo.setPriority(Thread.MIN_PRIORITY);
        hilo.start();
    }

    private void correr() {
        long inicio = System.nanoTime(), cuadros = Sesion.cuadros(), antes = inicio;
        while (sigue) {
            try { Thread.sleep(CADA_MS); }
            catch (InterruptedException error) { return; }
            try {
                long ahora = System.nanoTime(), van = Sesion.cuadros();
                double fps = (van - cuadros) * 1e9 / (ahora - antes);
                cuadros = van;
                antes = ahora;
                if (sigue && van > 0) anotar((int) ((ahora - inicio) / 1_000_000_000L), fps, ahora);
            }
            catch (RuntimeException error) { Log.w("MisJuegos", "No se pudo medir", error); }
        }
    }

    private void anotar(int segundo, double fps, long ahora) {
        if (procesoJuego == null || !new File("/proc/" + procesoJuego).isDirectory()) buscar();
        List<Hilos.Hilo> hilos = procesoJuego == null ? new ArrayList<>() : juego.medir(new File("/proc/" + procesoJuego), ahora);
        int delServidor = procesoServidor == null ? 0 : Hilos.suma(servidor.medir(new File("/proc/" + procesoServidor), ahora));
        int deLaApp = Hilos.suma(app.medir(new File("/proc/self"), ahora));
        StringBuilder t = new StringBuilder(String.format(Locale.US, "%4ds %5.1f FPS | gráficos %d%% %d MHz %d°C | juego %d%% wineserver %d%% app %d%% | cpu %d°C | hilos:",
                segundo, fps, datos.gpuLoad.get(), datos.gpuMhz.get(), datos.gpuTempC.get(), Hilos.suma(hilos), delServidor, deLaApp, datos.cpuTempC.get()));
        for (Hilos.Hilo hilo : hilos.subList(0, Math.min(4, hilos.size()))) t.append(' ').append(hilo.nombre.replace(' ', '_')).append('=').append(hilo.uso).append("%@").append(hilo.nucleo);
        t.append(" | MHz:");
        for (CpuTelemetry.Core nucleo : datos.cpu.cores) t.append(' ').append(nucleo.mhz);
        synchronized (filas) { if (filas.size() < MAX) filas.add(t.toString()); }
    }

    private void buscar() {
        procesoJuego = null;
        String exacto = null;
        for (String detalle : ProcessHelper.listRunningWineProcessDetails()) {
            int corte = detalle.indexOf(':');
            String nombre = detalle.substring(corte + 1).toLowerCase(Locale.ROOT);
            if (nombre.equals("wineserver")) procesoServidor = detalle.substring(0, corte);
            else if (nombre.equals(programa)) { exacto = detalle.substring(0, corte); }
            // Algunos juegos los abre otro programa: vale cualquiera que no sea del propio Windows.
            else if (nombre.endsWith(".exe") && !nombre.contains("crash") && !DE_WINDOWS.contains(nombre)) procesoJuego = detalle.substring(0, corte);
        }
        if (exacto != null) procesoJuego = exacto;
    }

    private volatile String programa = "";

    void programa(String exe) { programa = exe.toLowerCase(Locale.ROOT); }

    List<String> terminar() {
        sigue = false;
        datos.close();
        synchronized (filas) { return new ArrayList<>(filas); }
    }
}
