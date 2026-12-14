package games.strategy.engine.lobby.crossplay;

import games.strategy.engine.lobby.crossplay.CrossplayClient.EndOffer;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Friend;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Game;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Pace;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Seat;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Turn;
import games.strategy.engine.lobby.ui.GameBoard;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.annotation.Nullable;
import lombok.experimental.UtilityClass;

/**
 * What the cards of the cross-platform page say about the games, seats and friends of the TripleA
 * Mobile server, in the words and the order of the mobile app, eg "2 free · Public", "Full · 1/2
 * ready", "bob to move · One turn a day" or "last seen 3 h ago", and which section of a list a game
 * belongs to.
 */
@UtilityClass
class CrossplayCards {
  static final String LOBBY = "lobby";
  static final String RUNNING = "running";
  static final String OPEN_SEAT = "OPEN";
  static final String HUMAN_SEAT = "HUMAN";

  private static final String SEPARATOR = " · ";
  private static final Pattern ROMAN_NUMERAL = Pattern.compile("[ivx]+");

  /** The sections of the player's own games, in the order of the list. */
  enum GamesSection {
    INVITATIONS("Invitations"),
    YOUR_TURN("Your turn"),
    WAITING("Waiting"),
    SETTING_UP("Setting up"),
    FINISHED("Finished");

    private final String title;

    GamesSection(final String title) {
      this.title = title;
    }

    @Override
    public String toString() {
      return title;
    }
  }

  /** The sections of the lobby, in the order of the list. */
  enum LobbySection {
    OPEN("Open games"),
    FULL("Full · waiting for ready"),
    WATCH("Running");

    private final String title;

    LobbySection(final String title) {
      this.title = title;
    }

    @Override
    public String toString() {
      return title;
    }
  }

  /** Where one of the player's own games stands in the Games list. */
  static GamesSection gamesSection(final Game game, final String player) {
    if (invites(game, player)) {
      return GamesSection.INVITATIONS;
    }
    if (LOBBY.equals(game.status())) {
      return GamesSection.SETTING_UP;
    }
    if (!RUNNING.equals(game.status())) {
      return GamesSection.FINISHED;
    }
    return isMyTurn(game, player) ? GamesSection.YOUR_TURN : GamesSection.WAITING;
  }

  /**
   * Where a game stands in the Lobby list; none for a game that does not belong there: a finished
   * one, and a running one of the player's own, which is under Games.
   */
  static Optional<LobbySection> lobbySection(final Game game, final String player) {
    if (LOBBY.equals(game.status())) {
      return Optional.of(freeSeats(game) > 0 ? LobbySection.OPEN : LobbySection.FULL);
    }
    return RUNNING.equals(game.status()) && !hasSeat(game, player)
        ? Optional.of(LobbySection.WATCH)
        : Optional.empty();
  }

  static boolean isMyTurn(final Game game, final String player) {
    final Turn turn = game.turn();
    return RUNNING.equals(game.status())
        && turn != null
        && !turn.ai()
        && player.equals(turn.username());
  }

  /**
   * The archive without the games that want the player again, as the app keeps it: an invitation,
   * or a turn of the player that began after the game was archived; and without the games the
   * server no longer lists.
   *
   * @param archive Game ids with the start of the player's turn they were archived in, see {@link
   *     #turnOf}.
   */
  static Map<String, Long> keptArchive(
      final Map<String, Long> archive, final List<Game> games, final String player) {
    final Map<String, Game> listed =
        games.stream().collect(Collectors.toMap(Game::id, game -> game, (first, second) -> first));
    // in the archive's order, the order of archiving: when it is full the oldest go first
    return archive.entrySet().stream()
        .filter(entry -> listed.containsKey(entry.getKey()))
        .filter(entry -> !invites(listed.get(entry.getKey()), player))
        // while it is not the player's turn the game stays, whenever it was archived; a turn of
        // the player without a start counts as new, so it is never hidden
        .filter(
            entry -> {
              final Game game = listed.get(entry.getKey());
              return !isMyTurn(game, player)
                  || (game.turnSince() != null && turnOf(game, player) == entry.getValue());
            })
        .collect(
            Collectors.toMap(
                Map.Entry::getKey,
                Map.Entry::getValue,
                (first, second) -> first,
                LinkedHashMap::new));
  }

