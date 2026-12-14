package org.triplea.swing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.notNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.awt.Taskbar;
import java.awt.Taskbar.Feature;
import java.awt.Window;
import java.awt.event.WindowEvent;
import java.awt.event.WindowFocusListener;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

final class WindowAttentionTest {
  // mocks, not real windows, which a headless test run could not create
  private final Window window = mock(Window.class);
  private final Taskbar taskbar = mock(Taskbar.class);

  @Test
  @DisplayName("In the background the window flashes in the task bar and gets a badge")
  void inBackgroundFlashesAndBadges() {
    givenWindowsTaskbar();

    WindowAttention.request(window, taskbar, null);

    verify(taskbar).requestWindowUserAttention(window);
    verify(taskbar).setWindowIconBadge(eq(window), notNull());
  }

  @Test
  @DisplayName("Nothing happens while the player looks at a window of TripleA")
  void nothingWhileActive() {
    WindowAttention.request(window, taskbar, mock(Window.class));

    verifyNoInteractions(taskbar);
  }

  @Test
  @DisplayName("The badge goes once the window has the focus again")
  void badgeClearedOnFocus() {
    givenWindowsTaskbar();
    WindowAttention.request(window, taskbar, null);
    final ArgumentCaptor<WindowFocusListener> listener =
        ArgumentCaptor.forClass(WindowFocusListener.class);
    verify(window).addWindowFocusListener(listener.capture());

    listener.getValue().windowGainedFocus(new WindowEvent(window, WindowEvent.WINDOW_GAINED_FOCUS));

    verify(taskbar).setWindowIconBadge(eq(window), isNull());
    assertThat(listener.getAllValues()).as("one listener clears the badge").hasSize(1);
  }

  @Test
  @DisplayName("Where windows cannot flash, the application asks for attention, eg on macOS")
  void applicationAttentionAsFallback() {
    when(taskbar.isSupported(any())).thenReturn(false);
    when(taskbar.isSupported(Feature.USER_ATTENTION)).thenReturn(true);

    WindowAttention.request(window, taskbar, null);

    verify(taskbar).requestUserAttention(true, false);
  }

  private void givenWindowsTaskbar() {
    when(taskbar.isSupported(Feature.USER_ATTENTION_WINDOW)).thenReturn(true);
    when(taskbar.isSupported(Feature.ICON_BADGE_IMAGE_WINDOW)).thenReturn(true);
    when(window.getWindowFocusListeners()).thenReturn(new WindowFocusListener[0]);
  }
}
