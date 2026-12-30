package com.yotakon.pes2013;

import android.app.Activity;
import android.app.Dialog;
import android.view.WindowManager;

import java.util.concurrent.CountDownLatch;

/** Shows {@link KeyboardView} over the game and waits for the answer. */
public final class GameKeyboard {
  private GameKeyboard() {}

  /** Called off the UI thread. Returns the text, or null when the player cancels. */
  public static String ask(Activity activity, String title, String initial, int limit)
      throws InterruptedException {
    final String[] answer = new String[1];
    final CountDownLatch closed = new CountDownLatch(1);
    activity.runOnUiThread(() -> {
      Dialog dialog = new Dialog(activity, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
      KeyboardView keyboard = new KeyboardView(activity, title, initial, limit, text -> {
        answer[0] = text;
        dialog.dismiss();
      });
      dialog.setContentView(keyboard);
      dialog.setCancelable(false);
      dialog.setOnDismissListener(d -> closed.countDown());
      // The game runs without system bars: keep them hidden while the dialog has the focus.
      dialog.getWindow().setFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
          WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
      dialog.show();
      dialog.getWindow().getDecorView().setSystemUiVisibility(
          activity.getWindow().getDecorView().getSystemUiVisibility());
      dialog.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
      keyboard.requestFocus();
    });
    closed.await();
    return answer[0];
  }
}