  /** The start of the player's turn in a game; 0 while it is not the player's turn. */
  static long turnOf(final Game game, final String player) {
    return isMyTurn(game, player) ? Optional.ofNullable(game.turnSince()).orElse(0L) : 0L;
  }

  /** Whether the creator gave the player a seat of a game that the player has not accepted yet. */
  static boolean invites(final Game game, final String player) {
    return !invitedSeats(game, player).isEmpty();
  }

  /** The nations the creator gave the player, until the player presses Ready. */
  static List<String> invitedSeats(final Game game, final String player) {
    return LOBBY.equals(game.status())
        ? game.seats().stream()
            .filter(seat -> player.equals(seat.username()) && seat.invited())
            .map(Seat::nation)
            .toList()
        : List.of();
  }

  /** Only who plays a game may read and write its chat. */
  static boolean hasSeat(final Game game, final String player) {
    return game.seats().stream().anyMatch(seat -> player.equalsIgnoreCase(seat.username()));
  }

  private static long freeSeats(final Game game) {
    return game.seats().stream().filter(seat -> OPEN_SEAT.equals(seat.kind())).count();
  }

  /** The creator's name for the game, or else the game's own, as players read it. */
  static String title(final Game game) {
    return displayName(Optional.ofNullable(game.title()).orElse(game.gameName()));
  }

  /** A name of a map file as players read it: "UK_Pacific" is "UK Pacific". */
  static String displayName(final String name) {
    return GameBoard.readableName(name);
  }

  /** A map's folder name as a title: "world_war_ii_classic" is "World War II Classic". */
  static String mapTitle(final String mapName) {
    return Stream.of(displayName(mapName).split(" "))
        .filter(word -> !word.isEmpty())
        .map(
            word ->
                ROMAN_NUMERAL.matcher(word.toLowerCase(Locale.ROOT)).matches()
                    ? word.toUpperCase(Locale.ROOT)
                    : word.substring(0, 1).toUpperCase(Locale.ROOT) + word.substring(1))
        .collect(Collectors.joining(" "));
  }

  /**
   * The second line of a game's card: whose turn it is and the pace, how far the setup is, or how a
   * finished game ended for the player; a rated game says so first.
   */
  static String statusLine(final Game game, final String player) {
    final String status = gameStatus(game, player);
    return game.rated() && !status.isEmpty() ? "Rated" + SEPARATOR + status : status;
  }

  private static String gameStatus(final Game game, final String player) {
    return switch (game.status()) {
      case RUNNING -> runningStatus(game, player);
      case LOBBY -> {
        final long free = freeSeats(game);
        final List<Seat> humans =
            game.seats().stream().filter(seat -> HUMAN_SEAT.equals(seat.kind())).toList();
        yield join(
            free > 0
                ? free + " free" + SEPARATOR + visibility(game)
                : "Full"
                    + SEPARATOR
                    + humans.stream().filter(Seat::ready).count()
                    + "/"
                    + humans.size()
                    + " ready",
            game.timeControl() == null ? "" : pace(game.timeControl()));
      }
      case "finished" -> result(game, player);
      default ->
          game.status().substring(0, 1).toUpperCase(Locale.ROOT) + game.status().substring(1);
    };
  }

  private static String runningStatus(final Game game, final String player) {
    final Turn turn = game.turn();
    if (turn == null) {
      return "";
    }
    final String who =
        turn.ai()
            ? "AI to move"
            : player.equals(turn.username())
                ? "Your turn"
                : Optional.ofNullable(turn.username()).orElse(displayName(turn.nation()))
                    + " to move";
    return join(
        // an open offer to end the game comes first: it wants an answer whoever is to move
        game.endOffer() == null ? "" : endOffer(game.endOffer(), player),
        who,
        game.timeControl() == null ? "" : pace(game.timeControl()));
  }

  /** Who offers what, eg "bob offers a draw". */
  static String endOffer(final EndOffer offer, final String player) {
    if (offer.by().equals(player)) {
      return offer.draw() ? "You offered a draw" : "You asked to cancel the game";
    }
    return offer.by() + (offer.draw() ? " offers a draw" : " wants to cancel the game");
  }

