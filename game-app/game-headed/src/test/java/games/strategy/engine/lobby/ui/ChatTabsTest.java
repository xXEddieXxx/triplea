package games.strategy.engine.lobby.ui;

import static org.assertj.core.api.Assertions.assertThat;

import com.formdev.flatlaf.FlatClientProperties;
import games.strategy.engine.lobby.ui.ChatTabs.Tab;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class ChatTabsTest {
  private final AtomicReference<ChatTabs> chats = new AtomicReference<>();

  @DisplayName("A tab shows while its chat has a channel; without any, the chat button goes")
  @Test
  void tabsFollowTheChannels() throws Exception {
    final List<Object> seen = new ArrayList<>();

    SwingUtilities.invokeAndWait(
        () -> {
          chats.set(new ChatTabs());
          final Tab lobby = chats.get().newCountingTab("Lobby", new JPanel(), () -> {});
          final Tab game = chats.get().newCountingTab("Big World", new JPanel(), () -> {});
          lobby.channelOpened();
          game.channelOpened();
          seen.add(chats.get().shownTitles());
          game.channelClosed();
          seen.add(chats.get().shownTitles());
          lobby.channelClosed();
          seen.add(chats.get().dock().button().isVisible());
        });

    assertThat(seen)
        .as("the game's tab went with its page; then no chat is left to open")
        .containsExactly(List.of("Lobby", "Big World"), List.of("Lobby"), false);
  }

  @DisplayName("A tab counts what came while it was not seen; the button adds all tabs up")
  @Test
  void unreadCounts() throws Exception {
    final List<String> toolTips = new ArrayList<>();
    final AtomicReference<Tab> lobby = new AtomicReference<>();

    SwingUtilities.invokeAndWait(
        () -> {
          chats.set(new ChatTabs());
          lobby.set(chats.get().newCountingTab("Lobby", new JPanel(), () -> {}));
          final Tab friend = chats.get().newTab("@ bob", new JPanel(), () -> {}, () -> {});
          lobby.get().channelOpened();
          friend.channelOpened();
          // a narrow window: the chats are behind their button
          chats.get().dock().showNarrow();
          lobby.get().messageArrived();
          lobby.get().messageArrived();
          friend.showUnread(3);
          toolTips.add(chats.get().dock().button().getToolTipText());
          // the button opens the chats over the window, on the lobby's tab
          chats.get().dock().button().doClick();
          toolTips.add(chats.get().dock().button().getToolTipText());
        });

    assertThat(toolTips)
        .as("2 in the lobby and 3 from bob; once open, the lobby's are read, bob's tab is behind")
        .containsExactly("Chat · 5 new", "Chat · 3 new");
    assertThat(lobby.get().unread()).as("the lobby is in front").isZero();
  }

  @DisplayName("Closing a private chat's tab ends that chat")
  @Test
  void closable() throws Exception {
    final AtomicBoolean ended = new AtomicBoolean();
    final AtomicReference<List<String>> titles = new AtomicReference<>();

    SwingUtilities.invokeAndWait(
        () -> {
          chats.set(new ChatTabs());
          chats.get().newCountingTab("Lobby", new JPanel(), () -> {}).channelOpened();
          final Tab friend =
              chats
                  .get()
                  .newTab("@ bob", new JPanel(), () -> {}, () -> {})
                  .withClose(() -> ended.set(true));
          friend.channelOpened();
          friend.select();
          friend.close();
          titles.set(chats.get().shownTitles());
        });

    assertThat(ended).as("its channel is closed and it stops listening").isTrue();
    assertThat(titles.get()).as("the lobby's tab stays").containsExactly("Lobby");
  }

  @DisplayName("A closed tab is let go: the column no longer tells its chat anything")
  @Test
  void closedTabIsLetGo() throws Exception {
    final List<String> told = new ArrayList<>();

    SwingUtilities.invokeAndWait(
        () -> {
          chats.set(new ChatTabs());
          chats
              .get()
              .newTab("Lobby", new JPanel(), () -> {}, () -> told.add("lobby"))
              .channelOpened();
          final Tab friend =
              chats
                  .get()
                  .newTab("@ bob", new JPanel(), () -> {}, () -> told.add("bob"))
                  .withClose(() -> {});
          friend.channelOpened();
          friend.close();
          told.clear();
          // the player opens the chats: every tab still kept hears of it
          chats.get().dock().showNarrow();
          chats.get().dock().button().doClick();
        });

    assertThat(told)
        .as("the closed chat stayed in the column and was kept alive with its chat")
        .contains("lobby")
        .doesNotContain("bob");
  }

  @DisplayName("No line runs across the top of the chat below its tabs, as in the app")
  @Test
  void noLineAboveTheChat() throws Exception {
    SwingUtilities.invokeAndWait(() -> chats.set(new ChatTabs()));

    final JTabbedPane pane = (JTabbedPane) chats.get().getComponent(0);

    // FlatLaf draws the line across the whole column unless told not to
    assertThat(pane.getClientProperty(FlatClientProperties.TABBED_PANE_SHOW_CONTENT_SEPARATOR))
        .as("only the chosen tab's underline, no separator between the tabs and the chat")
        .isEqualTo(false);
  }
}
