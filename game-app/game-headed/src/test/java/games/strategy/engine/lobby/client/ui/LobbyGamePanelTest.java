package games.strategy.engine.lobby.client.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import games.strategy.engine.lobby.client.login.LoginResult;
import games.strategy.engine.lobby.client.ui.LobbyGamePanel.Section;
import games.strategy.engine.lobby.client.ui.LobbyGameTableModel.Column;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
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

  @DisplayName("The one page of the board has the open games, then the running ones")
  @Test
  void sectionsOfOnePage() {
    givenGames(
        List.of(
            List.of("anna", "In Progress"),
            List.of("Zed", "Waiting"),
            List.of("Bot_2", "Available")));

    final LobbyGamePanel panel = givenPanel();

    assertThat(shownBySection(panel))
        .as("no Games | Lobby split: the open games and the running ones share the page, by host")
        .containsExactly(List.of(), List.of("Bot_2", "Zed"), List.of("anna"));
  }

  @DisplayName("A game the player hosts is on top of the page, also while it waits for players")
  @Test
  void hostedGamesAreThePlayers() {
    givenGames(List.of(List.of("anna", "In Progress"), List.of("guest", "Waiting")));

    final LobbyGamePanel panel = givenPanel();

    assertThat(shownBySection(panel))
        .as("the guest hosts a game: it is the guest's own, not one to join")
        .containsExactly(List.of("guest"), List.of(), List.of("anna"));
  }

  @DisplayName("The search of the bar keeps the games whose texts have it")
  @Test
  void search() {
    givenGames(
        List.of(
            List.of("anna", "Waiting", "pacific"),
            List.of("bob", "Waiting", "europe"),
            List.of("carl", "In Progress", "pacific")));
    final LobbyGamePanel panel = givenPanel();

    panel.search(" PACIFIC ");

    assertThat(shownBySection(panel))
        .as("whatever the case and the spaces, in every section")
        .containsExactly(List.of(), List.of("anna"), List.of("carl"));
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

  @DisplayName("An open game is highlighted under Open games with Join, a running one has Watch")
  @Test
  void sections() {
    givenGames(List.of(List.of("anna", "Available"), List.of("bob", "In Progress")));

    assertThat(givenPanel().cards())
        .as("the accent color and the main button mark the games a player can join")
        .extracting(
            LobbyCard::section, LobbyCard::highlighted, LobbyCard::status, LobbyCard::action)
        .containsExactly(
            tuple(0, true, "Available", "Join"), tuple(1, false, "In Progress", "Watch"));
  }

  @DisplayName("A game that started moves from the open games to the running ones")
  @Test
  void startedGamesMove() {
    givenGames(List.of(List.of("anna", "Available"), List.of("bob", "Available")));
    final LobbyGamePanel panel = givenPanel();

    games = List.of(List.of("anna", "In Progress"), List.of("bob", "Available"));
    panel.gamesChanged();

    assertThat(shownBySection(panel))
        .as("the lobby updates its games all the time")
        .containsExactly(List.of(), List.of("bob"), List.of("anna"));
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

  /** The games' ids of each section of the page, top to bottom. */
  private static List<List<String>> shownBySection(final LobbyGamePanel panel) {
    return Stream.of(Section.values())
        .map(section -> panel.shownIn(section).stream().map(LobbyCard::id).toList())
        .toList();
  }
}
