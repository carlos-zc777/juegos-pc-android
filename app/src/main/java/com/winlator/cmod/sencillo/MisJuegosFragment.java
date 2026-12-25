package com.winlator.cmod.sencillo;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import android.text.TextUtils;
import android.util.Log;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.winlator.cmod.MainActivity;
import com.winlator.cmod.R;
import com.winlator.cmod.XServerDisplayActivity;
import com.winlator.cmod.container.Container;
import com.winlator.cmod.container.ContainerDefaults;
import com.winlator.cmod.container.ContainerManager;
import com.winlator.cmod.container.Shortcut;
import com.winlator.cmod.contents.ContentsManager;
import com.winlator.cmod.core.AppUtils;
import com.winlator.cmod.core.Callback;
import com.winlator.cmod.core.ExeIconExtractor;
import com.winlator.cmod.core.FileUtils;
import com.winlator.cmod.core.PreloaderDialog;
import com.winlator.cmod.core.ShortcutArtworkManager;
import com.winlator.cmod.core.StringUtils;
import com.winlator.cmod.fexcore.FEXCorePresetManager;
import com.winlator.cmod.xenvironment.ImageFs;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;

/**
 * La pantalla principal: juegos, un botón para agregar y otro para jugar.
 * El contenedor, los drivers y lo demás se eligen solos; siguen estando en el
 * menú para quien los quiera.
 */
public class MisJuegosFragment extends Fragment {
    private static final int ELEGIR_CARPETA = 7301;
    private static final int ELEGIR_ZIP = 7302;
    /** Si se cierra antes de esto, casi seguro no llegó a abrir. */
    private static final int MUY_PRONTO = 90;
    /** Si aguantó esto, funciona: no hace falta preguntar. */
    private static final int SUFICIENTE = 300;
    private static final String TAG = "MisJuegos";
    private static final ExecutorService TRABAJO = Executors.newSingleThreadExecutor(r -> new Thread(r, "MisJuegos"));

    private final Handler principal = new Handler(Looper.getMainLooper());
    private final List<Shortcut> juegos = new ArrayList<>();
    private Adaptador adaptador;
    private TextView vacio;
    private boolean oscuro;
    private AlertDialog cuenta;
    private Runnable segundero;
    private int carga;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        Context contexto = requireContext();
        oscuro = AppUtils.isDarkMode(contexto);
        LinearLayout raiz = new LinearLayout(contexto);
        raiz.setOrientation(LinearLayout.VERTICAL);
        int margen = dp(12);
        raiz.setPadding(margen, margen, margen, margen);

        FrameLayout centro = new FrameLayout(contexto);
        RecyclerView lista = new RecyclerView(contexto);
        int columnas = Math.max(2, getResources().getConfiguration().screenWidthDp / 170);
        lista.setLayoutManager(new GridLayoutManager(contexto, columnas));
        adaptador = new Adaptador();
        lista.setAdapter(adaptador);
        centro.addView(lista, new FrameLayout.LayoutParams(-1, -1));
        vacio = texto(17, false);
        vacio.setText(R.string.sin_juegos);
        vacio.setGravity(Gravity.CENTER);
        vacio.setPadding(dp(24), 0, dp(24), 0);
        vacio.setVisibility(View.GONE);
        centro.addView(vacio, new FrameLayout.LayoutParams(-1, -1));
        raiz.addView(centro, new LinearLayout.LayoutParams(-1, 0, 1));

