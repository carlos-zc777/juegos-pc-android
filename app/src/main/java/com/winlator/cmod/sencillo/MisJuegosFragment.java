package com.winlator.cmod.sencillo;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.DocumentsContract;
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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * La pantalla principal: juegos, un botón para agregar y otro para jugar.
 * El contenedor, los drivers y lo demás se eligen solos; siguen estando en el
 * menú para quien los quiera.
 */
public class MisJuegosFragment extends Fragment {
    private static final int ELEGIR_CARPETA = 7301;
    private static final String TAG = "MisJuegos";
    private static final ExecutorService TRABAJO = Executors.newSingleThreadExecutor(r -> new Thread(r, "MisJuegos"));

    private final Handler principal = new Handler(Looper.getMainLooper());
    private final List<Shortcut> juegos = new ArrayList<>();
    private Adaptador adaptador;
    private TextView vacio;
    private boolean oscuro;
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
        agregar.setOnClickListener(v -> elegirCarpeta());
        raiz.addView(agregar, new LinearLayout.LayoutParams(-1, dp(56)));
        return raiz;
    }

    @Override
    public void onResume() {
        super.onResume();
        MainActivity.setTabTitle(requireActivity(), getString(R.string.mis_juegos));
        cargar();
    }

    private void cargar() {
        Context app = requireContext().getApplicationContext();
        int esta = ++carga;
        TRABAJO.execute(() -> {
            List<Shortcut> leidos = new ArrayList<>();
            try {
                if (ImageFs.find(app).isValid()) leidos.addAll(new ContainerManager(app).loadShortcuts());
            }
            catch (RuntimeException error) { Log.e(TAG, "No se pudo leer la lista", error); }
            principal.post(() -> {
                if (!isAdded() || esta != carga) return;
                juegos.clear();
                juegos.addAll(leidos);
                adaptador.notifyDataSetChanged();
                vacio.setVisibility(juegos.isEmpty() ? View.VISIBLE : View.GONE);
            });
        });
    }

    // ---- Agregar un juego ----

    private void elegirCarpeta() {
        if (!ImageFs.find(requireContext()).isValid()) { aviso(R.string.espera_instalacion); return; }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
            aviso(R.string.falta_permiso_archivos);
            try {
                startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:" + requireContext().getPackageName())));
            }
            catch (ActivityNotFoundException error) { Log.w(TAG, "Sin pantalla de permisos", error); }
            return;
        }
        Intent elegir = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        // Casi siempre el juego está en Descargas: se empieza ahí.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            elegir.putExtra(DocumentsContract.EXTRA_INITIAL_URI, DocumentsContract.buildDocumentUri(
                    "com.android.externalstorage.documents", "primary:" + Environment.DIRECTORY_DOWNLOADS));
        }
        try { startActivityForResult(elegir, ELEGIR_CARPETA); }
        catch (ActivityNotFoundException error) { aviso(R.string.juego_no_agregado); }
    }

    @Override
    public void onActivityResult(int pedido, int resultado, @Nullable Intent datos) {
        super.onActivityResult(pedido, resultado, datos);
        if (pedido != ELEGIR_CARPETA || resultado != Activity.RESULT_OK || datos == null || datos.getData() == null) return;
        File carpeta = carpetaDe(datos.getData());
        if (carpeta == null) { aviso(R.string.elige_carpeta_interna); return; }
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
            Modo.EQUILIBRADO.aplicar(juego);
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
                getString(R.string.modo_actual, getString(Modo.de(juego).nombre)), getString(R.string.quitar_de_lista)};
        new AlertDialog.Builder(requireActivity()).setTitle(juego.name).setItems(filas, (d, i) -> {
            if (i == 0) jugar(juego);
            else if (i == 1) elegirModo(juego);
            else confirmarQuitar(juego);
        }).show();
    }

    private void elegirModo(Shortcut juego) {
        Modo[] modos = Modo.values();
        String[] filas = new String[modos.length];
        for (int i = 0; i < modos.length; i++) filas[i] = getString(modos[i].nombre) + "\n" + getString(modos[i].ayuda);
        new AlertDialog.Builder(requireActivity()).setTitle(juego.name)
                .setSingleChoiceItems(filas, Modo.de(juego).ordinal(), (d, i) -> {
                    d.dismiss();
                    if (!modos[i].aplicar(juego)) aviso(R.string.juego_no_agregado);
                    cargar();
                }).show();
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
            modo.setText(getString(R.string.modo_actual, getString(Modo.de(juego).nombre)));
            jugar.setOnClickListener(v -> jugar(juego));
            itemView.setOnClickListener(v -> opciones(juego));
        }
    }
}
