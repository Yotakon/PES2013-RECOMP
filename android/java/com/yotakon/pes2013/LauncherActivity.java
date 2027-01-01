package com.yotakon.pes2013;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import java.io.File;
import java.io.RandomAccessFile;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Main menu shown before the game: settings, Data Packs and information. */
public class LauncherActivity extends Activity {
  static final String GAME_DIR = "/storage/emulated/0/PES2013Recomp";
  // The folder used up to 0.7.
  private static final String OLD_GAME_DIR = "/storage/emulated/0/PES2013";
  private static final String ASPECT = "letterbox";
  private static final String LAZY = "on_demand_copy";
  private static final String SOUND = "sound";
  private static final String VIBRATION = "vibration";
  private static final String PERF = "perf";
  private static final String PROBE = "probe";
  private static final String MATCH = "match_test";
  private static final String MSAA2X = "msaa2x";
  private static final String SPANISH = "spanish";
  private static final String STORAGE = "/storage/emulated/0";

  private enum Screen { MENU, SETTINGS, EDIT, EXTRAS, CREDITS, DATA, CONTROLS }

  // The order of the runtime's hid.pad_map setting.
  private static final String[] PAD = {"A", "B", "X", "Y", "LB", "RB", "LT", "RT", "Back",
      "Start", "L3", "R3", "Arriba", "Abajo", "Izquierda", "Derecha"};
  private static final int[] PAD_KEYS = {KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B,
      KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y, KeyEvent.KEYCODE_BUTTON_L1,
      KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2,
      KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_START,
      KeyEvent.KEYCODE_BUTTON_THUMBL, KeyEvent.KEYCODE_BUTTON_THUMBR, KeyEvent.KEYCODE_DPAD_UP,
      KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT};
  private static final String PAD_MAP = "pad_map";
  private static final String PAD_DEFAULT = "abcdefghijklmnop";

  /** A menu tile or a settings line. Rows without an action are text only. */
  private static final class Row {
    final String label;
    final String value;
    final Runnable action;

    Row(String label, String value, Runnable action) {
      this.label = label;
      this.value = value;
      this.action = action;
    }
  }

  private SharedPreferences prefs;
  private Screen screen = Screen.MENU;
  private int focus;
  private int menuFocus;
  private String status = "";
  private volatile boolean importing;
  // The folder shown by the data screen and the first of its entries on view.
  private File browsed = new File(STORAGE);
  private int firstEntry;
  private MenuView view;
  // The game button waiting for a physical one, or -1.
  private int capturing = -1;

  @Override
  protected void onCreate(Bundle state) {
    super.onCreate(state);
    prefs = getSharedPreferences("launcher", MODE_PRIVATE);
    view = new MenuView(this);
    setContentView(view);
  }

