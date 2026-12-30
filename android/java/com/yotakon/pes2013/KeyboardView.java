package com.yotakon.pes2013;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** Full screen keyboard for the game's text boxes, for gamepad and touch. */
public class KeyboardView extends View {
  /** Receives the entered text, or null when the player cancels. */
  public interface Listener {
    void done(String text);
  }

  private static final float WIDTH = 1280, HEIGHT = 720;
  private static final String[] ROWS = {"1234567890", "QWERTYUIOP", "ASDFGHJKLÑ", "ZXCVBNM.-_"};
  private static final String SHIFT = "Mayús", SPACE = "Espacio", DELETE = "Borrar",
      CANCEL = "Cancelar", ACCEPT = "Aceptar";

  private static final class Key {
    final String label;
    final int row;
    final RectF box;

    Key(String label, int row, float x, float y, float width) {
      this.label = label;
      this.row = row;
      this.box = new RectF(x, y, x + width, y + 78);
    }
  }

  private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final List<Key> keys = new ArrayList<>();
  private final String title;
  private final int limit;
  private final Listener listener;
  private final StringBuilder text;
  private boolean upper = true;
  private int focus = 10;

  public KeyboardView(Context context, String title, String initial, int limit, Listener listener) {
    super(context);
    this.title = title;
    this.limit = limit;
    this.listener = listener;
    text = new StringBuilder(initial.length() > limit ? initial.substring(0, limit) : initial);
    for (int row = 0; row < ROWS.length; row++) {
      for (int i = 0; i < ROWS[row].length(); i++) {
        keys.add(new Key(ROWS[row].substring(i, i + 1), row, 93 + i * 110, 230 + row * 88, 100));
      }
    }
    String[] labels = {SHIFT, SPACE, DELETE, CANCEL, ACCEPT};
    float[] widths = {168, 318, 188, 188, 188};
    float x = 93;
    for (int i = 0; i < labels.length; i++) {
      keys.add(new Key(labels[i], ROWS.length, x, 230 + ROWS.length * 88, widths[i]));
      x += widths[i] + 10;
    }
    setFocusable(true);
    setFocusableInTouchMode(true);
  }

  private String shown(Key key) {
    return key.label.length() == 1 && !upper ? key.label.toLowerCase() : key.label;
  }

  private void press(Key key) {
    switch (key.label) {
      case SHIFT:
        upper = !upper;
        break;
      case SPACE:
        add(" ");
        break;
      case DELETE:
        delete();
        break;
      case CANCEL:
        listener.done(null);
        break;
      case ACCEPT:
        accept();
        break;
      default:
        add(shown(key));
    }
    invalidate();
  }

  private void add(String character) {
    if (text.length() < limit) {
      text.append(character);
    }
  }

  private void delete() {
    if (text.length() > 0) {
      text.deleteCharAt(text.length() - 1);
    }
  }

  private void accept() {
    if (text.toString().trim().length() > 0) {
      listener.done(text.toString());
    }
  }

  /** Moves to the closest key of the next row, or along the same row. */
  private void move(int dx, int dy) {
    Key from = keys.get(focus);
    int rows = ROWS.length + 1;
    int row = (from.row + dy + rows) % rows;
    if (dx != 0) {
      int next = focus + dx;
      while (next < 0 || next >= keys.size() || keys.get(next).row != row) {
        next = next < 0 ? keys.size() - 1 : next >= keys.size() ? 0 : next + dx;
      }
      focus = next;
    } else {
      float best = Float.MAX_VALUE;
      for (int i = 0; i < keys.size(); i++) {
        float distance = Math.abs(keys.get(i).box.centerX() - from.box.centerX());
        if (keys.get(i).row == row && distance < best) {
          best = distance;
          focus = i;
        }
      }
    }
    invalidate();
  }

