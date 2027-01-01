package com.yotakon.pes2013;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;

/** Draws the Xbox 360 button symbols of the on-screen hints. */
final class XboxButton {
  /** The START button: a grey disc with a triangle. */
  static final String START = "START";

  private XboxButton() {}

  static void draw(Canvas canvas, Paint paint, String button, float x, float y, float radius) {
    int color = 0xFF8A8F98;
    switch (button) {
      case "A":
        color = 0xFF5DAA2F;
        break;
      case "B":
        color = 0xFFD6362B;
        break;
      case "X":
        color = 0xFF1C6FD9;
        break;
      case "Y":
        color = 0xFFE9A800;
        break;
      default:
        break;
    }
    Paint.Style style = Paint.Style.FILL;
    paint.setStyle(style);
    paint.setColor(color);
    canvas.drawRoundRect(new RectF(x - radius, y - radius, x + radius, y + radius), radius, radius,
        paint);
    paint.setColor(0xFFFFFFFF);
    paint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
    float textSize = radius * 1.35f;
    if (button.length() > 1 && !START.equals(button)) {
      textSize = radius * (button.length() <= 2 ? 0.95f : 0.65f);
    }
    paint.setTextSize(textSize);
    paint.setTextAlign(Paint.Align.CENTER);
    if (START.equals(button)) {
      // A triangle made of thin bars: not every font has the symbol.
      float half = radius * 0.5f;
      for (int i = 0; i < 12; i++) {
        float left = x - radius * 0.3f + i * radius * 0.06f;
        float height = half * (12 - i) / 12f;
        canvas.drawRect(left, y - height, left + radius * 0.07f, y + height, paint);
      }
    } else {
      canvas.drawText(button, x, y + radius * 0.48f, paint);
    }
    paint.setTextAlign(Paint.Align.LEFT);
  }
}
