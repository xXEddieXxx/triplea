package games.strategy.engine.lobby.ui;

import static org.assertj.core.api.Assertions.assertThat;

import games.strategy.engine.lobby.ui.ChatDock.Place;
import games.strategy.engine.lobby.ui.WarRoom.Area;
import games.strategy.engine.lobby.ui.WarRoom.AreaSwitch;
import games.strategy.engine.lobby.ui.WarRoom.Columns;
import java.awt.event.ComponentEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JToggleButton;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class WarRoomTest {

  @DisplayName("A wide window has the docked chat and the right column, a narrow one their stubs")
  @Test
  void wideAndNarrow() {
    final Columns wide = WarRoom.columns(1920, Place.DOCKED);
    final Columns wideFloating = WarRoom.columns(1920, Place.FLOATING);
    final Columns narrow = WarRoom.columns(1000, Place.HIDDEN);

    assertThat(List.of(wide.chat() > 300, wide.side() > 230))
        .as("1920 px: a chat column and the friends beside the board")
        .containsExactly(true, true);
    assertThat(wideFloating.chat())
        .as("a chat popped out leaves only its tab at the edge")
        .isEqualTo(WarRoom.EDGE_WIDTH);
    assertThat(List.of(narrow.chat(), narrow.side()))
        .as("1000 px: the chat's tab and the pictures only")
        .containsExactly(WarRoom.EDGE_WIDTH, WarRoom.COMPACT_WIDTH);
    assertThat(1280 - wide.chat() - wide.side())
        .as("the board keeps most of a common window")
        .isGreaterThan(560);
  }

  @DisplayName("The chat docks once the shell is wide and floats as a card when it is narrow")
  @Test
  void chatFollowsTheWidth() throws Exception {
    final List<Place> places = new ArrayList<>();
    final ChatTabs chats = givenChatsWithLobby();

    SwingUtilities.invokeAndWait(
        () -> {
          final WarRoom room = new WarRoom(chats, new JPanel(), new JPanel(), new JPanel());
          room.setSize(1400, 800);
          room.dispatchEvent(new ComponentEvent(room, ComponentEvent.COMPONENT_RESIZED));
          places.add(chats.dock().where());
          room.setSize(1000, 800);
          room.dispatchEvent(new ComponentEvent(room, ComponentEvent.COMPONENT_RESIZED));
          places.add(chats.dock().where());
          chats.dock().showChat();
          places.add(chats.dock().where());
        });

    assertThat(places)
        .as("docked while wide, hidden behind its edge tab when narrow, floating once asked for")
        .containsExactly(Place.DOCKED, Place.HIDDEN, Place.FLOATING);
  }

  @DisplayName("The area switch names the games waiting for the player and tells the choice")
  @Test
  void areaSwitch() throws Exception {
    final List<Area> chosen = new ArrayList<>();
    final AtomicReference<AreaSwitch> areas = new AtomicReference<>();

    SwingUtilities.invokeAndWait(
        () -> {
          areas.set(new AreaSwitch(chosen::add));
          areas.get().showCount(Area.GAMES, 2);
          areas.get().showCount(Area.LOBBY, 0);
          ((JToggleButton) areas.get().getComponent(1)).doClick();
        });

    assertThat(List.of(areas.get().titleOf(Area.GAMES), areas.get().titleOf(Area.LOBBY)))
        .as("two games wait for the player, nothing in the lobby does")
        .containsExactly("Games · 2", "Lobby");
    assertThat(chosen).as("a click on Lobby chose it").containsExactly(Area.LOBBY);
  }

  @DisplayName("A narrow bar leaves its buttons with their icons, their texts as tool tips")
  @Test
  void narrowBar() throws Exception {
    final List<String> texts = new ArrayList<>();

    SwingUtilities.invokeAndWait(
        () -> {
          final JPanel bar = new JPanel();
          final JButton byCode = new JButton("Join by code");
          WarRoom.shortenWhenNarrow(bar, byCode);
          bar.setSize(1000, 40);
          bar.dispatchEvent(new ComponentEvent(bar, ComponentEvent.COMPONENT_RESIZED));
          texts.add(byCode.getText());
          texts.add(byCode.getToolTipText());
          bar.setSize(1400, 40);
          bar.dispatchEvent(new ComponentEvent(bar, ComponentEvent.COMPONENT_RESIZED));
          texts.add(byCode.getText());
        });

    assertThat(texts)
        .as("1000 px: the icon, the name as tool tip; 1400 px: the text again")
        .containsExactly("", "Join by code", "Join by code");
  }

  private static ChatTabs givenChatsWithLobby() throws Exception {
    final AtomicReference<ChatTabs> chats = new AtomicReference<>();
    SwingUtilities.invokeAndWait(
        () -> {
          chats.set(new ChatTabs());
          chats.get().newCountingTab("Lobby", new JPanel(), () -> {}).channelOpened();
        });
    return chats.get();
  }
}