  @Override
  public boolean onKeyDown(int code, KeyEvent event) {
    switch (code) {
      case KeyEvent.KEYCODE_DPAD_UP:
        move(0, -1);
        return true;
      case KeyEvent.KEYCODE_DPAD_DOWN:
        move(0, 1);
        return true;
      case KeyEvent.KEYCODE_DPAD_LEFT:
        move(-1, 0);
        return true;
      case KeyEvent.KEYCODE_DPAD_RIGHT:
        move(1, 0);
        return true;
      case KeyEvent.KEYCODE_BUTTON_A:
      case KeyEvent.KEYCODE_DPAD_CENTER:
      case KeyEvent.KEYCODE_ENTER:
        press(keys.get(focus));
        return true;
      case KeyEvent.KEYCODE_BUTTON_B:
        delete();
        break;
      case KeyEvent.KEYCODE_BUTTON_X:
        upper = !upper;
        break;
      case KeyEvent.KEYCODE_BUTTON_Y:
        add(" ");
        break;
      case KeyEvent.KEYCODE_BUTTON_START:
        accept();
        break;
      case KeyEvent.KEYCODE_BACK:
        listener.done(null);
        return true;
      default:
        return super.onKeyDown(code, event);
    }
    invalidate();
    return true;
  }

  @Override
  public boolean onTouchEvent(MotionEvent event) {
    if (event.getAction() == MotionEvent.ACTION_DOWN) {
      float scale = Math.min(getWidth() / WIDTH, getHeight() / HEIGHT);
      float x = (event.getX() - (getWidth() - WIDTH * scale) / 2) / scale;
      float y = (event.getY() - (getHeight() - HEIGHT * scale) / 2) / scale;
      for (int i = 0; i < keys.size(); i++) {
        if (keys.get(i).box.contains(x, y)) {
          focus = i;
          press(keys.get(i));
          break;
        }
      }
    }
    return true;
  }

  /** The gamepad button that does what a key does, or null. */
  private static String buttonOf(String label) {
    switch (label) {
      case SHIFT:
        return "X";
      case SPACE:
        return "Y";
      case DELETE:
        return "B";
      case ACCEPT:
        return XboxButton.START;
      default:
        return null;
    }
  }

  private void text(Canvas canvas, String value, float x, float y, float size, int color,
      Paint.Align align) {
    paint.setStyle(Paint.Style.FILL);
    paint.setColor(color);
    paint.setTextSize(size);
    paint.setTextAlign(align);
    canvas.drawText(value, x, y, paint);
  }

  private void box(Canvas canvas, RectF area, int fill) {
    paint.setStyle(Paint.Style.FILL);
    paint.setColor(fill);
    canvas.drawRoundRect(area, 10, 10, paint);
  }

  @Override
  protected void onDraw(Canvas canvas) {
    canvas.drawColor(0xF2040B18);
    float scale = Math.min(getWidth() / WIDTH, getHeight() / HEIGHT);
    canvas.save();
    canvas.translate((getWidth() - WIDTH * scale) / 2, (getHeight() - HEIGHT * scale) / 2);
    canvas.scale(scale, scale);
    paint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
    text(canvas, title, 640, 62, 36, 0xFF9FD0FF, Paint.Align.CENTER);
    box(canvas, new RectF(93, 90, 1187, 190), 0xFFFFFFFF);
    text(canvas, text + "|", 120, 160, 56, 0xFF06101F, Paint.Align.LEFT);
    text(canvas, text.length() + "/" + limit, 1165, 152, 28, 0xFF6B7890, Paint.Align.RIGHT);
    for (int i = 0; i < keys.size(); i++) {
      Key key = keys.get(i);
      box(canvas, key.box, i == focus ? 0xFF1E90FF : 0xFF16263F);
      String button = buttonOf(key.label);
      text(canvas, shown(key), key.box.centerX() + (button == null ? 0 : 22),
          key.box.centerY() + 13, key.label.length() == 1 ? 38 : 30, 0xFFFFFFFF,
          Paint.Align.CENTER);
      if (button != null) {
        XboxButton.draw(canvas, paint, button, key.box.left + 30, key.box.centerY(), 18);
      }
    }
    XboxButton.draw(canvas, paint, "A", 574, 694, 17);
    text(canvas, "Escribir", 602, 703, 26, 0xFFFFFFFF, Paint.Align.LEFT);
    canvas.restore();
  }
}
