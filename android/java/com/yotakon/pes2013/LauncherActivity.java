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
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Main menu shown before the game: settings, Data Packs and information. */
public class LauncherActivity extends Activity {
  static final String GAME_DIR = "/storage/emulated/0/PES2013Recomp";
  // The folder used up to 0.7.
  private static final String OLD_GAME_DIR = "/storage/emulated/0/PES2013";
  private static final String ASPECT = "letterbox";
  private static final String LAZY = "lazy";
  private static final String SOUND = "sound";
  private static final String VIBRATION = "vibration";
  private static final String PERF = "perf";

  private enum Screen { MENU, GRAPHICS, AUDIO, CONTROLS, PERFORMANCE, DLC, DATA, INFO }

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
  private boolean spanish;
  private Screen screen = Screen.MENU;
  private int focus;
  private int menuFocus;
  private String status = "";
  private volatile boolean importing;
  private MenuView view;

  @Override
  protected void onCreate(Bundle state) {
    super.onCreate(state);
    prefs = getSharedPreferences("launcher", MODE_PRIVATE);
    spanish = Locale.getDefault().getLanguage().equals("es");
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
      status = tr("Renombra la carpeta PES2013 a PES2013Recomp",
          "Rename the PES2013 folder to PES2013Recomp");
      return;
    }
    File from = new File(getExternalFilesDir(null), "pes2013/user");
    File to = new File(game, "user");
    if (!from.isDirectory() || to.exists()) {
      return;
    }
    importing = true;
    status = tr("Moviendo partidas…", "Moving saves…");
    new Thread(() -> {
      File work = new File(game, "user_tmp");
      String result;
      try {
        delete(work);
        copy(from, work);
        if (!work.renameTo(to)) {
          throw new IOException(to.toString());
        }
        result = tr("Partidas copiadas a PES2013Recomp/user", "Saves copied to PES2013Recomp/user");
      } catch (IOException e) {
        result = tr("No se pudieron copiar las partidas: ", "Could not copy the saves: ")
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

  private String tr(String es, String en) {
    return spanish ? es : en;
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
    return new Row(tr("Volver", "Back"), null, this::goBack);
  }

  private void goBack() {
    if (screen != Screen.MENU) {
      screen = Screen.MENU;
      focus = menuFocus;
      status = "";
    } else {
      finishAndRemoveTask();
    }
  }

  private boolean hasAccess() {
    return Environment.isExternalStorageManager();
  }

  private boolean hasGame() {
    return new File(GAME_DIR, "default.xex").isFile();
  }

  private void askAccess() {
    startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
        Uri.parse("package:" + getPackageName())));
  }

  private void startGame() {
    if (importing) {
      status = tr("Espera a que termine la copia.", "Wait for the copy to finish.");
      return;
    }
    if (!hasAccess()) {
      askAccess();
      return;
    }
    if (!hasGame()) {
      status = tr("Falta default.xex en " + GAME_DIR, "default.xex is missing in " + GAME_DIR);
      return;
    }
    List<String> args = new ArrayList<>();
    args.add("--gpu.xenos.present_letterbox=" + flag(ASPECT, true));
    args.add("--gpu.xenos.readback_resolve=" + (flag(LAZY, true) ? "lazy" : "fast"));
    args.add("--apu.mute=" + !flag(SOUND, true));
    args.add("--hid.vibration=" + flag(VIBRATION, true));
    if (flag(PERF, false)) {
      new File(GAME_DIR, "logs").mkdirs();
      args.add("--perf.counters_csv=" + GAME_DIR + "/logs/perf.csv");
      args.add("--perf.gpu_timing=true");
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
      status = tr("No hay paquetes nuevos en PES2013Recomp/dlc", "No new packages in PES2013Recomp/dlc");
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
            throw new IOException(tr("sin espacio libre", "not enough free space"));
          }
          Stfs.extract(pack, work, (at, total) -> show(tr("Instalando ", "Installing ") + number
              + "/" + packs.size() + " · " + at * 100 / Math.max(total, 1) + "%"));
          contentRoot().mkdirs();
          if (!work.renameTo(new File(contentRoot(), pack.getName()))) {
            throw new IOException(tr("no se pudo mover", "could not move"));
          }
          done++;
        }
      } catch (IOException e) {
        error = e.getMessage();
      }
      delete(work);
      importing = false;
      show(error == null ? tr("Instalados: ", "Installed: ") + done : "Error: " + error);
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
    String yes = tr("Sí", "On");
    String no = tr("No", "Off");
    switch (screen) {
      case MENU:
        rows.add(new Row(tr("Iniciar juego", "Start game"), null, this::startGame));
        rows.add(open(tr("Gráficos", "Graphics"), Screen.GRAPHICS));
        rows.add(open(tr("Audio", "Audio"), Screen.AUDIO));
        rows.add(open(tr("Controles", "Controls"), Screen.CONTROLS));
        rows.add(open(tr("Rendimiento", "Performance"), Screen.PERFORMANCE));
        rows.add(open("Data Packs (DLC)", Screen.DLC));
        rows.add(open(tr("Datos", "Data"), Screen.DATA));
        rows.add(open(tr("Información", "About"), Screen.INFO));
        rows.add(new Row(tr("Salir", "Exit"), null, this::finishAndRemoveTask));
        return rows;
      case GRAPHICS:
        rows.add(toggle(tr("Formato", "Aspect"), ASPECT, true,
            tr("Original (franjas)", "Original (bars)"), tr("Estirar", "Stretch")));
        rows.add(toggle(tr("Copia GPU a CPU", "GPU to CPU copy"), LAZY, true,
            tr("Bajo demanda", "On demand"), tr("Completa", "Full")));
        rows.add(text(tr("«Completa» es el modo anterior: úsalo si ves fallos de imagen.",
            "“Full” is the previous mode: use it if the picture breaks.")));
        break;
      case AUDIO:
        rows.add(toggle(tr("Sonido", "Sound"), SOUND, true, yes, no));
        break;
      case CONTROLS:
        rows.add(toggle(tr("Vibración", "Vibration"), VIBRATION, true, yes, no));
        rows.add(text(tr("El mando se usa como el de Xbox 360, botón por botón.",
            "The gamepad maps button for button to the Xbox 360 one.")));
        break;
      case PERFORMANCE:
        rows.add(toggle(tr("Registrar rendimiento", "Record performance"), PERF, false, yes, no));
        rows.add(text(tr("Juega un partido y envía PES2013Recomp/logs/perf.csv y cpu.txt",
            "Play a match and send PES2013Recomp/logs/perf.csv and cpu.txt")));
        break;
      case DLC:
        rows.add(new Row(tr("Instalar paquetes", "Install packages"),
            pendingCount(), this::installPacks));
        rows.add(text(tr("Instalados: ", "Installed: ") + installedPacks()));
        rows.add(text(tr("Copia los Data Packs (archivos sin descomprimir) en PES2013Recomp/dlc",
            "Copy the Data Packs (the package files) into PES2013Recomp/dlc")));
        break;
      case DATA:
        rows.add(new Row(tr("Acceso a archivos", "File access"),
            hasAccess() ? tr("Concedido", "Granted") : tr("Conceder", "Grant"), this::askAccess));
        rows.add(text(tr("Juego: ", "Game: ") + GAME_DIR
            + (hasGame() ? tr(" (correcto)", " (found)") : tr(" (falta default.xex)",
                " (default.xex missing)"))));
        rows.add(text(tr("Partidas y DLC: ", "Saves and DLC: ") + GAME_DIR + "/user"));
        break;
      case INFO:
        rows.add(text("PES 2013 Recomp " + version()));
        rows.add(text(tr("Recompilación estática con ReXGlue SDK (BSD-3), de Tom Clay.",
            "Static recompilation with ReXGlue SDK (BSD-3), by Tom Clay.")));
        rows.add(text(tr("Basado en el trabajo del proyecto Xenia. Entrada y ventana: SDL.",
            "Builds on the Xenia project. Input and window: SDL.")));
        rows.add(text(tr("PES 2013 es de Konami. Se necesita tu propia copia del juego.",
            "PES 2013 belongs to Konami. You need your own copy of the game.")));
        break;
    }
    rows.add(back());
    return rows;
  }

  private String pendingCount() {
    int count = hasAccess() ? pendingPacks().size() : 0;
    return count + tr(" nuevos", " new");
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

  private boolean key(int code) {
    int columns = screen == Screen.MENU ? 2 : 1;
    switch (code) {
      case KeyEvent.KEYCODE_DPAD_UP:
        move(-columns);
        return true;
      case KeyEvent.KEYCODE_DPAD_DOWN:
        move(columns);
        return true;
      case KeyEvent.KEYCODE_DPAD_LEFT:
        if (columns == 2) {
          move(-1);
        }
        return true;
      case KeyEvent.KEYCODE_DPAD_RIGHT:
        if (columns == 2) {
          move(1);
        }
        return true;
      case KeyEvent.KEYCODE_BUTTON_A:
      case KeyEvent.KEYCODE_DPAD_CENTER:
      case KeyEvent.KEYCODE_ENTER:
        activate(rows(), focus);
        return true;
      case KeyEvent.KEYCODE_BUTTON_B:
      case KeyEvent.KEYCODE_BACK:
        goBack();
        view.invalidate();
        return true;
      default:
        return false;
    }
  }

  @Override
  public boolean dispatchKeyEvent(KeyEvent event) {
    if (event.getAction() == KeyEvent.ACTION_DOWN && key(event.getKeyCode())) {
      return true;
    }
    return super.dispatchKeyEvent(event);
  }

  /** The menu, drawn on a 1672x941 canvas scaled to the screen. */
  private final class MenuView extends View {
    private static final float WIDTH = 1672;
    private static final float HEIGHT = 941;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Bitmap photo;
    private final List<RectF> boxes = new ArrayList<>();
    private float scale = 1;
    private float left;
    private float top;
    private int stickX;
    private int stickY;

    MenuView(Context context) {
      super(context);
      int id = getResources().getIdentifier("launcher_bg", "drawable", getPackageName());
      photo = id == 0 ? null : BitmapFactory.decodeResource(getResources(), id);
      setFocusable(true);
      setFocusableInTouchMode(true);
      requestFocus();
    }

    @Override
    protected void onDraw(Canvas canvas) {
      canvas.drawColor(0xFF02060F);
      scale = Math.min(getWidth() / WIDTH, getHeight() / HEIGHT);
      left = (getWidth() - WIDTH * scale) / 2;
      top = (getHeight() - HEIGHT * scale) / 2;
      canvas.save();
      canvas.translate(left, top);
      canvas.scale(scale, scale);
      if (photo != null) {
        paint.setAlpha(255);
        canvas.drawBitmap(photo, null, new RectF(0, 0, WIDTH, HEIGHT), paint);
      }
      paint.setShader(new LinearGradient(660, 0, 980, 0, 0x0002060F, 0xF202060F,
          Shader.TileMode.CLAMP));
      canvas.drawRect(660, 0, WIDTH, HEIGHT, paint);
      paint.setShader(null);

      paint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD_ITALIC));
      paint.setColor(0xFFFFFFFF);
      paint.setTextSize(88);
      canvas.drawText("PES 2013", 900, 130, paint);
      paint.setColor(0xFF35D6F0);
      paint.setTextSize(44);
      canvas.drawText("RECOMP", 1345, 130, paint);
      canvas.drawRect(900, 154, 1632, 160, paint);

      List<Row> rows = rows();
      boxes.clear();
      if (screen == Screen.MENU) {
        for (int i = 0; i < rows.size(); i++) {
          // Start spans both columns, the rest pair up under it.
          RectF box = i == 0 ? new RectF(900, 200, 1632, 332)
              : tile((i - 1) % 2, (i - 1) / 2);
          boxes.add(box);
          drawRow(canvas, rows.get(i), box, i == focus, i == 0 ? 48 : 36);
        }
      } else {
        float y = 200;
        for (int i = 0; i < rows.size(); i++) {
          Row row = rows.get(i);
          if (row.action == null) {
            y = drawWrapped(canvas, row.label, y);
            boxes.add(new RectF());
          } else {
            RectF box = new RectF(900, y, 1632, y + 96);
            boxes.add(box);
            drawRow(canvas, row, box, i == focus, 34);
            y += 112;
          }
        }
      }

      paint.setTypeface(Typeface.SANS_SERIF);
      paint.setTextSize(28);
      paint.setColor(0xFFFFD84D);
      canvas.drawText(status, 900, 880, paint);
      paint.setColor(0xFFB8C7D9);
      canvas.drawText(tr("A: aceptar   B: volver", "A: select   B: back"), 900, 920, paint);
      canvas.restore();
    }

    private RectF tile(int column, int line) {
      float x = 900 + column * 372;
      float y = 350 + line * 118;
      return new RectF(x, y, x + 360, y + 102);
    }

    private void drawRow(Canvas canvas, Row row, RectF box, boolean focused, float size) {
      paint.setColor(focused ? 0xF21AA7D8 : 0xCC0B2444);
      canvas.drawRoundRect(box, 14, 14, paint);
      paint.setStyle(Paint.Style.STROKE);
      paint.setStrokeWidth(focused ? 5 : 2);
      paint.setColor(focused ? 0xFFFFFFFF : 0xFF2F7FC4);
      canvas.drawRoundRect(box, 14, 14, paint);
      paint.setStyle(Paint.Style.FILL);
      paint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
      paint.setColor(0xFFFFFFFF);
      paint.setTextSize(size);
      float baseline = box.centerY() + size * 0.35f;
      canvas.drawText(row.label, box.left + 28, baseline, paint);
      if (row.value != null) {
        paint.setTypeface(Typeface.SANS_SERIF);
        paint.setColor(focused ? 0xFFFFFFFF : 0xFF6FE3FF);
        canvas.drawText(row.value, box.right - 28 - paint.measureText(row.value), baseline, paint);
      }
    }

    private float drawWrapped(Canvas canvas, String value, float y) {
      paint.setTypeface(Typeface.SANS_SERIF);
      paint.setTextSize(30);
      paint.setColor(0xFFDCE7F5);
      int start = 0;
      while (start < value.length()) {
        int end = start + paint.breakText(value, start, value.length(), true, 720, null);
        if (end < value.length()) {
          int space = value.lastIndexOf(' ', end);
          if (space > start) {
            end = space + 1;
          }
        }
        y += 40;
        canvas.drawText(value, start, end, 906, y, paint);
        start = end;
      }
      return y + 24;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
      if (event.getAction() == MotionEvent.ACTION_UP) {
        float x = (event.getX() - left) / scale;
        float y = (event.getY() - top) / scale;
        List<Row> rows = rows();
        for (int i = 0; i < boxes.size(); i++) {
          if (boxes.get(i).contains(x, y)) {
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
