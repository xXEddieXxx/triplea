package games.strategy.engine.lobby.ui;

import games.strategy.engine.lobby.ui.OnlineUi.CountIcon;
import java.awt.BorderLayout;
import java.awt.Component;
import java.io.Serial;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.IntConsumer;
import javax.annotation.Nullable;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import org.triplea.swing.WindowAttention;

/**
 * The chats of an online screen in one column, a tab each: the lobby's, a game's, the private ones.
 * A tab shows while its chat has a channel and names the number of its new messages; the chat
 * button of the column ({@link #dock()}) shows them all together. The column docks in the {@link
 * WarRoom} or floats over the window as one card. For the event thread only.
 */
public final class ChatTabs extends JPanel {
  @Serial private static final long serialVersionUID = -6620946474066211428L;

  private final JTabbedPane pane = new JTabbedPane();
  private final transient List<Tab> tabs = new ArrayList<>();
  private final transient ChatDock<ChatTabs> dock;

  public ChatTabs() {
    super(new BorderLayout());
    setOpaque(false);
    dock = ChatDock.newDock(this, "Chat", this::focusSelected, this::seenChanged);
    pane.setTabLayoutPolicy(JTabbedPane.SCROLL_TAB_LAYOUT);
    pane.putClientProperty("JTabbedPane.tabType", "underlined");
    // as in the app, no line across the chat's top: the chosen tab's underline is enough
    pane.putClientProperty("JTabbedPane.showContentSeparator", false);
    pane.putClientProperty("JTabbedPane.tabIconPlacement", SwingConstants.TRAILING);
    pane.putClientProperty("JTabbedPane.tabCloseToolTipText", "Close this chat");
    pane.putClientProperty(
        "JTabbedPane.tabCloseCallback", (IntConsumer) index -> tabAt(index).ifPresent(Tab::close));
    pane.addChangeListener(e -> seenChanged());
    add(pane, BorderLayout.CENTER);
  }

  /** Where the column shows: docked, floating or not at all, and its chat button. */
  public ChatDock<ChatTabs> dock() {
    return dock;
  }

  /**
   * A tab for a chat that counts its new messages itself and tells them with {@link
   * Tab#showUnread}, eg one of the cross-platform server.
   *
   * @param seenChanged Runs whenever the player may have started or stopped seeing the chat.
   */
  public Tab newTab(
      final String title,
      final JComponent chat,
      final Runnable focusInput,
      final Runnable seenChanged) {
    final Tab tab = new Tab(title, chat, focusInput, seenChanged);
    tabs.add(tab);
    return tab;
  }

  /**
   * A tab for a chat that does not count: the tab counts the messages it is told of with {@link
   * Tab#messageArrived} while the player does not see them.
   */
  public Tab newCountingTab(final String title, final JComponent chat, final Runnable focusInput) {
    final Tab tab = new Tab(title, chat, focusInput, null);
    tabs.add(tab);
    return tab;
  }

  /** The tabs shown, by their titles: for tests. */
  List<String> shownTitles() {
    final List<String> titles = new ArrayList<>();
    for (int i = 0; i < pane.getTabCount(); i++) {
      titles.add(pane.getTitleAt(i));
    }
    return titles;
  }

  private Optional<Tab> tabAt(final int index) {
    final Component chat = pane.getComponentAt(index);
    return tabs.stream().filter(tab -> tab.chat == chat).findFirst();
  }

  private void seenChanged() {
    List.copyOf(tabs).forEach(Tab::seenChanged);
  }

  private void focusSelected() {
    tabAt(pane.getSelectedIndex()).ifPresent(tab -> tab.focusInput.run());
  }

  /** The new messages of all tabs shown, on the chat button. */
  private void showTotal() {
    dock.showUnread(tabs.stream().filter(Tab::isShown).mapToLong(tab -> tab.unread).sum());
  }

  /** A chat of the column. */
  public final class Tab {
    private final JComponent chat;
    private final Runnable focusInput;
    // none for a tab that counts itself
    private final @Nullable Runnable seenChanged;
    private final CountIcon count = new CountIcon();
    private String title;
    private long unread;
    private @Nullable Runnable closed;

    private Tab(
        final String title,
        final JComponent chat,
        final Runnable focusInput,
        final @Nullable Runnable seenChanged) {
      this.title = title;
      this.chat = chat;
      this.focusInput = focusInput;
      this.seenChanged = seenChanged;
    }

    private void seenChanged() {
      if (seenChanged == null) {
        clearIfSeen();
      } else {
        seenChanged.run();
      }
    }

    /**
     * The player may close the tab, eg a private chat; it then hides and the action runs, eg to end
     * the chat.
     */
    public Tab withClose(final Runnable whenClosed) {
      closed = whenClosed;
      chat.putClientProperty("JTabbedPane.tabClosable", true);
      return this;
    }

    private boolean isShown() {
      return pane.indexOfComponent(chat) >= 0;
    }

    /** The chat has a channel: its tab shows, after the others. */
    public void channelOpened() {
      if (!isShown()) {
        pane.addTab(title, count, chat);
        dock.channelOpened();
        showTotal();
      }
    }

    /** No channel: the tab goes; without any tab, so do the column and its button. */
    public void channelClosed() {
      final int index = pane.indexOfComponent(chat);
      if (index >= 0) {
        pane.removeTabAt(index);
        if (pane.getTabCount() == 0) {
          dock.channelClosed();
        }
      }
      showUnread(0);
    }

    /** What the close button of the tab does: the tab goes for good, not to keep its chat alive. */
    void close() {
      tabs.remove(this);
      channelClosed();
      Optional.ofNullable(closed).ifPresent(Runnable::run);
    }

    /** Brings the tab to the front, eg when the player opens the chat with a friend. */
    public void select() {
      if (isShown()) {
        pane.setSelectedComponent(chat);
      }
    }

    /** Names the tab anew, eg after the game whose chat it is. */
    public void setTitle(final String newTitle) {
      title = newTitle;
      final int index = pane.indexOfComponent(chat);
      if (index >= 0) {
        pane.setTitleAt(index, newTitle);
      }
    }

    /** Whether the player sees the chat: the column shows and this is its tab in front. */
    public boolean isSeen() {
      return dock.isSeen() && pane.getSelectedComponent() == chat;
    }

    /** Shows the number of new messages on the tab and adds it to the chat button; none for 0. */
    public void showUnread(final long newCount) {
      if (newCount > unread) {
        Optional.ofNullable(SwingUtilities.getWindowAncestor(pane))
            .ifPresent(WindowAttention::request);
      }
      unread = newCount;
      count.setCount(newCount);
      final int index = pane.indexOfComponent(chat);
      if (index >= 0) {
        pane.setToolTipTextAt(index, newCount == 0 ? null : title + " · " + newCount + " new");
      }
      pane.repaint();
      showTotal();
    }

    /** A message came in, for a tab of {@link #newCountingTab}: counted while it is not seen. */
    public void messageArrived() {
      if (!isSeen()) {
        showUnread(unread + 1);
      }
    }

    private void clearIfSeen() {
      if (isSeen() && unread > 0) {
        showUnread(0);
      }
    }

    long unread() {
      return unread;
    }
  }
}
