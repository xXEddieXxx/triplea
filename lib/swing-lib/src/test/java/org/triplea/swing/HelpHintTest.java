package org.triplea.swing;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.event.MouseEvent;
import java.util.List;
import javax.swing.ToolTipManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class HelpHintTest {
  private static final String TEXT = "Battles use fixed hits instead of dice <mostly>.";

  @DisplayName("The hint shows its text as tool tip and tells screen readers topic and text")
  @Test
  void exposesTextAsToolTipAndAccessibleDescription() {
    final HelpHint hint = new HelpHint("Low Luck", TEXT);

    assertThat(hint.getToolTipText())
        .as("hovering shows the text; its angle brackets are text, not HTML")
        .contains("Battles use fixed hits instead of dice &lt;mostly&gt;.");
    assertThat(hint.getAccessibleContext().getAccessibleName())
        .as("a screen reader names what the help is about")
        .isEqualTo("Help: Low Luck");
    assertThat(hint.getAccessibleContext().getAccessibleDescription()).isEqualTo(TEXT);
    assertThat(hint.isFocusable()).as("reachable with Tab, Space shows the text").isTrue();
  }

  @DisplayName("A hint removed under the pointer gives the app's tool tips their usual wait back")
  @Test
  void removedUnderPointerRestoresToolTipDelays() {
    final ToolTipManager manager = ToolTipManager.sharedInstance();
    final int initialDelay = manager.getInitialDelay();
    final int dismissDelay = manager.getDismissDelay();
    final HelpHint hint = new HelpHint("Low Luck", TEXT);
    givenPointerOver(hint);

    hint.removeNotify();

    assertThat(List.of(manager.getInitialDelay(), manager.getDismissDelay()))
        .as("no mouse exit comes from a removed hint; every other tool tip would show at once")
        .containsExactly(initialDelay, dismissDelay);
  }

  @DisplayName("Leaving a second hint keeps the usual wait, not the first hint's instant one")
  @Test
  void delaysAreTheAppsNotTheLastHints() {
    final ToolTipManager manager = ToolTipManager.sharedInstance();
    final int initialDelay = manager.getInitialDelay();
    final HelpHint removed = new HelpHint("Low Luck", TEXT);
    givenPointerOver(removed);
    final HelpHint next = new HelpHint("Bid", TEXT);

    givenPointerOver(next);
    next.dispatchEvent(newMouseEvent(next, MouseEvent.MOUSE_EXITED));
    final int delayAfterLeaving = manager.getInitialDelay();
    removed.removeNotify();

    assertThat(delayAfterLeaving)
        .as("the second hint does not take the first one's 0 ms as the app's delay")
        .isEqualTo(initialDelay);
  }

  private static void givenPointerOver(final HelpHint hint) {
    hint.dispatchEvent(newMouseEvent(hint, MouseEvent.MOUSE_ENTERED));
  }

  private static MouseEvent newMouseEvent(final HelpHint hint, final int id) {
    return new MouseEvent(hint, id, System.currentTimeMillis(), 0, 1, 1, 0, false);
  }
}
