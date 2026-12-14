package games.strategy.engine.lobby.client.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assumptions.assumeThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import games.strategy.engine.chat.Chat;
import games.strategy.engine.chat.ChatMessagePanel;
import games.strategy.engine.chat.ChatTransmitter;
import games.strategy.engine.lobby.client.login.LoginResult;
import games.strategy.engine.lobby.ui.WarRoom.AreaSwitch;
import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import javax.swing.JFrame;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.triplea.domain.data.ApiKey;
import org.triplea.domain.data.UserName;
import org.triplea.http.client.web.socket.client.connections.PlayerToLobbyConnection;

final class LobbyPanelTest {
  private final AtomicReference<JFrame> frame = new AtomicReference<>();

  @AfterEach
  void closeWindow() throws Exception {
    SwingUtilities.invokeAndWait(
        () -> {
          if (frame.get() != null) {
            frame.get().dispose();
          }
        });
  }

  @DisplayName("The lobby is one page without Games | Lobby, its chat without a frame")
  @Test
  void onePageWithFramelessChat() throws Exception {
    assumeThat(GraphicsEnvironment.isHeadless()).as("the lobby has a window").isFalse();

    final LobbyPanel panel = givenLobbyOfCarol();

    assertThat(componentsOf(panel, AreaSwitch.class).toList())
        .as("a lobby has few games: the board needs no areas to switch between")
        .isEmpty();
    assertThat(
            componentsOf(panel, ChatMessagePanel.class)
                .flatMap(chat -> componentsOf(chat, JScrollPane.class))
                .map(JScrollPane::getBorder)
                .toList())
        .as("no line around the messages, so none across the chat's top")
        .containsOnlyNulls()
        .isNotEmpty();
  }

  private LobbyPanel givenLobbyOfCarol() throws Exception {
    final PlayerToLobbyConnection connection = mock(PlayerToLobbyConnection.class);
    when(connection.fetchGameListing()).thenReturn(List.of());
    final ChatTransmitter transmitter = mock(ChatTransmitter.class);
    when(transmitter.getLocalUserName()).thenReturn(UserName.of("carol"));
    final LobbyGameListingModel games = new LobbyGameListingModel(connection);
    final Chat chat = new Chat(transmitter);
    final LobbyModel model = mock(LobbyModel.class);
    when(model.getLoginResult())
        .thenReturn(
            LoginResult.builder().username(UserName.of("carol")).apiKey(ApiKey.of("key")).build());
    when(model.getConnection()).thenReturn(connection);
    when(model.getGameListingModel()).thenReturn(games);
    when(model.getChat()).thenReturn(chat);
    final AtomicReference<LobbyPanel> panel = new AtomicReference<>();
    SwingUtilities.invokeAndWait(
        () -> {
          frame.set(new JFrame());
          panel.set(new LobbyPanel(model, frame.get(), () -> {}));
          // wide enough for the chat docked beside the board
          frame.get().add(panel.get());
          frame.get().setSize(1600, 900);
          frame.get().validate();
        });
    // the resize reaches the layout as an event
    SwingUtilities.invokeAndWait(() -> {});
    return panel.get();
  }

  private static <T extends Component> Stream<T> componentsOf(
      final Container container, final Class<T> type) {
    return Stream.of(container.getComponents())
        .flatMap(
            component ->
                Stream.concat(
                    type.isInstance(component) ? Stream.of(type.cast(component)) : Stream.empty(),
                    component instanceof Container inner
                        ? componentsOf(inner, type)
                        : Stream.<T>empty()));
  }
}
