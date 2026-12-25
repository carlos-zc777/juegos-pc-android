package com.winlator.cmod.sencillo;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Environment;
import android.os.SystemClock;
import android.util.Log;

import com.winlator.cmod.BuildConfig;
import com.winlator.cmod.container.Shortcut;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Cómo terminó la última partida, para que "Mis juegos" sepa si debe probar
 * otra configuración. También deja un informe en Descargas; nada sale del teléfono.
 */
public final class Sesion {
    private static final String TAG = "MisJuegos";
    private static final String CARPETA = "Juegos PC";
    private static volatile boolean viva;
    private static volatile long lanzada;
    private static volatile long primero, ultimo, cuadros, parado;
    private static volatile long marca, desde;
    private static volatile boolean seguido;
    private static volatile Medidor medidor;

    /** Lo que se sabe de la última partida. */
    public static final class Fin {
        public String acceso;
        /** La terminó el programa y no la persona. */
        public boolean sola;
        /** La app entera se cerró a mitad de la partida. */
        public boolean golpe;
        /** Falló al preparar Windows, antes de pedir que se abriera el juego. */
        public boolean preparando;
        public int segundos;
        public int fps;
        /** Resultado de "Buscar más FPS": una Forma, FALTA, FALLO, o vacío si no se pidió. */
        public String hallazgo;
        public int fpsAntes, fpsDespues, fpsOpcion, opcion;
    }

    private Sesion() {}

    private static SharedPreferences datos(Context c) { return c.getApplicationContext().getSharedPreferences("mis_juegos", Context.MODE_PRIVATE); }

    static long cuadros() { return cuadros; }

    public static void empezar(Context c, String acceso) {
        if (acceso == null || acceso.isEmpty()) return;
        viva = true;
        lanzada = 0;
        primero = ultimo = cuadros = parado = marca = desde = 0;
        seguido = false;
        if (medidor != null) medidor.terminar();
        medidor = new Medidor(c);
        datos(c).edit().clear().putString("acceso", acceso).putBoolean("abierta", true).commit();
    }

    /** El entorno ya está listo y se pidió abrir el .exe. */
    public static void lanzar(Shortcut juego) {
        lanzada = SystemClock.elapsedRealtime();
        File exe = juego == null ? null : juego.resolveExecutableFile();
        if (medidor == null || exe == null) return;
        medidor.programa(exe.getName());
        boolean opciones = Ajustes.opcion(juego) >= 0;
        medidor.reparto(Ajustes.reparto(juego), Ajustes.buscaFps(juego) && !opciones);
        if (opciones) medidor.avisarAlCompletar();
    }

    /** Un cuadro del juego. Lo llama un solo hilo; las pausas largas no cuentan. */
    public static void cuadro() {
        long ahora = System.nanoTime();
        if (primero == 0) primero = ahora;
        else if (ahora - ultimo > 2_000_000_000L) parado += ahora - ultimo;
        ultimo = ahora;
        cuadros++;
    }

    /** Hubo imágenes seguidas en los últimos segundos: el escritorio vacío casi no dibuja. */
    public static boolean dibujando() {
        long ahora = System.nanoTime();
        if (ahora - marca > 3_000_000_000L) {
            seguido = cuadros - desde >= 60;
            desde = cuadros;
            marca = ahora;
        }
        return seguido;
    }

    private static int fps() {
        long tiempo = ultimo - primero - parado;
        return tiempo < 10_000_000_000L ? 0 : (int) Math.round(cuadros * 1e9 / tiempo);
    }

    /**
     * @param abrio si llegó a verse el programa del juego.
     * @param quieta desde cuándo solo quedan procesos de Windows, o 0.
     */
    public static void terminar(Context c, Shortcut juego, boolean abrio, boolean sola, String razon, long quieta, List<String> procesos, List<String> lineas) {
        if (!viva) return;
        try {
            long fin = quieta > 0 ? quieta : SystemClock.elapsedRealtime();
            int segundos = lanzada == 0 || !abrio ? 0 : (int) ((fin - lanzada) / 1000);
            int fps = fps();
            double mediana = medidor == null ? 0 : medidor.mediana();
            int opcion = juego == null ? -1 : Ajustes.opcion(juego);
            Reparto comparacion = medidor == null ? null : medidor.comparacion();
            String fallo = medidor == null ? "" : medidor.fallo();
            List<String> medidas = medidor == null ? new java.util.ArrayList<>() : medidor.terminar();
            medidor = null;
            medidas.add(String.format(Locale.US, "Mediana: %.1f FPS", mediana));
            SharedPreferences.Editor resultado = datos(c).edit();
            if (opcion >= 0) resultado.putInt("fpsOpcion", (int) Math.round(mediana)).putInt("opcion", opcion);
            if (comparacion != null && juego != null) {
                medidas.add("");
                medidas.add("Comparación de núcleos: " + comparacion.resumen());
                String hallazgo = fallo.isEmpty() ? Ajustes.guardarBusqueda(juego, comparacion) : "FALLO";
                datos(c).edit().putString("hallazgo", hallazgo).putInt("fpsAntes", (int) Math.round(comparacion.media(Reparto.Forma.NORMAL)))
                        .putInt("fpsDespues", (int) Math.round(comparacion.media(comparacion.ganadora()))).commit();
            }
            if (!fallo.isEmpty()) medidas.add("No se pudo repartir: " + fallo);
            datos(c).edit().putBoolean("abierta", false).putBoolean("sola", sola).putBoolean("preparando", sola && lanzada == 0).putInt("segundos", segundos).putInt("fps", fps).commit();
            // El informe debe decir con qué se jugó, no lo que se prepara para la próxima.
            try { if (juego != null) informe(c, juego, abrio, sola, razon, segundos, fps, procesos, lineas, medidas); }
            catch (Exception error) { Log.w(TAG, "No se pudo escribir el informe", error); }
            if (opcion >= 0) {
                String hallazgo = Ajustes.guardarOpcion(juego, mediana, sola && segundos < 60);
                int[] cambio = Ajustes.antesYDespues(juego);
                if (hallazgo.startsWith("OPCION")) resultado.putInt("fpsAntes", cambio[0]).putInt("fpsDespues", cambio[1]);
                resultado.putString("hallazgo", hallazgo).commit();
            }
        }
        catch (Exception error) { Log.w(TAG, "No se pudo guardar cómo terminó la partida", error); }
        finally { viva = false; }
    }