  /** How a finished game ended for the player: "Won", "Lost", "Resigned" or who won. */
  static String result(final Game game, final String player) {
    final List<String> winners = Optional.ofNullable(game.winners()).orElse(List.of());
    final List<String> mine =
        game.seats().stream()
            .filter(seat -> player.equals(seat.username()))
            .map(Seat::nation)
            .toList();
    // as in the statistics: giving up stays a resignation even if the team won later
    if (game.seats().stream().anyMatch(seat -> player.equals(seat.username()) && seat.resigned())) {
      return "Resigned";
    }
    if (winners.isEmpty()) {
      return "No winner";
    }
    if (winners.stream().anyMatch(mine::contains)) {
      return "Won";
    }
    return mine.isEmpty()
        ? "Won by "
            + winners.stream().map(CrossplayCards::displayName).collect(Collectors.joining(", "))
        : "Lost";
  }

  /**
   * The second line of a running game of others in the lobby: the section's heading says "Running"
   * already, so only what is special about it.
   */
  static String watchStatus(final Game game) {
    return join(
        game.allowsSpectators() ? "Running" : "No spectators",
        game.timeControl() == null ? "" : pace(game.timeControl()));
  }

  /** The third line of a game's card: the scenario if the game has a name, the map, the round. */
  static String details(final Game game) {
    return join(
        game.title() == null ? "" : displayName(game.gameName()),
        mapTitle(game.mapName()).equalsIgnoreCase(displayName(game.gameName()))
            ? ""
            : mapTitle(game.mapName()),
        game.round() > 0 ? "Round " + game.round() : "");
  }

  /** As {@link #details}, after who is in: so a game and its players are seen at once. */
  static String detailsWithPlayers(final Game game) {
    return join(String.join(", ", players(game)), details(game));
  }

  /** The players of the game, its creator first. */
  private static List<String> players(final Game game) {
    return Stream.concat(
            Stream.ofNullable(game.creator()),
            game.seats().stream().map(Seat::username).filter(Objects::nonNull))
        .filter(name -> !name.isBlank())
        .distinct()
        .toList();
  }

  /** Whether a text of the search is in the game's name, scenario, map or one of its players. */
  static boolean matches(final Game game, final String search) {
    final String text = search.strip().toLowerCase(Locale.ROOT);
    return Stream.concat(
            Stream.of(game.title(), game.gameName(), displayName(game.mapName())),
            players(game).stream())
        .filter(Objects::nonNull)
        .anyMatch(value -> value.toLowerCase(Locale.ROOT).contains(text));
  }

  /** A game's settings in one line, eg "Public · One turn a day · Unrated". */
  static String summary(final Game game) {
    final int changedRules = game.options() == null ? 0 : game.options().size();
    return join(
        visibility(game),
        game.timeControl() == null ? "" : pace(game.timeControl()),
        game.rated() ? "Rated" : "Unrated",
        changedRules > 0 ? changedRules + " rules changed" : "");
  }

  private static String visibility(final Game game) {
    return switch (Optional.ofNullable(game.visibility()).orElse("link")) {
      case "public" -> "Public";
      case "friends" -> "Friends";
      case "password" -> "Password";
      default -> "Invite code";
    };
  }

  /** The game's pace in a word or two, eg "Live"; empty for a game without one. */
  static String paceOf(final Game game) {
    return game.timeControl() == null ? "" : pace(game.timeControl());
  }

  /** The seats of a game in a column of the lobby: "2 of 5 free", "Full" or "4 nations". */
  static String seats(final Game game) {
    final long free = freeSeats(game);
    if (LOBBY.equals(game.status())) {
      return free > 0 ? free + " of " + game.seats().size() + " free" : "Full";
    }
    final int nations = game.seats().size();
    return nations + (nations == 1 ? " nation" : " nations");
  }

