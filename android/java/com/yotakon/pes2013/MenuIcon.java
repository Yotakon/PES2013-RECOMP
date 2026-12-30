package com.yotakon.pes2013;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/** Flat white icons of the menu tiles, in the style of the PES 2011 Recomp launcher. */
final class MenuIcon {
  static final int PLAY = 0, SETTINGS = 1, EDIT = 2, EXTRAS = 3, CREDITS = 4, EXIT = 5;
  private static final int WHITE = 0xFFF2F3F5;

  private MenuIcon() {}

  /** Draws an icon centred on x, y in a square of side 72; holes take the card's colour. */
  static void draw(Canvas canvas, Paint paint, int icon, float x, float y, int card) {
    canvas.save();
    canvas.translate(x, y);
    paint.setStyle(Paint.Style.FILL);
    paint.setColor(WHITE);
    switch (icon) {
      case PLAY:
        disc(canvas, paint, 0, 0, 34);
        paint.setColor(card);
        polygon(canvas, paint, -10, -17, 19, 0, -10, 17);
        break;
      case SETTINGS:
        for (int i = 0; i < 8; i++) {
          canvas.save();
          canvas.rotate(i * 45);
          canvas.drawRoundRect(new RectF(-8, -36, 8, -16), 3, 3, paint);
          canvas.restore();
        }
        disc(canvas, paint, 0, 0, 26);
        paint.setColor(card);
        disc(canvas, paint, 0, 0, 11);
        break;
      case EDIT:
        canvas.rotate(45);
        canvas.drawRoundRect(new RectF(-10, -38, 10, -26), 4, 4, paint);
        canvas.drawRect(-10, -22, 10, 18, paint);
        polygon(canvas, paint, -10, 22, 10, 22, 0, 38);
        break;
      case EXTRAS:
        polygon(canvas, paint, 0, -36, 10, -12, 35, -11, 15, 5, 22, 30, 0, 16, -22, 30, -15, 5,
            -35, -11, -10, -12);
        break;
      case CREDITS:
        disc(canvas, paint, 0, 0, 34);
        paint.setColor(card);
        disc(canvas, paint, 0, -16, 6);
        canvas.drawRoundRect(new RectF(-5, -5, 5, 22), 2, 2, paint);
        break;
      case EXIT:
        canvas.drawRoundRect(new RectF(-32, -34, 10, 34), 7, 7, paint);
        paint.setColor(card);
        canvas.drawRect(-24, -26, 2, 26, paint);
        canvas.drawRect(-4, -15, 12, 15, paint);
        paint.setColor(WHITE);
        canvas.drawRect(-10, -7, 18, 7, paint);
        polygon(canvas, paint, 17, -19, 36, 0, 17, 19);
        break;
      default:
        break;
    }
    canvas.restore();
  }

  private static void disc(Canvas canvas, Paint paint, float x, float y, float radius) {
    canvas.drawRoundRect(new RectF(x - radius, y - radius, x + radius, y + radius), radius, radius,
        paint);
  }

  private static void polygon(Canvas canvas, Paint paint, float... points) {
    Path path = new Path();
    path.moveTo(points[0], points[1]);
    for (int i = 2; i < points.length; i += 2) {
      path.lineTo(points[i], points[i + 1]);
    }
    path.close();
    canvas.drawPath(path, paint);
  }
}