  @Override
  public void onWindowFocusChanged(boolean hasFocus) {
    super.onWindowFocusChanged(hasFocus);
    if (hasFocus) {
      WindowInsetsController insets = getWindow().getInsetsController();
      if (insets != null) {
        insets.hide(WindowInsets.Type.systemBars());
        insets.setSystemBarsBehavior(
            WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
      }
      migrate();
      view.invalidate();
    }
  }

  // Moves what earlier versions left: the game folder, and the saves kept inside Android/data.
  // Saves are copied, so the originals stay until the app is uninstalled.
  private void migrate() {
    if (importing || !hasAccess()) {
      return;
    }
    File game = new File(GAME_DIR);
    File old = new File(OLD_GAME_DIR);
    if (!game.exists() && old.isDirectory() && !old.renameTo(game)) {
      status = "Renombra la carpeta PES2013 a PES2013Recomp";
      return;
    }
    File from = new File(getExternalFilesDir(null), "pes2013/user");
    File to = new File(game, "user");
    if (!from.isDirectory() || to.exists()) {
      return;
    }
    importing = true;
    status = "Moviendo partidas…";
    new Thread(() -> {
      File work = new File(game, "user_tmp");
      String result;
      try {
        delete(work);
        copy(from, work);
        if (!work.renameTo(to)) {
          throw new IOException(to.toString());
        }
        result = "Partidas copiadas a PES2013Recomp/user";
      } catch (IOException e) {
        result = "No se pudieron copiar las partidas: "
            + e.getMessage();
      }
      importing = false;
      show(result);
    }).start();
  }

  private static void copy(File from, File to) throws IOException {
    if (from.isDirectory()) {
      File[] children = from.listFiles();
      if (children == null || (!to.isDirectory() && !to.mkdirs())) {
        throw new IOException(to.toString());
      }
      for (File child : children) {
        copy(child, new File(to, child.getName()));
      }
    } else {
      Files.copy(from.toPath(), to.toPath());
    }
  }

  private boolean flag(String key, boolean fallback) {
    return prefs.getBoolean(key, fallback);
  }

  private Row toggle(String label, String key, boolean fallback, String on, String off) {
    boolean value = flag(key, fallback);
    return new Row(label, value ? on : off,
        () -> prefs.edit().putBoolean(key, !value).apply());
  }

  private Row text(String label) {
    return new Row(label, null, null);
  }

  private Row open(String label, Screen target) {
    return new Row(label, null, () -> {
      menuFocus = focus;
      screen = target;
      focus = 0;
      status = "";
    });
  }

  private Row back() {
    return new Row("Volver", null, this::goBack);
  }

  private void goBack() {
    if (screen == Screen.CONTROLS) {
      screen = Screen.SETTINGS;
      focus = 0;
      status = "";
    } else if (screen != Screen.MENU) {
      screen = Screen.MENU;
      focus = menuFocus;
      status = "";
    } else {
      finishAndRemoveTask();
    }
  }

  private String padMap() {
    String map = prefs.getString(PAD_MAP, PAD_DEFAULT);
    return map.length() == PAD.length ? map : PAD_DEFAULT;
  }

  // Physical button label currently assigned to a game button (0 A, 1 B, ...).
  private String padLabel(int game) {
    int physical = padMap().charAt(game) - 'a';
    return physical >= 0 && physical < PAD.length ? PAD[physical] : PAD[game];
  }

  private int physicalIndex(int keyCode) {
    for (int i = 0; i < PAD_KEYS.length; i++) {
      if (PAD_KEYS[i] == keyCode) {
        return i;
      }
    }
    return -1;
  }

  // Game button (0..15) produced by a physical button in the launcher's pad map.
  private int gameForPhysical(int physical) {
    String map = padMap();
    for (int game = 0; game < map.length(); game++) {
      if (map.charAt(game) - 'a' == physical) {
        return game;
      }
    }
    return -1;
  }

  // One line per game button, with the physical button that gives it.
  private Row binding(int game) {
    int physical = padMap().indexOf('a' + game);
    return new Row(PAD[game], capturing == game ? "..." : PAD[physical], () -> {
      capturing = game;
      status = "Pulsa el botón del mando para " + PAD[game];
    });
  }

  // Swaps, so that every game button keeps exactly one physical button.
  private void assign(int physical) {
    char[] map = padMap().toCharArray();
    int previous = padMap().indexOf('a' + capturing);
    map[previous] = map[physical];
    map[physical] = (char) ('a' + capturing);
    prefs.edit().putString(PAD_MAP, new String(map)).apply();
    endCapture();
  }

  private void endCapture() {
    capturing = -1;
    status = "";
    view.invalidate();
  }

  private boolean hasAccess() {
    return Environment.isExternalStorageManager();
  }

  private boolean hasGame() {
    return gameProblem() == null;
  }

  /** The app was built from the Brazil disc with Title Update 4: null when the folder is ready. */
  private String gameProblem() {
    File game = new File(GAME_DIR);
    File xex = new File(game, "default.xex");
    if (!xex.isFile()) {
      return "Elige la ISO o la carpeta del juego";
    }
    if (GameData.mediaId(xex) != GameData.MEDIA_ID) {
      return "default.xex no es el del disco de Brasil (media ID 5B68C6D5)";
    }
    List<String> missing = GameData.missing(game);
    if (!missing.isEmpty()) {
      return "Faltan " + missing.size() + " archivos del disco, como " + missing.get(0);
    }
    return null;
  }

  // Title Update 4 travels inside the app: the disc does not have it.
  private void installUpdate() throws IOException {
    File update = new File(GAME_DIR, "default.xexp");
    if (update.isFile()) {
      return;
    }
    int id = getResources().getIdentifier("title_update", "raw", getPackageName());
    if (id == 0) {
      throw new IOException("la app no trae la actualización 4");
    }
    File part = new File(GAME_DIR, "default.xexp.part");
    try (InputStream in = getResources().openRawResource(id)) {
      GameData.write(in, part);
    }
    if (!part.renameTo(update)) {
      throw new IOException("no se pudo escribir default.xexp");
    }
  }

  private void openData() {
    if (!hasAccess()) {
      askAccess();
      return;
    }
    if (screen != Screen.DATA) {
      menuFocus = screen == Screen.MENU ? focus : menuFocus;
      screen = Screen.DATA;
    }
    focus = 0;
    firstEntry = 0;
    status = browsed.getPath();
  }

  private void browse(File folder) {
    browsed = folder;
    openData();
  }

  // Internal storage and SD cards, taken from the app's folder on each of them.
  private List<File> volumes() {
    List<File> volumes = new ArrayList<>();
    for (File own : getExternalFilesDirs(null)) {
      if (own != null) {
        int cut = own.getPath().indexOf("/Android/");
        if (cut > 0) {
          volumes.add(new File(own.getPath().substring(0, cut)));
        }
      }
    }
    return volumes;
  }

  private void addData(File picked) {
    if (importing) {
      status = "Espera a que termine la copia.";
      return;
    }
    importing = true;
    status = "Preparando…";
    view.setKeepScreenOn(true);
    new Thread(() -> {
      String result = "Datos listos. Ya puedes iniciar el partido.";
      try {
        File game = new File(GAME_DIR);
        final int[] shown = {-1};
        Stfs.Progress progress = (done, total) -> {
          int percent = (int) (done * 100 / Math.max(total, 1));
          if (percent != shown[0]) {
            shown[0] = percent;
            show("Añadiendo datos… " + percent + "%");
          }
        };
        if (picked.isDirectory()) {
          GameData.fromFolder(picked, game, progress);
        } else {
          GameData.fromIso(picked, game, progress);
        }
        installUpdate();
      } catch (IOException e) {
        result = "Error: " + e.getMessage();
      }
      importing = false;
      show(result);
      runOnUiThread(() -> view.setKeepScreenOn(false));
    }).start();
  }

  // Up to four lines: the folders and ISO images of the browsed folder.
  private void dataRows(List<Row> rows) {
    boolean usable = new File(browsed, "default.xex").isFile();
    List<File> entries = new ArrayList<>();
    boolean top = browsed.getPath().equals("/storage");
    if (top) {
      entries.addAll(volumes());
    } else {
      File[] children = browsed.listFiles(
          f -> !f.getName().startsWith(".")
              && (f.isDirectory() || f.getName().toLowerCase().endsWith(".iso")));
      if (children != null) {
        Arrays.sort(children,
            (a, b) -> a.isDirectory() != b.isDirectory() ? (a.isDirectory() ? 1 : -1)
                : a.getName().compareToIgnoreCase(b.getName()));
        entries.addAll(Arrays.asList(children));
      }
    }
    if (usable) {
      rows.add(new Row("Mover estos datos a PES2013Recomp", null, () -> addData(browsed)));
    }
    if (!top) {
      rows.add(new Row("Subir", null, () -> browse(volumes().contains(browsed)
          ? new File("/storage") : browsed.getParentFile())));
    }
    int page = usable ? 3 : 4;
    final int next = firstEntry + page >= entries.size() ? 0 : firstEntry + page;
    for (int i = firstEntry; i < Math.min(entries.size(), firstEntry + page); i++) {
      File entry = entries.get(i);
      String name = top ? entry.getPath() : entry.getName();
      if (name.length() > 30) {
        name = name.substring(0, 29) + "…";
      }
      boolean folder = entry.isDirectory();
      rows.add(new Row(name, folder ? "›" : "ISO",
          () -> { if (folder) browse(entry); else addData(entry); }));
    }
    if (entries.size() > page) {
      rows.add(new Row("Más", (firstEntry / page + 1) + "/" + (entries.size() + page - 1) / page,
          () -> firstEntry = next));
    }
  }

  private void askAccess() {
    startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
        Uri.parse("package:" + getPackageName())));
  }

  private void startGame() {
    if (importing) {
      status = "Espera a que termine la copia.";
      return;
    }
    if (!hasAccess()) {
      askAccess();
      return;
    }
    if (!hasGame()) {
      String problem = gameProblem();
      openData();
      status = problem;
      return;
    }
    try {
      installUpdate();
    } catch (IOException e) {
      status = e.getMessage();
      return;
    }
    List<String> args = new ArrayList<>();
    // Console language (XLanguage): 5 is Spanish, 9 is Portuguese.
    args.add("--kernel.user_language=" + (flag(SPANISH, true) ? 5 : 9));
    args.add("--gpu.xenos.present_letterbox=" + flag(ASPECT, true));
    args.add("--gpu.xenos.readback_resolve=" + (flag(LAZY, false) ? "lazy" : "fast"));
    args.add("--gpu.xenos.native_2x_msaa=" + flag(MSAA2X, true));
    args.add("--hid.pad_map=" + padMap());
    args.add("--apu.mute=" + !flag(SOUND, true));
    args.add("--hid.vibration=" + flag(VIBRATION, true));
    boolean perf = flag(PERF, true) || flag(MATCH, false);
    if (perf) {
      new File(GAME_DIR, "logs").mkdirs();
      args.add("--perf.counters_csv=" + GAME_DIR + "/logs/perf.csv");
      args.add("--perf.gpu_timing=true");
    }
    // The renderer runs the pixel test while this file exists.
    File probe = new File(GAME_DIR, "logs/sonda");
    if (perf && flag(PROBE, false)) {
      try {
        probe.createNewFile();
      } catch (IOException e) {
        status = e.getMessage();
        return;
      }
    } else {
      probe.delete();
    }
    // Match test: 600 frames of perf counters from the first match main pass, to partido.csv.
    File match = new File(GAME_DIR, "logs/partido");
    if (flag(MATCH, false)) {
      try {
        match.createNewFile();
      } catch (IOException e) {
        status = e.getMessage();
        return;
      }
    } else {
      match.delete();
    }
    Intent game = new Intent().setClassName(getPackageName(), "dev.rexglue.app.ReXActivity");
    game.putExtra("args", args.toArray(new String[0]));
    startActivity(game);
    finish();
  }

  // The content folder the runtime lists for marketplace content of this title.
  private File contentRoot() {
    return new File(GAME_DIR, "user/0000000000000000/4B4E084C/00000002");
  }

  private int installedPacks() {
    File[] packs = contentRoot().listFiles(File::isDirectory);
    return packs == null ? 0 : packs.length;
  }

  private List<File> pendingPacks() {
    List<File> pending = new ArrayList<>();
    File[] files = new File(GAME_DIR, "dlc").listFiles(File::isFile);
    if (files != null) {
      for (File file : files) {
        if (Stfs.isDataPack(file) && !new File(contentRoot(), file.getName()).isDirectory()) {
          pending.add(file);
        }
      }
    }
    return pending;
  }

  private void installPacks() {
    if (importing) {
      return;
    }
    if (!hasAccess()) {
      askAccess();
      return;
    }
    List<File> packs = pendingPacks();
    if (packs.isEmpty()) {
      status = "No hay paquetes nuevos en PES2013Recomp/dlc";
      return;
    }
    importing = true;
    new Thread(() -> {
      int done = 0;
      String error = null;
      // Extracted beside the content folder, so the game never lists a half written package.
      File work = new File(GAME_DIR, "dlc_tmp");
      try {
        for (File pack : packs) {
          delete(work);
          final int number = done + 1;
          if (new File(GAME_DIR).getUsableSpace() < pack.length()) {
            throw new IOException("sin espacio libre");
          }
          Stfs.extract(pack, work, (at, total) -> show("Instalando " + number
              + "/" + packs.size() + " · " + at * 100 / Math.max(total, 1) + "%"));
          contentRoot().mkdirs();
          if (!work.renameTo(new File(contentRoot(), pack.getName()))) {
            throw new IOException("no se pudo mover");
          }
          done++;
        }
      } catch (IOException e) {
        error = e.getMessage();
      }
      delete(work);
      importing = false;
      show(error == null ? "Instalados: " + done : "Error: " + error);
    }).start();
  }

  private void show(String message) {
    runOnUiThread(() -> {
      status = message;
      view.invalidate();
    });
  }

  private static void delete(File file) {
    File[] children = file.listFiles();
    if (children != null) {
      for (File child : children) {
        delete(child);
      }
    }
    file.delete();
  }

  private List<Row> rows() {
    List<Row> rows = new ArrayList<>();
    switch (screen) {
      case MENU:
        // In the order of the tile images, two per line.
        rows.add(new Row("Iniciar partido", null, this::startGame));
        rows.add(open("Configuraciones", Screen.SETTINGS));
        rows.add(open("Editar", Screen.EDIT));
        rows.add(open("Extras", Screen.EXTRAS));
        rows.add(open("Créditos", Screen.CREDITS));
        rows.add(new Row("Salir", null, this::finishAndRemoveTask));
        return rows;
      case SETTINGS:
        rows.add(toggle("Idioma", SPANISH, true, "Español", "Português"));
        rows.add(toggle("Formato", ASPECT, true,
            "Original (franjas)", "Estirar"));
        rows.add(toggle("Copia GPU a CPU", LAZY, false,
            "Bajo demanda", "Completa"));
        rows.add(toggle("Sonido", SOUND, true, "Sí", "No"));
        rows.add(toggle("Vibración", VIBRATION, true, "Sí", "No"));
        rows.add(toggle("Registrar rendimiento", PERF, true, "Sí", "No"));
        rows.add(toggle("Prueba de píxeles", PROBE, false, "Sí", "No"));
        rows.add(toggle("Prueba de partido (600 cuadros)", MATCH, false, "Sí", "No"));
        rows.add(toggle("MSAA 2x nativo", MSAA2X, true, "Sí", "No"));
        rows.add(new Row("Controles", null, () -> {
          screen = Screen.CONTROLS;
          focus = 0;
          status = "";
        }));
        break;
      case CONTROLS:
        for (int i = 0; i < PAD.length; i++) {
          rows.add(binding(i));
        }
        rows.add(new Row("Restablecer", null, () -> prefs.edit().remove(PAD_MAP).apply()));
        break;
      case DATA:
        dataRows(rows);
        break;
      case EDIT:
        rows.add(new Row("Instalar Data Packs", pendingCount(), this::installPacks));
        rows.add(text("Instalados: " + installedPacks()));
        rows.add(text("Copia los paquetes (sin descomprimir) en PES2013Recomp/dlc"));
        break;
      case EXTRAS:
        rows.add(new Row("Añadir datos del juego", null, this::openData));
        rows.add(new Row("Acceso a archivos",
            hasAccess() ? "Concedido" : "Conceder", this::askAccess));
        rows.add(text("Juego: " + GAME_DIR
            + (hasGame() ? " (correcto)" : " (incompleto)")));
        rows.add(text("Partidas y DLC: " + GAME_DIR + "/user"));
        rows.add(text("Rendimiento: con la prueba de partido activada, entra a un partido y envía logs/partido.csv, logs/passes.csv y logs/perf.csv"));
        break;
      case CREDITS:
        rows.add(text("PES 2013 Recomp " + version()));
        rows.add(text("Recompilación estática con ReXGlue SDK (BSD-3), de Tom Clay."));
        rows.add(text("Basado en el trabajo del proyecto Xenia. Entrada y ventana: SDL."));
        rows.add(text("PES 2013 es de Konami. Se necesita tu propia copia del juego."));
        break;
    }
    rows.add(back());
    return rows;
  }

  private String pendingCount() {
    int count = hasAccess() ? pendingPacks().size() : 0;
    return count + " nuevos";
  }

  private String version() {
    try {
      return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
    } catch (android.content.pm.PackageManager.NameNotFoundException e) {
      return "";
    }
  }

  private void activate(List<Row> rows, int index) {
    if (index >= 0 && index < rows.size() && rows.get(index).action != null) {
      focus = index;
      rows.get(index).action.run();
      view.invalidate();
    }
  }

  /** Moves the focus to the next row with an action. */
  private void move(int step) {
    List<Row> rows = rows();
    for (int next = focus + step; next >= 0 && next < rows.size(); next += Integer.signum(step)) {
      if (rows.get(next).action != null) {
        focus = next;
        break;
      }
    }
    view.invalidate();
  }

  private boolean gameKey(int game) {
    int columns = screen == Screen.MENU || screen == Screen.CONTROLS ? 2 : 1;
    switch (game) {
      case 12:  // game D-pad up
        move(-columns);
        return true;
      case 13:  // game D-pad down
        move(columns);
        return true;
      case 14:  // game D-pad left
        if (columns > 1) {
          move(-1);
        }
        return true;
      case 15:  // game D-pad right
        if (columns > 1) {
          move(1);
        }
        return true;
      case 0:   // game A
        activate(rows(), focus);
        return true;
      case 1:   // game B
        goBack();
        view.invalidate();
        return true;
      default:
        return false;
    }
  }

  private boolean key(int code) {
    if (code == KeyEvent.KEYCODE_BACK) {
      goBack();
      view.invalidate();
      return true;
    }
    if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) {
      activate(rows(), focus);
      return true;
    }
    int physical = physicalIndex(code);
    if (physical >= 0) {
      int game = gameForPhysical(physical);
      return game >= 0 && gameKey(game);
    }
    return false;
  }

  @Override
  public boolean dispatchKeyEvent(KeyEvent event) {
    if (capturing >= 0) {
      if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
        for (int i = 0; i < PAD_KEYS.length; i++) {
          if (PAD_KEYS[i] == event.getKeyCode()) {
            assign(i);
            return true;
          }
        }
        if (event.getKeyCode() == KeyEvent.KEYCODE_BACK) {
          endCapture();
        }
      }
      return true;
    }
    if (event.getAction() == KeyEvent.ACTION_DOWN && key(event.getKeyCode())) {
      return true;
    }
    return super.dispatchKeyEvent(event);
  }

  /**
   * The menu, laid out on the 1672x941 canvas and with icons in the style of the PES 2011 Recomp
   * launcher. The menu stays on the left and the stadium picture fills any screen shape, with the
   * player on the right.
   */
  private final class MenuView extends View {
    private static final float WIDTH = 1672;
    private static final float HEIGHT = 941;
    private static final float TILE_WIDTH = 250;
    private static final float TILE_HEIGHT = 168;
    // The part of the picture left of the player and the ball, as a share of its width.
    private static final float CROWD = 0.47f;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Bitmap photo;
    private final Bitmap logo;
    private static final float VIEW_TOP = 214;
    private static final float VIEW_BOTTOM = 850;
    private final List<RectF> boxes = new ArrayList<>();
    private float scale = 1;
    private float top;
    private int stickX;
    private int stickY;
    private float listScroll;
    private float maxScroll;
    private Screen lastScreen;
    private float touchDownY;
    private float touchStartScroll;
    private boolean dragging;

    private Bitmap image(String name) {
      int id = getResources().getIdentifier(name, "drawable", getPackageName());
      return id == 0 ? null : BitmapFactory.decodeResource(getResources(), id);
    }

    private void draw(Canvas canvas, Bitmap bitmap, RectF box) {
      if (bitmap != null) {
        paint.setAlpha(255);
        canvas.drawBitmap(bitmap, null, box, paint);
      }
    }

    MenuView(Context context) {
      super(context);
      photo = image("launcher_bg");
      logo = image("launcher_logo");
      setFocusable(true);
      setFocusableInTouchMode(true);
      requestFocus();
    }

    private float wrappedHeight(String value) {
      paint.setTypeface(Typeface.SANS_SERIF);
      paint.setTextSize(30);
      int start = 0;
      int lines = 0;
      while (start < value.length()) {
        int end = start + paint.breakText(value, start, value.length(), true, 748, null);
        if (end < value.length()) {
          int space = value.lastIndexOf(' ', end);
          if (space > start) {
            end = space + 1;
          }
        }
        start = end;
        lines++;
      }
      return lines * 40 + 26;
    }

    private void layoutRows(List<Row> rows) {
      boxes.clear();
      if (screen == Screen.MENU) {
        for (int i = 0; i < rows.size(); i++) {
          float x = 36 + (i % 2) * (TILE_WIDTH + 14);
          float y = 252 + (i / 2) * (TILE_HEIGHT + 14);
          boxes.add(new RectF(x, y, x + TILE_WIDTH, y + TILE_HEIGHT));
        }
      } else if (screen == Screen.CONTROLS) {
        for (int i = 0; i < rows.size(); i++) {
          float x = 36 + (i % 2) * 400;
          float y = 230 + (i / 2) * 68;
          boxes.add(new RectF(x, y, x + 386, y + 58));
        }
      } else {
        float y = 236;
        for (int i = 0; i < rows.size(); i++) {
          Row row = rows.get(i);
          if (row.action == null) {
            boxes.add(new RectF());
            y += wrappedHeight(row.label);
          } else {
            boxes.add(new RectF(36, y, 822, y + 74));
            y += 84;
          }
        }
      }
    }

    @Override
    protected void onDraw(Canvas canvas) {
      canvas.drawColor(0xFF02060F);
      scale = Math.min(getWidth() / WIDTH, getHeight() / HEIGHT);
      float wide = getWidth() / scale;
      float tall = getHeight() / scale;
      top = (tall - HEIGHT) / 2 * scale;
      canvas.save();
      canvas.scale(scale, scale);
      drawBackground(canvas, wide, tall);
      canvas.translate(0, (tall - HEIGHT) / 2);
      draw(canvas, logo, new RectF(33, 36, 553, 206));

      List<Row> rows = rows();
      if (lastScreen != screen) {
        lastScreen = screen;
        listScroll = 0;
      }
      layoutRows(rows);
      if (screen != Screen.MENU) {
        float contentBottom = 236;
        for (int i = 0; i < rows.size(); i++) {
          Row row = rows.get(i);
          contentBottom = row.action == null ? contentBottom + wrappedHeight(row.label)
              : contentBottom + 84;
        }
        maxScroll = Math.max(0, contentBottom - VIEW_BOTTOM);
        listScroll = Math.max(0, Math.min(listScroll, maxScroll));
        if (focus >= 0 && focus < boxes.size() && !boxes.get(focus).isEmpty()) {
          RectF focused = boxes.get(focus);
          if (focused.top < VIEW_TOP + listScroll) {
            listScroll = Math.max(0, focused.top - VIEW_TOP);
          }
          if (focused.bottom > VIEW_BOTTOM + listScroll) {
            listScroll = Math.min(maxScroll, focused.bottom - VIEW_BOTTOM);
          }
        }
      } else {
        maxScroll = 0;
        listScroll = 0;
      }

      canvas.save();
      if (screen != Screen.MENU) {
        canvas.clipRect(0, VIEW_TOP, WIDTH, VIEW_BOTTOM);
        canvas.translate(0, -listScroll);
      }
      if (screen == Screen.MENU) {
        for (int i = 0; i < rows.size(); i++) {
          drawTile(canvas, i, rows.get(i).label, boxes.get(i));
        }
        glow(canvas, boxes.get(focus), 30);
      } else if (screen == Screen.CONTROLS) {
        for (int i = 0; i < rows.size(); i++) {
          drawRow(canvas, rows.get(i), boxes.get(i), i == focus);
        }
      } else {
        float y = 236;
        for (int i = 0; i < rows.size(); i++) {
          Row row = rows.get(i);
          if (row.action == null) {
            y = drawWrapped(canvas, row.label, y);
          } else {
            drawRow(canvas, row, boxes.get(i), i == focus);
            y += 84;
          }
        }
      }
      canvas.restore();

      if (screen != Screen.MENU && maxScroll > 0) {
        float track = VIEW_BOTTOM - VIEW_TOP;
        float total = track + maxScroll;
        float thumb = Math.max(42, track * track / total);
        float pos = VIEW_TOP + (track - thumb) * (listScroll / maxScroll);
        paint.setColor(0x553F5E8C);
        canvas.drawRoundRect(new RectF(856, VIEW_TOP, 866, VIEW_BOTTOM), 5, 5, paint);
        paint.setColor(0xCC6FB6FF);
        canvas.drawRoundRect(new RectF(854, pos, 868, pos + thumb), 7, 7, paint);
      }

      paint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD_ITALIC));
      paint.setTextSize(26);
      paint.setColor(0xFFFFD84D);
      canvas.drawText(status, 40, 872, paint);
      paint.setTypeface(Typeface.SANS_SERIF);
      paint.setTextSize(22);
      paint.setColor(0xFFC4CAD6);
      canvas.drawText("Confirmar", 92, 917, paint);
      canvas.drawText("Atrás", 256, 917, paint);
      XboxButton.draw(canvas, paint, padLabel(0), 70, 909, 14);
      XboxButton.draw(canvas, paint, padLabel(1), 234, 909, 14);
      canvas.restore();
    }

    // Fills the screen: the picture at full height against the right edge and, on screens wider
    // than it, its crowd side mirrored back and forth to the left edge.
    private void drawBackground(Canvas canvas, float wide, float tall) {
      if (photo == null) {
        return;
      }
      float width = tall * photo.getWidth() / photo.getHeight();
      float x = wide - width;
      draw(canvas, photo, new RectF(x, 0, wide, tall));
      Rect crowd = new Rect(0, 0, (int) (photo.getWidth() * CROWD), photo.getHeight());
      float strip = width * crowd.right / photo.getWidth();
      for (boolean mirrored = true; x > 0; mirrored = !mirrored) {
        x -= strip;
        canvas.save();
        if (mirrored) {
          canvas.translate(2 * x + strip, 0);
          canvas.scale(-1, 1);
        }
        canvas.drawBitmap(photo, crowd, new RectF(x, 0, x + strip + 1, tall), paint);
        canvas.restore();
      }
      // Darkens the left side behind the logo and the menu.
      paint.setShader(new LinearGradient(822, 0, 1100, 0, 0xB0020817, 0x00020817,
          Shader.TileMode.CLAMP));
      canvas.drawRect(0, 0, 1100, tall, paint);
      paint.setShader(null);
    }

    // A rounded dark card with the icon above the name. The tiles follow MenuIcon's order.
    private void drawTile(Canvas canvas, int icon, String label, RectF box) {
      int card = 0xFF141E36;
      paint.setColor(card);
      canvas.drawRoundRect(box, 30, 30, paint);
      paint.setStyle(Paint.Style.STROKE);
      paint.setStrokeWidth(2);
      paint.setColor(0xFF6E7F9C);
      canvas.drawRoundRect(box, 30, 30, paint);
      paint.setStyle(Paint.Style.FILL);
      MenuIcon.draw(canvas, paint, icon, box.centerX(), box.top + 66, card);
      paint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
      paint.setTextSize(27);
      paint.setColor(0xFFFFFFFF);
      paint.setTextAlign(Paint.Align.CENTER);
      canvas.drawText(label, box.centerX(), box.bottom - 24, paint);
      paint.setTextAlign(Paint.Align.LEFT);
    }

    // The blue frame of the selected tile.
    private void glow(Canvas canvas, RectF box, float corner) {
      paint.setStyle(Paint.Style.STROKE);
      int[][] layers = {{22, 0x30177BFF}, {15, 0x66177BFF}, {9, 0xFF1F6BFF}, {3, 0xFFE4F4FF}};
      for (int[] layer : layers) {
        paint.setStrokeWidth(layer[0]);
        paint.setColor(layer[1]);
        canvas.drawRoundRect(box, corner, corner, paint);
      }
      paint.setStyle(Paint.Style.FILL);
    }

    private void drawRow(Canvas canvas, Row row, RectF box, boolean focused) {
      paint.setColor(focused ? 0xFF0B3FC4 : 0xF00A1122);
      canvas.drawRoundRect(box, 9, 9, paint);
      if (focused) {
        glow(canvas, box, 14);
      } else {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3);
        paint.setColor(0xFF9EB0C4);
        canvas.drawRoundRect(box, 9, 9, paint);
        paint.setStyle(Paint.Style.FILL);
      }
      paint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD_ITALIC));
      paint.setColor(0xFFFFFFFF);
      paint.setTextSize(36);
      float baseline = box.centerY() + 13;
      if (screen == Screen.CONTROLS) {
        paint.setTextSize(26);
        baseline = box.centerY() + 9;
      }
      canvas.drawText(row.label.toUpperCase(), box.left + 30, baseline, paint);
      if (row.value != null) {
        paint.setColor(focused ? 0xFFFFFFFF : 0xFF6FB6FF);
        canvas.drawText(row.value, box.right - 30 - paint.measureText(row.value), baseline, paint);
      }
    }

    private float drawWrapped(Canvas canvas, String value, float y) {
      paint.setTypeface(Typeface.SANS_SERIF);
      paint.setTextSize(30);
      paint.setColor(0xFFDCE7F5);
      int start = 0;
      while (start < value.length()) {
        int end = start + paint.breakText(value, start, value.length(), true, 748, null);
        if (end < value.length()) {
          int space = value.lastIndexOf(' ', end);
          if (space > start) {
            end = space + 1;
          }
        }
        y += 40;
        canvas.drawText(value, start, end, 46, y, paint);
        start = end;
      }
      return y + 26;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
      float x = event.getX() / scale;
      float y = (event.getY() - top) / scale;
      if (event.getAction() == MotionEvent.ACTION_DOWN) {
        touchDownY = y;
        touchStartScroll = listScroll;
        dragging = false;
        return true;
      }
      if (event.getAction() == MotionEvent.ACTION_MOVE && screen != Screen.MENU && capturing < 0) {
        float dy = touchDownY - y;
        if (Math.abs(dy) > 12) {
          dragging = true;
        }
        if (dragging) {
          listScroll = Math.max(0, Math.min(maxScroll, touchStartScroll + dy));
          invalidate();
        }
        return true;
      }
      if (event.getAction() == MotionEvent.ACTION_UP) {
        if (dragging) {
          dragging = false;
          return true;
        }
        if (capturing >= 0) {
          endCapture();
          return true;
        }
        if (screen != Screen.MENU && (y < VIEW_TOP || y > VIEW_BOTTOM)) {
          return true;
        }
        float contentY = screen == Screen.MENU ? y : y + listScroll;
        List<Row> rows = rows();
        for (int i = 0; i < boxes.size(); i++) {
          if (boxes.get(i).contains(x, contentY)) {
            activate(rows, i);
            break;
          }
        }
      }
      return true;
    }

    // Left stick and hat, one step per push.
    @Override
    public boolean onGenericMotionEvent(MotionEvent event) {
      float x = event.getAxisValue(MotionEvent.AXIS_HAT_X) + event.getAxisValue(MotionEvent.AXIS_X);
      float y = event.getAxisValue(MotionEvent.AXIS_HAT_Y) + event.getAxisValue(MotionEvent.AXIS_Y);
      int newX = x > 0.5f ? 1 : x < -0.5f ? -1 : 0;
      int newY = y > 0.5f ? 1 : y < -0.5f ? -1 : 0;
      if (capturing >= 0) {
        // Triggers and the d-pad arrive as axes on most pads.
        float hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X);
        float hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y);
        if (Math.max(event.getAxisValue(MotionEvent.AXIS_LTRIGGER),
            event.getAxisValue(MotionEvent.AXIS_BRAKE)) > 0.5f) {
          assign(6);
        } else if (Math.max(event.getAxisValue(MotionEvent.AXIS_RTRIGGER),
            event.getAxisValue(MotionEvent.AXIS_GAS)) > 0.5f) {
          assign(7);
        } else if (hatY != 0) {
          assign(hatY < 0 ? 12 : 13);
        } else if (hatX != 0) {
          assign(hatX < 0 ? 14 : 15);
        }
        stickX = newX;
        stickY = newY;
        return true;
      }
      if (newX != stickX && newX != 0) {
        key(newX > 0 ? KeyEvent.KEYCODE_DPAD_RIGHT : KeyEvent.KEYCODE_DPAD_LEFT);
      }
      if (newY != stickY && newY != 0) {
        key(newY > 0 ? KeyEvent.KEYCODE_DPAD_DOWN : KeyEvent.KEYCODE_DPAD_UP);
      }
      stickX = newX;
      stickY = newY;
      return true;
    }
  }
}
