package games.strategy.engine.lobby.crossplay;

import static org.assertj.core.api.Assertions.assertThat;

import games.strategy.engine.lobby.crossplay.CrossplayCards.GamesSection;
import games.strategy.engine.lobby.crossplay.CrossplayCards.LobbySection;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Friend;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Game;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Pace;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Seat;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Turn;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.annotation.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class CrossplayCardsTest {
  private static final Seat ALICE_READY = human("Russians", "alice", true);
  private static final Seat BOB = human("Germans", "bob", false);
  private static final Seat FREE = Seat.builder().nation("Japanese").kind("OPEN").build();
  private static final Seat COMPUTER =
      Seat.builder().nation("Italians").kind("HARD_AI").team("Axis").build();

  @DisplayName("The lobby lists games with a free seat, full games and running games of others")
  @Test
  void lobbySections() {
    final List<Game> games =
        List.of(
            game("open", "lobby", List.of(ALICE_READY, FREE, FREE), null),
            game("full", "lobby", List.of(ALICE_READY, BOB), null),
            game("running", "running", List.of(BOB, COMPUTER), null),
            game("mine", "running", List.of(ALICE_READY, BOB), null),
            game("over", "finished", List.of(ALICE_READY, BOB), null));

    assertThat(games.stream().map(game -> CrossplayCards.lobbySection(game, "alice")))
        .as("alice's running game is under Games; a finished game is no game of the lobby")
        .containsExactly(
            Optional.of(LobbySection.OPEN),
            Optional.of(LobbySection.FULL),
            Optional.of(LobbySection.WATCH),
            Optional.empty(),
            Optional.empty());
  }

  @DisplayName("The player's games: invitations and the player's turn first, finished ones last")
  @Test
  void gamesSections() {
    final List<Seat> seats = List.of(ALICE_READY, BOB);
    final Seat invited =
        Seat.builder().nation("Russians").kind("HUMAN").username("alice").invited(true).build();
    final List<Game> games =
        List.of(
            game("invited", "lobby", List.of(invited, BOB), null),
            game("mine", "running", seats, new Turn("Russians", "alice", false)),
            game("bobs", "running", seats, new Turn("Germans", "bob", false)),
            game("setup", "lobby", seats, null),
            game("over", "aborted", seats, null));

    assertThat(games.stream().map(game -> CrossplayCards.gamesSection(game, "alice")))
        .as("as the app sorts them")
        .containsExactly(
            GamesSection.INVITATIONS,
            GamesSection.YOUR_TURN,
            GamesSection.WAITING,
            GamesSection.SETTING_UP,
            GamesSection.FINISHED);
  }

  @DisplayName("The status line says whose turn it is, how far the setup is, or how a game ended")
  @Test
  void statusLines() {
    final List<Seat> seats = List.of(ALICE_READY, BOB);
    final Game daily =
        game("g", "running", seats, new Turn("Germans", "bob", false)).toBuilder()
            .timeControl(new Pace("daily"))
            .rated(true)
            .build();

    assertThat(
            List.of(
                CrossplayCards.statusLine(daily, "alice"),
                CrossplayCards.statusLine(
                    game("g", "running", seats, new Turn("Italians", null, true)), "alice"),
                CrossplayCards.statusLine(
                    game("g", "lobby", List.of(ALICE_READY, FREE, FREE), null).toBuilder()
                        .visibility("public")
                        .build(),
                    "alice"),
                CrossplayCards.statusLine(game("g", "lobby", seats, null), "alice")))
        .as("in the app's words; a rated game says so first")
        .containsExactly(
            "Rated · bob to move · One turn a day",
            "AI to move",
            "2 free · Public",
            "Full · 1/2 ready");
  }

  @DisplayName("A finished game is won, lost or given up by the player, or won by others")
  @Test
  void results() {
    final Game finished =
        game("g", "finished", List.of(ALICE_READY, BOB), null).toBuilder()
            .winners(List.of("Germans"))
            .build();
    final Game resigned =
        finished.toBuilder()
            .seats(
                List.of(
                    ALICE_READY,
                    Seat.builder()
                        .nation("Germans")
                        .kind("HUMAN")
                        .username("bob")
                        .resigned(true)
                        .build()))
            .build();

    assertThat(
            List.of(
                CrossplayCards.result(finished, "bob"),
                CrossplayCards.result(finished, "alice"),
                CrossplayCards.result(resigned, "bob"),
                CrossplayCards.result(finished, "carol")))
        .as("giving up stays a resignation even if the team won later")
        .containsExactly("Won", "Lost", "Resigned", "Won by Germans");
  }

  @DisplayName("A game names its scenario if it has a name of its own, its map and round")
  @Test
  void details() {
    final Game named =
        Game.builder()
            .id("g")
            .mapName("world_war_ii_classic")
            .gameName("Classic: Iron Blitz")
            .status("running")
            .seats(List.of(ALICE_READY, BOB))
            .creator("bob")
            .round(3)
            .title("Beginners welcome")
            .build();

    assertThat(List.of(CrossplayCards.details(named), CrossplayCards.detailsWithPlayers(named)))
        .as("the map's folder as a title, the creator first among the players")
        .containsExactly(
            "Classic: Iron Blitz · World War II Classic · Round 3",
            "bob, alice · Classic: Iron Blitz · World War II Classic · Round 3");
  }

  @DisplayName("A game without a name of its own is titled by its scenario as players read it")
  @Test
  void readableTitle() {
    final Game unnamed =
        Game.builder()
            .id("g")
            .mapName("world_war_ii_v3")
            .gameName("WWII_Oil_and_Snow_April_1941")
            .status("running")
            .seats(List.of(ALICE_READY, BOB))
            .build();

    assertThat(CrossplayCards.title(unnamed))
        .as("the server's file-like name with spaces, on the board, the chat tab and tool tips")
        .isEqualTo("WWII Oil and Snow April 1941");
  }

  @DisplayName("Without a visibility a game is one by invite code, the server's default")
  @Test
  void defaultVisibility() {
    assertThat(CrossplayCards.summary(game("g", "lobby", List.of(FREE), null)))
        .as("the server leaves out values that have their default, also the pace and the rating")
        .isEqualTo("Invite code · Unrated");
  }

  @DisplayName("The search finds a game by its name, map or a player")
  @Test
  void search() {
    final Game game = game("g", "lobby", List.of(ALICE_READY, BOB), null);

    assertThat(
            List.of(
                CrossplayCards.matches(game, "BOB"),
                CrossplayCards.matches(game, "big world"),
                CrossplayCards.matches(game, "carol")))
        .as("case does not matter, nor the map's underscores")
        .containsExactly(true, true, false);
  }

  @DisplayName("A nation says who plays it and how far they are; an alliance how many are free")
  @Test
  void seats() {
    final Game game = game("g", "lobby", List.of(ALICE_READY, BOB, FREE, COMPUTER), null);

    assertThat(
            game.seats().stream()
                .map(
                    seat ->
                        CrossplayCards.holder(seat, "alice")
                            + " / "
                            + CrossplayCards.seatStatus(game, seat)))
        .as("a free seat invites, an AI is named")
        .containsExactly(
            "alice (you) / Ready",
            "bob / Not ready",
            "Anyone can take it / Free",
            "Hard AI / Computer");
    assertThat(
            List.of(
                CrossplayCards.alliance(List.of(FREE, FREE), "alice"),
                CrossplayCards.alliance(List.of(ALICE_READY, FREE), "alice"),
                CrossplayCards.alliance(List.of(ALICE_READY, COMPUTER), "alice")))
        .as("as the app's alliance rows")
        .containsExactly("All 2 free", "1 of 2 free", "alice (you), Hard AI");
  }

  @DisplayName("A friend's line: the request, what an online friend plays, when one was last seen")
  @Test
  void friendLines() {
    final Instant now = Instant.parse("2026-12-13T12:00:00Z");
    final long threeHoursAgo = now.minus(Duration.ofHours(3)).toEpochMilli();

    assertThat(
            List.of(
                    Friend.builder().username("carol").status("incoming").build(),
                    Friend.builder()
                        .username("bob")
                        .status("accepted")
                        .online(true)
                        .activity("playing Big World · round 3")
                        .build(),
                    Friend.builder().username("eve").status("accepted").online(true).build(),
                    Friend.builder()
                        .username("dave")
                        .status("accepted")
                        .lastSeen(threeHoursAgo)
                        .build())
                .stream()
                .map(friend -> CrossplayCards.friendStatus(friend, now)))
        .as("as the app words them")
        .containsExactly(
            "wants to be your friend",
            "playing Big World · round 3",
            "online",
            "last seen 3 h ago");
  }

  @DisplayName("The archive gives back a game that wants the player again or is gone")
  @Test
  void archiveKeepsQuietGames() {
    final List<Seat> seats = List.of(ALICE_READY, BOB);
    final Game bobsTurn = game("bobs", "running", seats, new Turn("Germans", "bob", false));
    final Game sameTurn =
        game("same", "running", seats, new Turn("Russians", "alice", false)).toBuilder()
            .turnSince(7L)
            .build();
    final Game newTurn = sameTurn.toBuilder().id("new").turnSince(9L).build();
    final Game turnPassed =
        sameTurn.toBuilder().id("passed").turn(new Turn("Germans", "bob", false)).build();
    final Game turnWithoutStart = sameTurn.toBuilder().id("nostart").turnSince(null).build();
    final Game invited =
        game(
            "invited",
            "lobby",
            List.of(
                Seat.builder()
                    .nation("Russians")
                    .kind("HUMAN")
                    .username("alice")
                    .invited(true)
                    .build()),
            null);

    assertThat(
            CrossplayCards.keptArchive(
                Map.of(
                    "bobs", 0L, "same", 7L, "new", 7L, "passed", 7L, "nostart", 0L, "invited", 0L,
                    "gone", 0L),
                List.of(bobsTurn, sameTurn, newTurn, turnPassed, turnWithoutStart, invited),
                "alice"))
        .as(
            "archived in alice's turn 7: it stays through that turn and bob's, not her turn 9;"
                + " a turn of hers without a start is never hidden")
        .containsOnlyKeys("bobs", "same", "passed");
  }

  @DisplayName("A map's folder name reads as a title")
  @Test
  void mapTitles() {
    assertThat(
            List.of(
                CrossplayCards.mapTitle("world_war_ii_classic"),
                CrossplayCards.mapTitle("the_pact_of_steel")))
        .as("Roman numerals stay in capitals")
        .containsExactly("World War II Classic", "The Pact Of Steel");
  }

  private static Seat human(final String nation, final String username, final boolean ready) {
    return Seat.builder()
        .nation(nation)
        .kind("HUMAN")
        .username(username)
        .ready(ready)
        .team("Allies")
        .build();
  }

  /** A game as the server sends it when most values have their default. */
  private static Game game(
      final String id, final String status, final List<Seat> seats, final @Nullable Turn turn) {
    return Game.builder()
        .id(id)
        .mapName("big_world")
        .gameName("big_world")
        .status(status)
        .seats(seats)
        .round(3)
        .creator("alice")
        .turn(turn)
        .build();
  }
}
