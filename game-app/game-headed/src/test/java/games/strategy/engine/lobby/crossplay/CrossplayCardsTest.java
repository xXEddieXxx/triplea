package games.strategy.engine.lobby.crossplay;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import games.strategy.engine.lobby.client.ui.LobbyCard;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Friend;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Game;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Pace;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Seat;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Turn;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import javax.annotation.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class CrossplayCardsTest {
  private static final Seat ALICE_READY = human("Russians", "alice", true);
  private static final Seat BOB = human("Germans", "bob", false);
  private static final Seat FREE = new Seat("Japanese", "OPEN", null, false, false, null, false);
  private static final Seat COMPUTER =
      new Seat("Italians", "HARD_AI", null, false, false, "Axis", false);

  @DisplayName("The lobby lists games with a free seat, full games and running games")
  @Test
  void lobbySections() {
    final List<LobbyCard> cards =
        CrossplayCards.lobbyCards(
            List.of(
                game("open", "lobby", List.of(ALICE_READY, FREE, FREE), null),
                game("full", "lobby", List.of(ALICE_READY, BOB), null),
                game("running", "running", List.of(ALICE_READY, BOB), null),
                game("over", "finished", List.of(ALICE_READY, BOB), null)));

    assertThat(cards)
        .as("as the mobile app words them; a finished game is no game of the lobby")
        .extracting(
            LobbyCard::id,
            LobbyCard::section,
            LobbyCard::status,
            LobbyCard::highlighted,
            LobbyCard::side)
        .containsExactly(
            tuple("open", 0, "2 free", true, "1/3 seats"),
            tuple("full", 1, "Full · 1/2 ready", false, "2/2 seats"),
            tuple("running", 2, "Running", false, "Round 3"));
  }

  @DisplayName("A game says who may join, its pace, its own name and map, and who plays")
  @Test
  void gameTexts() {
    final Game named =
        new Game(
            "g",
            "big_world",
            "Big World 1942",
            "lobby",
            List.of(ALICE_READY, BOB),
            0,
            "password",
            "bob",
            new Pace("daily"),
            null,
            true,
            "Beginners welcome",
            null);

    assertThat(CrossplayCards.lobbyCards(List.of(named)))
        .as("the creator's name is the title, the creator the first player")
        .extracting(
            LobbyCard::title,
            LobbyCard::details,
            LobbyCard::comments,
            LobbyCard::passworded,
            LobbyCard::tags,
            LobbyCard::maps)
        .containsExactly(
            tuple(
                "Beginners welcome",
                "Public  ·  One turn a day  ·  Big World 1942  ·  big_world",
                "bob, alice",
                true,
                List.of("Rated"),
                List.of("big_world", "Big World 1942")));
  }

  @DisplayName("Without a visibility a game is one by invite code, the server's default")
  @Test
  void defaultVisibility() {
    assertThat(CrossplayCards.summary(game("g", "lobby", List.of(FREE), null)))
        .as("the server leaves out values that have their default, also the pace and the rating")
        .isEqualTo("Invite code  ·  Unrated  ·  big_world");
  }

  @DisplayName("The player's games: those waiting for the player first, finished ones last")
  @Test
  void ownGames() {
    final List<Seat> seats = List.of(ALICE_READY, BOB);
    final List<LobbyCard> cards =
        CrossplayCards.gameCards(
            List.of(
                game("mine", "running", seats, new Turn("Russians", "alice", false)),
                game("bobs", "running", seats, new Turn("Germans", "bob", false)),
                game("ai", "running", seats, new Turn("Italians", null, true)),
                game("setup", "lobby", seats, null),
                game("over", "aborted", seats, null)),
            "alice");

    assertThat(cards)
        .as("only the player's own turn is in the accent color; an AI's turn names no player")
        .extracting(LobbyCard::section, LobbyCard::status, LobbyCard::highlighted)
        .containsExactly(
            tuple(0, "Your turn", true),
            tuple(1, "bob to move", false),
            tuple(1, "AI to move", false),
            tuple(2, "Full · 1/2 ready", false),
            tuple(3, "Aborted", false));
  }

  @DisplayName("The nations of a game say who plays them and who is ready")
  @Test
  void seats() {
    final Game game = game("g", "lobby", List.of(ALICE_READY, BOB, FREE, COMPUTER), null);

    assertThat(CrossplayCards.seatCards(game, "alice"))
        .as("a person's seat names the player and the team, a free one invites, an AI is named")
        .extracting(LobbyCard::title, LobbyCard::status, LobbyCard::details)
        .containsExactly(
            tuple("Russians", "Ready", "alice (you)  ·  Allies"),
            tuple("Germans", "Not ready", "bob  ·  Allies"),
            tuple("Japanese", "Free", "Anyone can take it"),
            tuple("Italians", "Computer", "Hard AI  ·  Axis"));
  }

  @DisplayName("Friends: requests first, then who is online, then the others with when last seen")
  @Test
  void friends() {
    final Instant now = Instant.parse("2026-12-13T12:00:00Z");
    final long threeHoursAgo = now.minus(Duration.ofHours(3)).toEpochMilli();

    final List<LobbyCard> cards =
        CrossplayCards.friendCards(
            List.of(
                new Friend("carol", "incoming", false, 0, null, null),
                new Friend("bob", "accepted", true, 2, "playing Big World · round 3", null),
                new Friend("dave", "accepted", false, 0, null, threeHoursAgo)),
            now);

    assertThat(cards)
        .as("an online friend shows what they play, an offline one when they were last seen")
        .extracting(LobbyCard::section, LobbyCard::status, LobbyCard::details, LobbyCard::side)
        .containsExactly(
            tuple(0, "Wants to be your friend", "", ""),
            tuple(1, "Playing", "playing Big World · round 3", "2 unread"),
            tuple(2, "Offline", "Last seen 3 h ago", ""));
  }

  private static Seat human(final String nation, final String username, final boolean ready) {
    return new Seat(nation, "HUMAN", username, ready, false, "Allies", false);
  }

  /** A game as the server sends it when most values have their default. */
  private static Game game(
      final String id, final String status, final List<Seat> seats, final @Nullable Turn turn) {
    return new Game(
        id,
        "big_world",
        "big_world",
        status,
        seats,
        3,
        null,
        "alice",
        null,
        turn,
        false,
        null,
        null);
  }
}
