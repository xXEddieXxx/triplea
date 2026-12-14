package games.strategy.engine.lobby.ui;

import com.google.common.annotations.VisibleForTesting;
import games.strategy.engine.framework.lookandfeel.LookAndFeel;
import games.strategy.engine.lobby.ui.OnlineUi.Glyph;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.HierarchyEvent;
import java.awt.event.KeyEvent;
import java.util.Optional;
import javax.annotation.Nullable;
import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import org.triplea.swing.SwingAction;

/**
 * Where the chat of an online screen shows: docked in the chat column of {@link WarRoom} while the
 * window is wide ({@link OnlineUi#isWide}), or floating over the window ({@link ChatCard}) when the
 * player popped it out, the window is narrow or the dock is not on the screen. The chat button of
 * the screen's bar has the number of new messages on it; it opens the floating chat, closes it, or
 * puts the cursor into the docked one. For the event thread only.
 *
 * @param <T> The chat itself, eg the cross-platform chat or the lobby's.
 */
public final class ChatDock<T extends JComponent> {
  /** Where the chat shows. */
  public enum Place {
    DOCKED,
    FLOATING,
    HIDDEN
  }

  private static final String LEAVE_KEY = "leave chat";

  private final T chat;
  private final Runnable focusInput;
  private final Runnable seenChanged;
  private final BadgeIcon badge = new BadgeIcon();
  private final JButton button = OnlineUi.newIconButton(Glyph.CHAT, "Chat", this::buttonClicked);
  private final JButton dockButton =
      OnlineUi.newIconButton(Glyph.DOCK, "Dock the chat beside the page", this::dockAgain);
  private final JPanel dock = new JPanel(new BorderLayout(0, 4));
  private final ChatCard card;

  private boolean wide;

  /** The player popped the chat out of the dock: it stays out until the player docks it. */
  private boolean poppedOut;

  private boolean floating;

  /** A channel is open; without one there is no chat to show. */
  private boolean available;

