package games.strategy.engine.lobby.client.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import games.strategy.engine.lobby.client.login.LoginResult;
import games.strategy.engine.lobby.client.ui.LobbyGameTableModel.Column;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.triplea.domain.data.ApiKey;
import org.triplea.domain.data.UserName;

@ExtendWith(MockitoExtension.class)
final class LobbyGamePanelTest {
  @Mock private LobbyGameTableModel tableModel;
  // host, status and comments of each game, in the order of the table model; the host is the game
  // id too
  private List<List<String>> games = List.of();

  @DisplayName("Games waiting for players come first, then the others, each by host")
  @Test
  void openGamesFirst() {
    givenGames(
        List.of(
            List.of("anna", "In Progress"),
            List.of("Zed", "Waiting"),
            List.of("Bot_2", "Available")));

    final LobbyGamePanel panel = givenPanel();

    assertThat(shownGameIds(panel))
        .as("a player looks for a game to join, not for running games")
        .containsExactly("Bot_2", "Zed", "anna");
  }

  @DisplayName("Available and waiting games are open, others are not")
  @Test
  void openStatus() {
    assertThat(
            List.of(
                LobbyGamePanel.isOpen("Available"),
                LobbyGamePanel.isOpen("Waiting For Players"),
                LobbyGamePanel.isOpen("In Progress")))
        .containsExactly(true, true, false);
  }

  @DisplayName("An open game is highlighted under Open games, a running one is under Running")
  @Test
  void sections() {
    givenGames(List.of(List.of("anna", "Available"), List.of("bob", "In Progress")));

    assertThat(givenPanel().cards())
        .as("the accent color marks the games a player can join")
        .extracting(LobbyCard::section, LobbyCard::highlighted, LobbyCard::status)
        .containsExactly(tuple(0, true, "Available"), tuple(1, false, "In Progress"));
  }

  @DisplayName("The selected game stays selected when the games change and it moves")
  @Test
  void selectionSurvivesUpdates() {
    givenGames(List.of(List.of("anna", "Available"), List.of("bob", "Available")));
    final LobbyGamePanel panel = givenPanel();
    panel.getGameList().getList().setSelectedIndex(1);

    // anna's game started: bob moves to the top
    games = List.of(List.of("anna", "In Progress"), List.of("bob", "Available"));
    panel.gamesChanged();

    assertThat(panel.getGameList().getSelected().map(LobbyCard::id))
        .as("the lobby updates its games all the time, the player's choice must stay")
        .contains("bob");
  }

  @DisplayName("Moderators see on a game card when it started, other players do not")
  @Test
  void startedOnlyForModerators() {
    givenGames(List.of(List.of("anna", "Available")));

    final String moderatorSees = givenModeratorPanel().cards().getFirst().details();
    final String playerSees = givenPanel().cards().getFirst().details();

    assertThat(List.of(moderatorSees.contains("Started 10:30"), playerSees.contains("Started")))
        .as("the start time was a moderator column of the old table")
        .containsExactly(true, false);
  }

  @DisplayName("A game hosted by a bot is tagged Bot in place of the bot's comment")
  @Test
  void botsAreTagged() {
    givenGames(
        List.of(
            List.of("Bot_1", "Available", "automated_host"), List.of("anna", "Available", "hi")));

    // sorted by host: anna, then Bot_1
    assertThat(givenPanel().cards())
        .as("a bot's comment only says that it is a bot, a person's says what the game is for")
        .extracting(LobbyCard::tags, LobbyCard::comments)
        .containsExactly(tuple(List.of(), "hi"), tuple(List.of("Bot"), ""));
  }

  /** The games as a guest sees them. */
  private LobbyGamePanel givenPanel() {
    return givenPanel(
        LoginResult.builder()
            .username(UserName.of("guest"))
            .apiKey(ApiKey.of("key"))
            .anonymousLogin(true)
            .build());
  }

  private LobbyGamePanel givenModeratorPanel() {
    return givenPanel(
        LoginResult.builder()
            .username(UserName.of("moderator"))
            .apiKey(ApiKey.of("key"))
            .moderator(true)
            .build());
  }

  private LobbyGamePanel givenPanel(final LoginResult loginResult) {
    return new LobbyGamePanel(
        null, loginResult, tableModel, mock(LobbyGameListingModel.class), Map::of);
  }

  private void givenGames(final List<List<String>> hostAndStatus) {
    games = hostAndStatus;
    when(tableModel.getRowCount()).thenAnswer(call -> games.size());
    when(tableModel.getColumnIndex(any()))
        .thenAnswer(call -> ((Column) call.getArgument(0)).ordinal());
    when(tableModel.getValueAt(anyInt(), anyInt()))
        .thenAnswer(
            call -> {
              final List<String> game = games.get(call.getArgument(0));
              final int column = call.getArgument(1);
              if (column == Column.Host.ordinal()) {
                return game.get(0);
              } else if (column == Column.Status.ordinal()) {
                return game.get(1);
              } else if (column == Column.Comments.ordinal()) {
                return game.size() > 2 ? game.get(2) : "";
              }
              return column == Column.Started.ordinal() ? "10:30" : "";
            });
    lenient()
        .when(tableModel.getGameIdForRow(anyInt()))
        .thenAnswer(call -> games.get(call.getArgument(0)).get(0));
  }

  /** The games in the order the list shows them. */
  private static List<String> shownGameIds(final LobbyGamePanel panel) {
    final var model = panel.getGameList().getList().getModel();
    return IntStream.range(0, model.getSize())
        .mapToObj(index -> model.getElementAt(index).id())
        .toList();
  }
}