    /**
     * Mientras se compara, DXVK cuenta en un archivo con qué arrancó o por qué no pudo.
     * Devuelve la carpeta, ya vacía, o null si no se está comparando.
     */
    public static File diarioDxvk(Context c, Shortcut juego) {
        if (juego == null || Ajustes.opcion(juego) < 0) return null;
        File carpeta = new File(c.getCacheDir(), "dxvk");
        File[] viejos = carpeta.listFiles();
        if (viejos != null) for (File viejo : viejos) viejo.delete();
        return carpeta.isDirectory() || carpeta.mkdirs() ? carpeta : null;
    }

    private static void copiarDiarioDxvk(Context c, StringBuilder t) {
        File[] diarios = new File(c.getCacheDir(), "dxvk").listFiles((d, n) -> n.endsWith(".log"));
        if (diarios == null || diarios.length == 0) { t.append("\nDXVK no escribió su diario.\n"); return; }
        java.util.Arrays.sort(diarios);
        for (File diario : diarios) {
            t.append("\nDiario de DXVK ").append(diario.getName()).append(":\n");
            try (java.io.RandomAccessFile f = new java.io.RandomAccessFile(diario, "r")) {
                byte[] datos = new byte[(int) Math.min(9000, f.length())];
                f.readFully(datos);
                t.append(new String(datos, StandardCharsets.UTF_8)).append('\n');
            }
            catch (java.io.IOException error) { t.append("No se pudo leer: ").append(error.getMessage()).append('\n'); }
        }
    }

    /** Lo entrega una sola vez; null si no hay nada nuevo o el juego sigue abierto. */
    public static Fin tomar(Context c) {
        SharedPreferences datos = datos(c);
        String acceso = datos.getString("acceso", null);
        if (acceso == null || viva) return null;
        Fin fin = new Fin();
        fin.acceso = acceso;
        fin.golpe = datos.getBoolean("abierta", false);
        fin.sola = datos.getBoolean("sola", false);
        fin.preparando = datos.getBoolean("preparando", false);
        fin.segundos = datos.getInt("segundos", 0);
        fin.fps = datos.getInt("fps", 0);
        fin.hallazgo = datos.getString("hallazgo", "");
        fin.fpsOpcion = datos.getInt("fpsOpcion", 0);
        fin.opcion = datos.getInt("opcion", 0);
        fin.fpsAntes = datos.getInt("fpsAntes", 0);
        fin.fpsDespues = datos.getInt("fpsDespues", 0);
        datos.edit().clear().commit();
        return fin;
    }