  private ChatDock(
      final T chat, final String title, final Runnable focusInput, final Runnable seenChanged) {
    this.chat = chat;
    this.focusInput = focusInput;
    this.seenChanged = seenChanged;
    button.setIcon(badge);
    card = new ChatCard(title, dockButton, this::closeCard);
    dock.setOpaque(false);
    dock.setVisible(false);
    // docked, the chat is a column of the page as in the app, no card: only the line that parts it
    // from the board, as the right column has
    dock.setBorder(
        BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 0, 0, 1, LookAndFeel.getSeparatorColor()),
            BorderFactory.createEmptyBorder(8, 12, 12, 12)));
    final JPanel titleBar = new JPanel(new BorderLayout(8, 0));
    titleBar.setOpaque(false);
    titleBar.add(OnlineUi.newTitle(title), BorderLayout.CENTER);
    titleBar.add(
        OnlineUi.newIconButton(Glyph.POP_OUT, "Pop the chat out", this::popOut), BorderLayout.EAST);
    dock.add(titleBar, BorderLayout.NORTH);
    // Escape while typing leaves the chat, not the screen
    dock.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
        .put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), LEAVE_KEY);
    dock.getActionMap()
        .put(LEAVE_KEY, SwingAction.of(LEAVE_KEY, () -> button.requestFocusInWindow()));
    // a docked chat is seen only while its page is: new messages count again when it is not
    dock.addHierarchyListener(
        e -> {
          if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0) {
            seenChanged.run();
          }
        });
    // the screen went, eg the player logged out: the card goes with it
    button.addHierarchyListener(
        e -> {
          if ((e.getChangeFlags() & HierarchyEvent.DISPLAYABILITY_CHANGED) != 0
              && !button.isDisplayable()) {
            floating = false;
            place();
            card.removeFromWindow();
          }
        });
  }

  /**
   * The dock of a chat that counts its new messages itself and shows them with {@link #showUnread},
   * eg the chats of a screen in their tabs ({@link ChatTabs}).
   *
   * @param title Named in the title bars of the docked and the floating chat, eg "Lobby chat".
   * @param focusInput Puts the cursor into the chat's input.
   * @param seenChanged Runs whenever the player may have started or stopped seeing the chat, see
   *     {@link #isSeen}.
   */
  public static <T extends JComponent> ChatDock<T> newDock(
      final T chat, final String title, final Runnable focusInput, final Runnable seenChanged) {
    return new ChatDock<>(chat, title, focusInput, seenChanged);
  }

  /** For the screen's bar: the chat icon with the number of new messages. */
  public JButton button() {
    return button;
  }

  /** For the column beside the page: the docked chat while the window is wide. */
  public JComponent dock() {
    return dock;
  }

  /** The window has room for the column beside the page: the chat docks there unless popped out. */
  public void showWide() {
    wide = true;
    place();
  }

  /** No column beside the page: the chat shows only as the floating card. */
  public void showNarrow() {
    wide = false;
    place();
  }

  /** A channel opened: the chat and its button show. */
  public void channelOpened() {
    available = true;
    button.setVisible(true);
    place();
  }

  /** No channel: neither the chat nor its button shows. */
  public void channelClosed() {
    available = false;
    floating = false;
    button.setVisible(false);
    place();
  }

  /**
   * Brings the chat into view, eg when the player opens the chat with a friend: the cursor into the
   * docked one, else it floats over the window.
   */
  public void showChat() {
    if (where() == Place.FLOATING || (where() == Place.DOCKED && dock.isShowing())) {
      focusInput.run();
      return;
    }
    floating = true;
    place();
  }

  private void buttonClicked() {
    if (where() == Place.DOCKED && dock.isShowing()) {
      focusInput.run();
      return;
    }
    // a docked chat whose page is not on the screen floats meanwhile
    floating = where() != Place.FLOATING;
    place();
  }

  @VisibleForTesting
  void popOut() {
    poppedOut = true;
    floating = true;
    place();
  }

  @VisibleForTesting
  void dockAgain() {
    poppedOut = false;
    floating = false;
    place();
  }

  @VisibleForTesting
  void closeCard() {
    floating = false;
    place();
  }

  /** Where the chat shows now. */
  public Place where() {
    if (!available) {
      return Place.HIDDEN;
    }
    if (floating) {
      return Place.FLOATING;
    }
    return wide && !poppedOut ? Place.DOCKED : Place.HIDDEN;
  }

  /** Whether the player sees the chat: its messages are then not new. */
  public boolean isSeen() {
    return switch (where()) {
      case FLOATING -> true;
      case DOCKED -> dock.isShowing();
      default -> false;
    };
  }

  /** Shows the number of new messages on the button; none for 0. */
  public void showUnread(final long count) {
    badge.count = count == 0 ? "" : count > 99 ? "99+" : String.valueOf(count);
    button.setToolTipText(count == 0 ? "Chat" : "Chat · " + count + " new");
    button.getAccessibleContext().setAccessibleName(button.getToolTipText());
    button.repaint();
  }

  /** Puts the chat where it belongs now. */
  private void place() {
    final Place place = where();
    dock.setVisible(place == Place.DOCKED);
    dockButton.setVisible(wide);
    moveChatInto(
        switch (place) {
          case FLOATING -> card;
          case DOCKED -> dock;
          default -> null;
        });
    if (place == Place.FLOATING) {
      if (!card.isVisible()) {
        // without a window, eg in a test, it is only marked as shown
        Optional.ofNullable(SwingUtilities.getRootPane(button))
            .ifPresentOrElse(card::showIn, () -> card.setVisible(true));
        focusInput.run();
      }
    } else if (card.isVisible()) {
      card.setVisible(false);
      // back to where the player was, not lost in the window
      button.requestFocusInWindow();
    }
    seenChanged.run();
  }

  private void moveChatInto(final @Nullable Container target) {
    final Container from = chat.getParent();
    if (from == target) {
      return;
    }
    if (from != null) {
      from.remove(chat);
      from.revalidate();
      from.repaint();
    }
    if (target != null) {
      target.add(chat, BorderLayout.CENTER);
      target.revalidate();
      target.repaint();
    }
  }

  /** The chat icon with the number of new messages on a dot at its top right, as phones show it. */
  private static final class BadgeIcon implements Icon {
    private static final int SIZE = 22;
    private static final int DOT = 15;
    private final Icon chatIcon = OnlineUi.newIcon(Glyph.CHAT, SIZE);
    private String count = "";

    @Override
    public int getIconWidth() {
      return SIZE + 8;
    }

    @Override
    public int getIconHeight() {
      return SIZE + 2;
    }

    @Override
    public void paintIcon(final Component component, final Graphics g, final int x, final int y) {
      chatIcon.paintIcon(component, g, x, y + 2);
      if (count.isEmpty()) {
        return;
      }
      final Graphics2D graphics = (Graphics2D) g.create();
      graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      graphics.setRenderingHint(
          RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      graphics.setFont(component.getFont().deriveFont(Font.BOLD, 10f));
      final FontMetrics metrics = graphics.getFontMetrics();
      final int width = Math.max(DOT, metrics.stringWidth(count) + 8);
      final int left = x + getIconWidth() - width;
      graphics.setColor(OnlineUi.highlight());
      graphics.fillRoundRect(left, y, width, DOT, DOT, DOT);
      graphics.setColor(LookAndFeel.getContrastingTextColor(OnlineUi.highlight()));
      graphics.drawString(
          count,
          left + (width - metrics.stringWidth(count)) / 2,
          y + (DOT + metrics.getAscent() - metrics.getDescent()) / 2);
      graphics.dispose();
    }
  }
}
