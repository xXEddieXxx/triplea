package org.triplea.swing;

import com.google.common.annotations.VisibleForTesting;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.KeyboardFocusManager;
import java.awt.RenderingHints;
import java.awt.Taskbar;
import java.awt.Taskbar.Feature;
import java.awt.Window;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import javax.annotation.Nullable;

/**
 * Draws the player's eye to a window of TripleA while they work in another program, as messengers
 * do: the window's task bar entry flashes (the dock icon bounces where windows cannot flash) and,
 * where the system badges a window's icon (Windows), a dot sits on it until the window has the
 * focus again. Nothing happens while a window of TripleA is active, or where there is no task bar.
 */
public final class WindowAttention {
  private static final int BADGE_SIZE = 16;
  private static final Color BADGE_COLOR = new Color(0xD9, 0x3F, 0x3F);

  private WindowAttention() {}

  /** Asks for attention to the window, eg for a new chat message or the start of a turn. */
  public static void request(final Window window) {
    if (Taskbar.isTaskbarSupported()) {
      request(
          window,
          Taskbar.getTaskbar(),
          KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow());
    }
  }

  /**
   * Asks the task bar for attention to the window, unless the player looks at TripleA.
   *
   * @param activeWindow the active window of TripleA, none while another program is in front
   */
  @VisibleForTesting
  static void request(
      final Window window, final Taskbar taskbar, @Nullable final Window activeWindow) {
    if (activeWindow != null) {
      return;
    }
    if (taskbar.isSupported(Feature.USER_ATTENTION_WINDOW)) {
      taskbar.requestWindowUserAttention(window);
    } else if (taskbar.isSupported(Feature.USER_ATTENTION)) {
      taskbar.requestUserAttention(true, false);
    }
    if (taskbar.isSupported(Feature.ICON_BADGE_IMAGE_WINDOW)) {
      taskbar.setWindowIconBadge(window, newBadge());
      if (Arrays.stream(window.getWindowFocusListeners()).noneMatch(ClearBadge.class::isInstance)) {
        window.addWindowFocusListener(new ClearBadge(taskbar));
      }
    }
  }

  /** A filled dot with a light ring, readable on light and dark task bars. */
  private static BufferedImage newBadge() {
    final BufferedImage badge =
        new BufferedImage(BADGE_SIZE, BADGE_SIZE, BufferedImage.TYPE_INT_ARGB);
    final Graphics2D graphics = badge.createGraphics();
    graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    graphics.setColor(BADGE_COLOR);
    graphics.fillOval(1, 1, BADGE_SIZE - 2, BADGE_SIZE - 2);
    graphics.setColor(Color.WHITE);
    graphics.setStroke(new BasicStroke(1.5f));
    graphics.drawOval(1, 1, BADGE_SIZE - 3, BADGE_SIZE - 3);
    graphics.dispose();
    return badge;
  }

  /** Takes the badge off the window's icon once the player comes back to it. */
  private static final class ClearBadge extends WindowAdapter {
    private final Taskbar taskbar;

    ClearBadge(final Taskbar taskbar) {
      this.taskbar = taskbar;
    }

    @Override
    public void windowGainedFocus(final WindowEvent e) {
      taskbar.setWindowIconBadge(e.getWindow(), null);
    }
  }
}