    public static File carpeta() {
        return new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), CARPETA);
    }

    private static void informe(Context c, Shortcut juego, boolean abrio, boolean sola, String razon, int segundos, int fps, List<String> procesos, List<String> lineas, List<String> medidas) throws Exception {
        File carpeta = new File(carpeta(), "informes");
        if (!carpeta.isDirectory() && !carpeta.mkdirs()) return;
        int intento = Ajustes.intento(juego);
        File exe = juego.resolveExecutableFile();
        Motor motor = Motor.de(exe != null ? exe : new File("/no-existe.exe"));
        StringBuilder t = new StringBuilder(8192);
        t.append("Informe de ").append(juego.name).append('\n')
                .append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date())).append("\n\n")
                .append("App: ").append(BuildConfig.VERSION_NAME).append(" (").append(BuildConfig.VERSION_CODE).append(")\n")
                .append("Teléfono: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append(", Android ").append(Build.VERSION.RELEASE).append('\n')
                .append("Programa: ").append(exe).append(exe != null && exe.isFile() ? " (" + exe.length() + " bytes)" : " (no está)").append('\n')
                .append("Hecho con: ").append(motor.tipo).append(", ").append(motor.bits).append(" bits\n")
                .append("Pide: ").append(motor.dlls).append('\n')
                .append("Modo: ").append(Modo.de(juego)).append(", configuración ").append(intento + 1).append(", controles ").append(Controles.de(juego)).append(", núcleos ").append(Ajustes.reparto(juego)).append("\n\n")
                .append("Terminó: ").append(sola ? "solo" : "lo cerró la persona").append(razon == null || razon.isEmpty() ? "" : " (" + razon + ")").append('\n')
                .append("Se vio el programa del juego: ").append(abrio ? "sí" : "no").append('\n')
                .append("Duró: ").append(segundos).append(" s\n")
                .append("Imágenes: ").append(cuadros).append(", FPS de media: ").append(fps == 0 ? "sin datos" : fps).append("\n\nAjustes propios del juego:\n");
        for (String clave : new String[]{"screenSize", "fpsLimit", "fexcorePreset", "dxwrapper", "dxwrapperConfig", "ddrawrapper", "wincomponents", "execArgs", "graphicsDriver", "graphicsDriverConfig", "envVars", "controlsProfile"})
            if (!juego.getExtra(clave).isEmpty()) t.append("  ").append(clave).append(" = ").append(juego.getExtra(clave)).append('\n');
        t.append("Ajustes comunes:\n  graphicsDriver = ").append(juego.container.getGraphicsDriver())
                .append("\n  graphicsDriverConfig = ").append(juego.container.getGraphicsDriverConfig())
                .append("\n  dxwrapperConfig = ").append(juego.container.getDXWrapperConfig())
                .append("\n  wine = ").append(juego.container.getWineVersion()).append("\n\nMedidas (100% es un núcleo entero; @ es el núcleo):\n");
        for (String fila : medidas) t.append(fila).append('\n');
        if (Ajustes.opcion(juego) >= 0) {
            t.append("Comparando ").append(Ajustes.tanda(juego)).append(", prueba ").append(Ajustes.opcion(juego) + 1).append('\n');
            copiarDiarioDxvk(c, t);
        }
        t.append("\nProcesos al terminar:\n");
        for (String proceso : procesos) t.append("  ").append(proceso).append('\n');
        t.append("\nÚltimos mensajes:\n");
        for (String linea : lineas.subList(Math.max(0, lineas.size() - 600), lineas.size())) t.append(linea).append('\n');
        if (motor.tipo == Motor.Tipo.UNITY) diarioUnity(juego, t);
        // Uno por partida, para poder comparar; se guardan los 12 últimos de cada juego.
        File destino = new File(carpeta, juego.name + " - " + new SimpleDateFormat("yyyy-MM-dd HH.mm.ss", Locale.US).format(new Date()) + ".txt");
        File[] viejos = carpeta.listFiles((d, n) -> n.startsWith(juego.name + " - 2") && n.endsWith(".txt"));
        if (viejos != null && viejos.length >= 12) {
            java.util.Arrays.sort(viejos);
            for (int i = 0; i <= viejos.length - 12; i++) viejos[i].delete();
        }
        try (Writer salida = new OutputStreamWriter(new FileOutputStream(destino), StandardCharsets.UTF_8)) { salida.write(t.toString()); }
    }

    /** Unity escribe su propio diario dentro del Windows del contenedor: ahí dice por qué falló. */
    private static void diarioUnity(Shortcut juego, StringBuilder t) {
        File[] personas = new File(juego.container.getRootDir(), ".wine/drive_c/users").listFiles();
        File diario = null;
        if (personas != null) for (File persona : personas) {
            File[] empresas = new File(persona, "AppData/LocalLow").listFiles();
            if (empresas != null) for (File empresa : empresas) {
                File[] titulos = empresa.listFiles();
                if (titulos != null) for (File titulo : titulos) {
                    File otro = new File(titulo, "Player.log");
                    if (otro.isFile() && (diario == null || otro.lastModified() > diario.lastModified())) diario = otro;
                }
            }
        }
        if (diario == null) { t.append("\nEl juego no escribió su diario (Player.log).\n"); return; }
        t.append("\nDiario del juego (").append(new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date(diario.lastModified()))).append("):\n");
        try (java.io.RandomAccessFile f = new java.io.RandomAccessFile(diario, "r")) {
            byte[] datos = new byte[(int) Math.min(12000, f.length())];
            f.readFully(datos);
            t.append(new String(datos, StandardCharsets.UTF_8));
            if (f.length() > 24000) {
                t.append("\n[…]\n");
                f.seek(f.length() - datos.length);
                f.readFully(datos);
                t.append(new String(datos, StandardCharsets.UTF_8));
            }
        }
        catch (java.io.IOException error) { t.append("No se pudo leer: ").append(error.getMessage()).append('\n'); }
    }
}