  /**
   * Who plays what in one of the player's games: the player's nations, then the others, eg
   * "Germans, Italians · vs bob, Fast AI".
   */
  static String sides(final Game game, final String player) {
    final String mine =
        game.seats().stream()
            .filter(seat -> player.equalsIgnoreCase(seat.username()))
            .map(seat -> displayName(seat.nation()))
            .collect(Collectors.joining(", "));
    final String others =
        game.seats().stream()
            .filter(seat -> !player.equalsIgnoreCase(seat.username()))
            .filter(seat -> !OPEN_SEAT.equals(seat.kind()))
            .map(seat -> HUMAN_SEAT.equals(seat.kind()) ? seat.username() : aiName(seat.kind()))
            .filter(Objects::nonNull)
            .distinct()
            .collect(Collectors.joining(", "));
    return join(mine, others.isEmpty() ? "" : "vs " + others);
  }

  private static String pace(final Pace pace) {
    return switch (pace.type()) {
      case "live" -> "Live";
      case "hours" -> "A few hours";
      case "daily" -> "One turn a day";
      case "blitz" -> "Blitz";
      case "rapid" -> "Rapid";
      case "correspondence" -> "Daily";
      default -> pace.type();
    };
  }

  private static String join(final String... parts) {
    return Stream.of(parts).filter(part -> !part.isBlank()).collect(Collectors.joining(SEPARATOR));
  }

  /** Who holds a seat, under the nation's name. */
  static String holder(final Seat seat, final String player) {
    if (OPEN_SEAT.equals(seat.kind())) {
      return "Anyone can take it";
    }
    if (HUMAN_SEAT.equals(seat.kind())) {
      return Optional.ofNullable(seat.username()).orElse("")
          + (player.equals(seat.username()) ? " (you)" : "");
    }
    return aiName(seat.kind());
  }

  private static String aiName(final String kind) {
    return switch (kind) {
      case "EASY_AI" -> "Easy AI";
      case "FAST_AI" -> "Fast AI";
      case "HARD_AI" -> "Hard AI";
      case "DOES_NOTHING" -> "Does nothing";
      default -> kind;
    };
  }

  /**
   * How far a seat is, on its pill: "Free", "Computer", and for a player while the players gather
   * "Ready", "Invited" or "Not ready"; "Resigned" in a running game; else nothing.
   */
  static String seatStatus(final Game game, final Seat seat) {
    if (OPEN_SEAT.equals(seat.kind())) {
      return "Free";
    }
    if (!HUMAN_SEAT.equals(seat.kind())) {
      return "Computer";
    }
    if (seat.resigned()) {
      return "Resigned";
    }
    if (!LOBBY.equals(game.status())) {
      return "";
    }
    return seat.ready() ? "Ready" : seat.invited() ? "Invited" : "Not ready";
  }

  /**
   * An alliance above its nations: how many of its seats are free, else who plays it, eg "All 2
   * free", "1 of 3 free" or "alice (you), Fast AI".
   */
  static String alliance(final List<Seat> seats, final String player) {
    final long free = seats.stream().filter(seat -> OPEN_SEAT.equals(seat.kind())).count();
    if (free == seats.size()) {
      return "All " + free + " free";
    }
    return free > 0
        ? free + " of " + seats.size() + " free"
        : seats.stream()
            .map(seat -> holder(seat, player))
            .distinct()
            .collect(Collectors.joining(", "));
  }

  /** The line under a friend's name: a request, what an online friend does, or when one left. */
  static String friendStatus(final Friend friend, final Instant now) {
    return switch (friend.status()) {
      case "incoming" -> "wants to be your friend";
      case "outgoing" -> "request sent";
      default ->
          friend.online()
              ? Optional.ofNullable(friend.activity()).orElse("online")
              : lastSeen(friend.lastSeen(), now);
    };
  }

  private static String lastSeen(final @Nullable Long lastSeen, final Instant now) {
    if (lastSeen == null) {
      return "offline";
    }
    final Duration time = Duration.between(Instant.ofEpochMilli(lastSeen), now);
    if (time.toMinutes() < 1) {
      return "last seen just now";
    }
    if (time.toHours() < 1) {
      return "last seen " + time.toMinutes() + " min ago";
    }
    return time.toDays() < 1
        ? "last seen " + time.toHours() + " h ago"
        : "last seen " + time.toDays() + " d ago";
  }
}