        Button agregar = new Button(contexto);
        agregar.setText(R.string.agregar_juego);
        agregar.setAllCaps(false);
        agregar.setTextSize(18);
        agregar.setOnClickListener(v -> preguntarOrigen());
        raiz.addView(agregar, new LinearLayout.LayoutParams(-1, dp(56)));
        return raiz;
    }

    @Override
    public void onResume() {
        super.onResume();
        MainActivity.setTabTitle(requireActivity(), getString(R.string.mis_juegos));
        // Aquí el modelo del teléfono no aporta nada y tapa el título.
        ActionBar barra = ((AppCompatActivity) requireActivity()).getSupportActionBar();
        if (barra != null) barra.setTitle(R.string.mis_juegos);
        cargar();
    }

    @Override
    public void onPause() {
        cancelarCuenta();
        super.onPause();
    }

    private void cargar() {
        Context app = requireContext().getApplicationContext();
        int esta = ++carga;
        TRABAJO.execute(() -> {
            List<Shortcut> leidos = new ArrayList<>();
            try {
                if (ImageFs.find(app).isValid()) {
                    leidos.addAll(new ContainerManager(app).loadShortcuts());
                    Ajustes.alActualizar(app, leidos);
                }
            }
            catch (RuntimeException error) { Log.e(TAG, "No se pudo leer la lista", error); }
            principal.post(() -> {
                if (!isAdded() || esta != carga) return;
                juegos.clear();
                juegos.addAll(leidos);
                adaptador.notifyDataSetChanged();
                vacio.setVisibility(juegos.isEmpty() ? View.VISIBLE : View.GONE);
                if (isResumed()) revisarUltima();
            });
        });
    }

    // ---- Después de jugar ----

    /** Si el juego no llegó a abrir, prueba solo la siguiente configuración. */
    private void revisarUltima() {
        Sesion.Fin fin = Sesion.tomar(requireContext());
        if (fin == null) return;
        Shortcut juego = null;
        for (Shortcut otro : juegos) if (otro.file.getPath().equals(fin.acceso)) juego = otro;
        if (juego == null) return;
        if (fin.fps > 0) {
            juego.putExtra("fpsSencillo", String.valueOf(fin.fps));
            juego.saveData();
            adaptador.notifyDataSetChanged();
        }
        if (!fin.hallazgo.isEmpty()) {
            if (fin.segundos >= MUY_PRONTO) Ajustes.marcarQueFunciona(juego, true);
            contarBusqueda(juego, fin);
            return;
        }
        // La app entera se cerró a mitad de una prueba: que la persona diga si se repite.
        if (Ajustes.opcion(juego) >= 0) { seguirOpciones(juego, fin); return; }
        if (Ajustes.funciona(juego)) return;
        if (!fin.golpe && fin.segundos >= SUFICIENTE) { Ajustes.marcarQueFunciona(juego, true); return; }
        if (!fin.golpe && fin.sola && fin.segundos < MUY_PRONTO) {
            // Si ni siquiera se pudo preparar Windows, la configuración no tiene la culpa.
            if (fin.preparando && Ajustes.repetir(juego)) contarYJugar(juego, R.string.probando_igual, 0, 0);
            else probarSiguiente(juego, true);
        }
        else preguntarSiAbrio(juego);
    }

    private void contarBusqueda(Shortcut juego, Sesion.Fin fin) {
        if (Ajustes.opcion(juego) >= 0) { seguirOpciones(juego, fin); return; }
        boolean mejor = !fin.hallazgo.equals("OPCION:0") && !fin.hallazgo.equals(Reparto.Forma.NORMAL.name());
        String texto = fin.hallazgo.equals("FALTA") ? getString(R.string.busqueda_falta)
                : fin.hallazgo.equals("FALLO") ? getString(R.string.busqueda_fallo)
                : mejor ? getString(R.string.busqueda_mejora, fin.fpsAntes, fin.fpsDespues)
                : getString(R.string.busqueda_igual, fin.fpsAntes);
        AlertDialog.Builder aviso = new AlertDialog.Builder(requireActivity()).setTitle(juego.name);
        if (mejor && fin.hallazgo.startsWith("OPCION"))
            // La app mide la velocidad, pero solo la persona sabe si se veía bien.
            aviso.setMessage(texto + "\n\n" + getString(R.string.se_vio_bien)).setCancelable(false)
                    .setPositiveButton(R.string.si_quedarmela, null)
                    .setNegativeButton(R.string.no_volver, (d, i) -> guardar(() -> Ajustes.descartar(juego)));
        else aviso.setMessage(texto).setPositiveButton(android.R.string.ok, null);
        aviso.show();
    }

    private void seguirOpciones(Shortcut juego, Sesion.Fin fin) {
        int total = Ajustes.tanda(juego).opciones().length;
        boolean falta = !fin.hallazgo.startsWith("SIGUE");
        String texto = falta ? getString(R.string.prueba_corta, Ajustes.opcion(juego) + 1, total)
                : fin.fpsOpcion == 0 ? getString(R.string.prueba_no_sirvio, fin.opcion + 1, total)
                : getString(R.string.prueba_lista, fin.opcion + 1, total, fin.fpsOpcion);
        AlertDialog.Builder aviso = new AlertDialog.Builder(requireActivity()).setTitle(juego.name).setMessage(texto)
                .setPositiveButton(R.string.seguir, (d, i) -> jugar(juego)).setNegativeButton(R.string.ahora_no, null);
        if (falta) aviso.setNeutralButton(R.string.se_vio_mal, (d, i) -> noSirvio(juego));
        aviso.show();
    }

    /** Con esta opción no abrió o se veía mal: cuenta como cero y se pasa a la siguiente. */
    private void noSirvio(Shortcut juego) {
        TRABAJO.execute(() -> {
            Sesion.Fin fin = new Sesion.Fin();
            fin.opcion = Ajustes.opcion(juego);
            fin.hallazgo = Ajustes.guardarOpcion(juego, 0, true);
            int[] cambio = Ajustes.antesYDespues(juego);
            fin.fpsAntes = cambio[0];
            fin.fpsDespues = cambio[1];
            principal.post(() -> { if (isAdded()) contarBusqueda(juego, fin); });
        });
    }

    private void buscarFps(Shortcut juego) {
        TRABAJO.execute(() -> {
            Opciones.Tanda tanda = Ajustes.siguienteTanda(juego);
            principal.post(() -> { if (isAdded()) explicarBusqueda(juego, tanda); });
        });
    }

    private void explicarBusqueda(Shortcut juego, Opciones.Tanda tanda) {
        int ayuda = tanda == Opciones.Tanda.PIEZAS ? R.string.buscar_fps_piezas : tanda == Opciones.Tanda.UNITY ? R.string.buscar_fps_unity : R.string.buscar_fps_ayuda;
        new AlertDialog.Builder(requireActivity()).setTitle(R.string.buscar_fps).setMessage(ayuda)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.jugar, (d, i) -> TRABAJO.execute(() -> {
                    boolean listo = Ajustes.pedirTanda(juego, tanda);
                    principal.post(() -> { if (isAdded()) { if (listo) jugar(juego); else aviso(R.string.ajustes_no_guardados); } });
                })).show();
    }

    private void preguntarSiAbrio(Shortcut juego) {
        new AlertDialog.Builder(requireActivity()).setTitle(juego.name).setMessage(R.string.abrio_bien)
                .setPositiveButton(R.string.si_abrio, (d, i) -> TRABAJO.execute(() -> Ajustes.marcarQueFunciona(juego, true)))
                .setNegativeButton(R.string.no_abrio, (d, i) -> probarSiguiente(juego, false)).show();
    }

    private void probarSiguiente(Shortcut juego, boolean esperar) {
        TRABAJO.execute(() -> {
            int siguiente = Ajustes.intento(juego) + 1, total = Ajustes.plan(juego).size();
            boolean quedan = siguiente < total;
            boolean listo = Ajustes.aplicar(juego, Modo.de(juego), quedan ? siguiente : 0);
            principal.post(() -> {
                if (!isAdded() || !isResumed()) return;
                adaptador.notifyDataSetChanged();
                if (!listo) mensaje(R.string.ajustes_no_guardados);
                else if (!quedan) ningunaFunciono(juego, total);
                else if (esperar) contarYJugar(juego, R.string.probando_otra, siguiente + 1, total);
                else jugar(juego);
            });
        });
    }

    private void contarYJugar(Shortcut juego, int texto, int numero, int total) {
        cancelarCuenta();
        int[] faltan = {6};
        cuenta = new AlertDialog.Builder(requireActivity()).setTitle(juego.name)
                .setMessage(getString(texto, numero, total, faltan[0]))
                .setPositiveButton(R.string.probar_ya, (d, i) -> { cancelarCuenta(); jugar(juego); })
                .setNegativeButton(R.string.ahora_no, (d, i) -> cancelarCuenta())
                .setOnCancelListener(d -> cancelarCuenta()).show();
        segundero = new Runnable() {
            @Override public void run() {
                if (segundero != this || cuenta == null || !isResumed()) return;
                if (--faltan[0] <= 0) { cancelarCuenta(); jugar(juego); return; }
                cuenta.setMessage(getString(texto, numero, total, faltan[0]));
                principal.postDelayed(this, 1000);
            }
        };
        principal.postDelayed(segundero, 1000);
    }

    private void cancelarCuenta() {
        if (segundero != null) principal.removeCallbacks(segundero);
        segundero = null;
        AlertDialog abierta = cuenta;
        cuenta = null;
        if (abierta != null) abierta.dismiss();
    }

    private void ningunaFunciono(Shortcut juego, int total) {
        new AlertDialog.Builder(requireActivity()).setTitle(juego.name)
                .setMessage(getString(R.string.ninguna_funciono, total, Sesion.carpeta().getName() + "/informes"))
                .setPositiveButton(android.R.string.ok, null).show();
    }

    // ---- Agregar un juego ----

    private void preguntarOrigen() {
        if (!sePuedeAgregar()) return;
        String[] filas = {getString(R.string.desde_carpeta), getString(R.string.desde_zip)};
        new AlertDialog.Builder(requireActivity()).setTitle(R.string.donde_esta)
                .setItems(filas, (d, i) -> { if (i == 0) elegirCarpeta(); else elegirZip(); }).show();
    }

    private boolean sePuedeAgregar() {
        if (!ImageFs.find(requireContext()).isValid()) { aviso(R.string.espera_instalacion); return false; }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
            aviso(R.string.falta_permiso_archivos);
            try {
                startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:" + requireContext().getPackageName())));
            }
            catch (ActivityNotFoundException error) { Log.w(TAG, "Sin pantalla de permisos", error); }
            return false;
        }
        return true;
    }

    private void elegirCarpeta() { elegir(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), ELEGIR_CARPETA); }

    private void elegirZip() {
        // Muchas apps guardan los zip con un tipo genérico: se dejan ver todos y se revisa después.
        elegir(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), ELEGIR_ZIP);
    }

    private void elegir(Intent elegir, int pedido) {
        // Casi siempre el juego está en Descargas: se empieza ahí.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            elegir.putExtra(DocumentsContract.EXTRA_INITIAL_URI, DocumentsContract.buildDocumentUri(
                    "com.android.externalstorage.documents", "primary:" + Environment.DIRECTORY_DOWNLOADS));
        }
        try { startActivityForResult(elegir, pedido); }
        catch (ActivityNotFoundException error) { aviso(R.string.juego_no_agregado); }
    }

    @Override
    public void onActivityResult(int pedido, int resultado, @Nullable Intent datos) {
        super.onActivityResult(pedido, resultado, datos);
        if (resultado != Activity.RESULT_OK || datos == null || datos.getData() == null) return;
        if (pedido == ELEGIR_ZIP) { descomprimir(datos.getData()); return; }
        if (pedido != ELEGIR_CARPETA) return;
        File carpeta = carpetaDe(datos.getData());
        if (carpeta == null) { aviso(R.string.elige_carpeta_interna); return; }
        buscarEn(carpeta);
    }

    private void buscarEn(File carpeta) {
        PreloaderDialog espera = new PreloaderDialog(requireActivity());
        espera.show(R.string.buscando_juego);
        TRABAJO.execute(() -> {
            List<BuscadorDeJuego.Candidato> hallados = BuscadorDeJuego.buscar(carpeta);
            principal.post(() -> {
                espera.close();
                if (!isAdded()) return;
                if (hallados.isEmpty()) mensaje(R.string.sin_programa);
                else if (BuscadorDeJuego.esClaro(hallados)) agregar(carpeta, hallados.get(0).exe);
                else preguntarCual(carpeta, hallados);
            });
        });
    }

    private void descomprimir(Uri uri) {
        Context app = requireContext().getApplicationContext();
        PreloaderDialog espera = new PreloaderDialog(requireActivity());
        espera.show(R.string.descomprimiendo);
        TRABAJO.execute(() -> {
            File carpeta = null;
            int falla = 0;
            try (ParcelFileDescriptor archivo = app.getContentResolver().openFileDescriptor(uri, "r");
                 FileInputStream entrada = new FileInputStream(archivo.getFileDescriptor())) {
                FileChannel canal = entrada.getChannel();
                ByteBuffer firma = ByteBuffer.allocate(2);
                canal.read(firma, 0);
                if (firma.get(0) != 'P' || firma.get(1) != 'K') falla = R.string.no_es_zip;
                else carpeta = Zip.extraer(canal, Sesion.carpeta(), nombreDe(app, uri), espera::setProgress);
            }
            catch (Zip.SinEspacio error) { falla = R.string.sin_espacio; }
            catch (Zip.ConClave error) { falla = R.string.zip_con_clave; }
            catch (Exception error) { Log.e(TAG, "No se pudo descomprimir", error); falla = R.string.zip_danado; }
            File lista = carpeta;
            int texto = falla;
            principal.post(() -> {
                espera.close();
                if (!isAdded()) return;
                if (lista == null) mensaje(texto); else buscarEn(lista);
            });
        });
    }

    private static String nombreDe(Context app, Uri uri) {
        String nombre = null;
        try (Cursor fila = app.getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (fila != null && fila.moveToFirst()) nombre = fila.getString(0);
        }
        catch (RuntimeException error) { Log.w(TAG, "El zip no tiene nombre", error); }
        String limpio = nombre == null ? "" : nombre.replaceFirst("(?i)\\.zip$", "").replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", " ").replaceAll("^[. ]+|[. ]+$", "");
        return limpio.isEmpty() ? "Juego" : limpio;
    }

    /** El motor necesita una ruta de verdad, no un permiso suelto sobre la carpeta. */
    private static File carpetaDe(Uri uri) {
        try {
            if (!"com.android.externalstorage.documents".equals(uri.getAuthority())) return null;
            String[] partes = DocumentsContract.getTreeDocumentId(uri).split(":", 2);
            if (!"primary".equalsIgnoreCase(partes[0])) return null;
            File raiz = Environment.getExternalStorageDirectory();
            File carpeta = partes.length < 2 || partes[1].isEmpty() ? raiz : new File(raiz, partes[1]);
            return carpeta.isDirectory() && !carpeta.equals(raiz) ? carpeta : null;
        }
        catch (RuntimeException error) { return null; }
    }

    private void preguntarCual(File carpeta, List<BuscadorDeJuego.Candidato> hallados) {
        int cuantos = Math.min(6, hallados.size());
        String[] nombres = new String[cuantos];
        for (int i = 0; i < cuantos; i++) nombres[i] = hallados.get(i).exe.getName();
        new AlertDialog.Builder(requireActivity()).setTitle(R.string.cual_abre)
                .setItems(nombres, (d, i) -> agregar(carpeta, hallados.get(i).exe)).show();
    }

    private void agregar(File carpeta, File exe) {
        PreloaderDialog espera = new PreloaderDialog(requireActivity());
        espera.show(R.string.preparando_todo);
        Context app = requireContext().getApplicationContext();
        conContenedor(app, contenedor -> TRABAJO.execute(() -> {
            int falla = contenedor == null ? R.string.juego_no_agregado : crear(app, contenedor, carpeta, exe);
            principal.post(() -> {
                espera.close();
                if (!isAdded()) return;
                if (falla != 0) mensaje(falla);
                cargar();
            });
        }));
    }

    /** Usa el primer contenedor que haya; si no hay, crea uno con los ajustes recomendados. */
    private void conContenedor(Context app, Callback<Container> listo) {
        ContainerManager gestor = new ContainerManager(app);
        if (!gestor.getContainers().isEmpty()) { listo.call(gestor.getContainers().get(0)); return; }
        TRABAJO.execute(() -> {
            JSONObject datos = null;
            ContentsManager contenidos = new ContentsManager(app);
            try {
                contenidos.syncContents();
                Container base = ContainerDefaults.load(app, true);
                if (base != null) {
                    base.setFEXCorePreset(FEXCorePresetManager.getConfiguredDefault(app));
                    if (base.saveData()) datos = new JSONObject(FileUtils.readString(base.getConfigFile()));
                }
                if (datos != null) datos.put("name", "Juegos");
            }
            catch (Exception error) { Log.e(TAG, "No se pudieron leer los ajustes base", error); datos = null; }
            JSONObject finales = datos;
            principal.post(() -> {
                if (finales == null) listo.call(null);
                else gestor.createContainerAsync(finales, contenidos, listo);
            });
        });
    }

    /** Devuelve 0 si salió bien, o el texto de lo que pasó. */
    private static int crear(Context app, Container contenedor, File carpeta, File exe) {
        try {
            File escritorio = contenedor.getDesktopDir();
            if (!escritorio.isDirectory() && !escritorio.mkdirs()) return R.string.juego_no_agregado;
            String titulo = BuscadorDeJuego.titulo(carpeta, exe);
            File acceso = new File(escritorio, titulo + ".desktop");
            for (int n = 2; acceso.exists(); n++) {
                if (exe.equals(new Shortcut(contenedor, acceso).resolveExecutableFile())) return R.string.juego_repetido;
                acceso = new File(escritorio, titulo + " " + n + ".desktop");
            }
            String nombre = FileUtils.getBasename(acceso.getName());
            String[] unidad = unidadDe(contenedor, exe);
            if (unidad == null) return R.string.elige_carpeta_interna;
            String dentro = exe.getAbsolutePath().substring(unidad[1].length()).replaceFirst("^/+", "");
            int barra = dentro.lastIndexOf('/');
            String prefijo = "/home/" + contenedor.getRootDir().getName() + "/.wine";
            String carpetaWine = prefijo + "/dosdevices/" + unidad[0].toLowerCase(java.util.Locale.ROOT) + ":"
                    + (barra > 0 ? "/" + dentro.substring(0, barra) : "");
            String contenido = "[Desktop Entry]\nName=" + nombre
                    + "\nExec=env WINEPREFIX=\"" + prefijo + "\" wine "
                    + StringUtils.escapeFileDOSPath(unidad[0].toUpperCase(java.util.Locale.ROOT) + ":\\" + dentro.replace('/', '\\'))
                    + "\nType=Application\nPath=" + carpetaWine
                    + "\nIcon=" + nombre + "\ncontainer_id=" + contenedor.id + "\n";
            if (!Shortcut.writeDesktopFileWithBackup(acceso, contenido)) return R.string.juego_no_agregado;

            File iconos = contenedor.getIconsDir(64);
            if (iconos.isDirectory() || iconos.mkdirs()) ExeIconExtractor.extractIcon(exe, new File(iconos, nombre + ".png"));
            Shortcut juego = new Shortcut(contenedor, acceso);
            Controles.para(Motor.de(exe)).aplicar(juego);
            Ajustes.aplicar(juego, Modo.EQUILIBRADO, 0);
            ShortcutArtworkManager.setMode(juego, ShortcutArtworkManager.MODE_EXE);
            return 0;
        }
        catch (RuntimeException error) {
            Log.e(TAG, "No se pudo agregar " + exe, error);
            return R.string.juego_no_agregado;
        }
    }

    /** La unidad de Windows (letra y carpeta) que más de cerca contiene el archivo. */
    private static String[] unidadDe(Container contenedor, File archivo) {
        String ruta = archivo.getAbsolutePath();
        String[] mejor = null;
        for (String[] unidad : contenedor.drivesIterator()) {
            String base = unidad[1].endsWith("/") ? unidad[1].substring(0, unidad[1].length() - 1) : unidad[1];
            if (ruta.startsWith(base + "/") && (mejor == null || base.length() > mejor[1].length())) mejor = new String[]{unidad[0], base};
        }
        return mejor;
    }

    // ---- Un juego ----

    private void jugar(Shortcut juego) {
        File exe = juego.resolveExecutableFile();
        if (exe != null && !exe.isFile()) { mensaje(R.string.carpeta_ya_no_esta); return; }
        Intent abrir = new Intent(requireActivity(), XServerDisplayActivity.class);
        abrir.putExtra("container_id", juego.container.id);
        abrir.putExtra("shortcut_path", juego.file.getPath());
        abrir.putExtra("shortcut_name", juego.name);
        abrir.putExtra("disableXinput", juego.getExtra("disableXinput", "0"));
        startActivity(abrir);
    }

    private void opciones(Shortcut juego) {
        String[] filas = {getString(R.string.jugar),
                getString(R.string.modo_actual, getString(Modo.de(juego).nombre)),
                getString(R.string.controles_actual, getString(Controles.de(juego).nombre)),
                getString(R.string.configuracion_actual, configuracion(Ajustes.intento(juego))),
                getString(R.string.buscar_fps),
                getString(R.string.quitar_de_lista)};
        new AlertDialog.Builder(requireActivity()).setTitle(juego.name).setItems(filas, (d, i) -> {
            if (i == 0) jugar(juego);
            else if (i == 1) elegirModo(juego);
            else if (i == 2) elegirControles(juego);
            else if (i == 3) elegirConfiguracion(juego);
            else if (i == 4) buscarFps(juego);
            else confirmarQuitar(juego);
        }).show();
    }

    private String configuracion(int intento) {
        return intento == 0 ? getString(R.string.configuracion_recomendada) : getString(R.string.configuracion_otra, intento + 1);
    }

    private void elegirModo(Shortcut juego) {
        Modo[] modos = Modo.values();
        String[] filas = new String[modos.length];
        for (int i = 0; i < modos.length; i++) filas[i] = getString(modos[i].nombre) + "\n" + getString(modos[i].ayuda);
        new AlertDialog.Builder(requireActivity()).setTitle(juego.name)
                .setSingleChoiceItems(filas, Modo.de(juego).ordinal(), (d, i) -> {
                    d.dismiss();
                    guardar(() -> Ajustes.aplicar(juego, modos[i], Ajustes.intento(juego)));
                }).show();
    }

    private void elegirControles(Shortcut juego) {
        Controles[] todos = Controles.values();
        String[] filas = new String[todos.length];
        for (int i = 0; i < todos.length; i++) filas[i] = getString(todos[i].nombre);
        new AlertDialog.Builder(requireActivity()).setTitle(juego.name)
                .setSingleChoiceItems(filas, Controles.de(juego).ordinal(), (d, i) -> {
                    d.dismiss();
                    guardar(() -> todos[i].aplicar(juego));
                }).show();
    }

    private void elegirConfiguracion(Shortcut juego) {
        TRABAJO.execute(() -> {
            int total = Ajustes.plan(juego).size();
            principal.post(() -> {
                if (!isAdded()) return;
                String[] filas = new String[total];
                for (int i = 0; i < total; i++) filas[i] = configuracion(i);
                new AlertDialog.Builder(requireActivity()).setTitle(R.string.configuracion_ayuda)
                        .setSingleChoiceItems(filas, Math.min(Ajustes.intento(juego), total - 1), (d, i) -> {
                            d.dismiss();
                            guardar(() -> Ajustes.aplicar(juego, Modo.de(juego), i));
                        }).show();
            });
        });
    }

    private void guardar(BooleanSupplier cambio) {
        TRABAJO.execute(() -> {
            boolean listo = cambio.getAsBoolean();
            principal.post(() -> {
                if (!isAdded()) return;
                if (!listo) aviso(R.string.ajustes_no_guardados);
                cargar();
            });
        });
    }

    private void confirmarQuitar(Shortcut juego) {
        new AlertDialog.Builder(requireActivity()).setMessage(getString(R.string.quitar_confirmar, juego.name))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.quitar_de_lista, (d, i) -> {
                    // Solo el acceso y lo que la app generó: nunca la carpeta del juego.
                    borrar(juego.file);
                    borrar(Shortcut.getDataBackupFile(juego.file));
                    borrar(juego.iconFile);
                    cargar();
                }).show();
    }

    private static void borrar(File archivo) {
        if (archivo != null && archivo.isFile() && !archivo.delete()) Log.w(TAG, "No se pudo borrar " + archivo);
    }

    // ---- Piezas de la pantalla ----

    private void aviso(int texto) { Toast.makeText(requireContext(), texto, Toast.LENGTH_LONG).show(); }

    private void mensaje(int texto) {
        new AlertDialog.Builder(requireActivity()).setMessage(texto).setPositiveButton(android.R.string.ok, null).show();
    }

    private int dp(int valor) { return Math.round(valor * getResources().getDisplayMetrics().density); }

    private TextView texto(int tamano, boolean fuerte) {
        TextView vista = new TextView(requireContext());
        vista.setTextSize(tamano);
        vista.setTextColor(oscuro ? 0xFFF2F2F5 : 0xFF1B1B1F);
        if (fuerte) vista.setTypeface(Typeface.DEFAULT_BOLD);
        return vista;
    }

    private final class Adaptador extends RecyclerView.Adapter<Tarjeta> {
        @NonNull @Override public Tarjeta onCreateViewHolder(@NonNull ViewGroup padre, int tipo) { return new Tarjeta(); }
        @Override public void onBindViewHolder(@NonNull Tarjeta tarjeta, int lugar) { tarjeta.mostrar(juegos.get(lugar)); }
        @Override public int getItemCount() { return juegos.size(); }
    }

    private final class Tarjeta extends RecyclerView.ViewHolder {
        private final ImageView imagen = new ImageView(requireContext());
        private final TextView nombre = texto(16, true);
        private final TextView modo = texto(13, false);
        private final Button jugar = new Button(requireContext());

        Tarjeta() {
            super(new LinearLayout(requireContext()));
            LinearLayout caja = (LinearLayout) itemView;
            caja.setOrientation(LinearLayout.VERTICAL);
            caja.setPadding(dp(10), dp(10), dp(10), dp(10));
            GradientDrawable fondo = new GradientDrawable();
            fondo.setCornerRadius(dp(16));
            fondo.setColor(oscuro ? 0xFF24242B : 0xFFF0F0F5);
            caja.setBackground(fondo);
            RecyclerView.LayoutParams medidas = new RecyclerView.LayoutParams(-1, -2);
            medidas.setMargins(dp(6), dp(6), dp(6), dp(6));
            caja.setLayoutParams(medidas);
            imagen.setScaleType(ImageView.ScaleType.FIT_CENTER);
            caja.addView(imagen, new LinearLayout.LayoutParams(-1, dp(110)));
            nombre.setMaxLines(1);
            nombre.setEllipsize(TextUtils.TruncateAt.END);
            nombre.setPadding(0, dp(8), 0, 0);
            caja.addView(nombre);
            modo.setAlpha(.7f);
            caja.addView(modo);
            jugar.setText(R.string.jugar);
            jugar.setAllCaps(false);
            jugar.setTextSize(16);
            caja.addView(jugar, new LinearLayout.LayoutParams(-1, dp(48)));
        }

        void mostrar(Shortcut juego) {
            Bitmap portada = juego.getCoverArt() != null ? juego.getCoverArt() : juego.icon;
            if (portada != null) imagen.setImageBitmap(portada); else imagen.setImageResource(R.drawable.icon_gamepad);
            nombre.setText(juego.name);
            String fps = juego.getExtra("fpsSencillo");
            String linea = getString(R.string.modo_actual, getString(Modo.de(juego).nombre));
            modo.setText(fps.isEmpty() ? linea : linea + " · " + fps + " FPS");
            jugar.setOnClickListener(v -> jugar(juego));
            itemView.setOnClickListener(v -> opciones(juego));
        }
    }
}
