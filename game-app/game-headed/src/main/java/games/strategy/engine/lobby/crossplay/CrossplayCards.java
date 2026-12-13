package games.strategy.engine.lobby.crossplay;

import games.strategy.engine.lobby.client.ui.LobbyCard;
import games.strategy.engine.lobby.client.ui.LobbyCard.LobbyCardBuilder;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Friend;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Game;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Pace;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Seat;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Turn;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.annotation.Nullable;
import lombok.experimental.UtilityClass;

/**
 * The games, friends and nations of the TripleA Mobile server as the cards of the cross-platform
 * page, with the words the mobile app uses for them, eg "2 free", "Full · 1/2 ready" or "One turn a
 * day".
 */
@UtilityClass
class CrossplayCards {
  static final List<String> LOBBY_SECTIONS =
      List.of("Open games", "Full · waiting for ready", "Running");
  static final List<String> GAMES_SECTIONS =
      List.of("Your turn", "Waiting", "Setting up", "Finished");
  static final List<String> FRIENDS_SECTIONS = List.of("Requests", "Online", "Offline");
  static final List<String> SEATS_SECTIONS = List.of("Nations");

  private static final String SEPARATOR = "  ·  ";
  private static final String LOBBY = "lobby";
  private static final String RUNNING = "running";
  private static final String OPEN_SEAT = "OPEN";
  private static final String HUMAN_SEAT = "HUMAN";

  /** The games of the lobby: those with a free seat, the full ones, then the running ones. */
  static List<LobbyCard> lobbyCards(final List<Game> lobby) {
    return lobby.stream()
        .filter(game -> LOBBY.equals(game.status()) || RUNNING.equals(game.status()))
        .map(
            game ->
                LOBBY.equals(game.status())
                    ? newSetupCard(game, freeSeats(game) > 0 ? 0 : 1)
                    : newCard(game, 2).status("Running").build())
        .toList();
  }

  /** The player's own games: those waiting for the player first. */
  static List<LobbyCard> gameCards(final List<Game> games, final String player) {
    return games.stream().map(game -> gameCard(game, player)).toList();
  }

  private static LobbyCard gameCard(final Game game, final String player) {
    if (LOBBY.equals(game.status())) {
      return newSetupCard(game, 2);
    }
    if (!RUNNING.equals(game.status())) {
      final List<String> winners = Optional.ofNullable(game.winners()).orElse(List.of());
      return newCard(game, 3)
          .status("aborted".equals(game.status()) ? "Aborted" : "Finished")
          .comments(winners.isEmpty() ? players(game) : "Won by " + String.join(", ", winners))
          .build();
    }
    final Turn turn = game.turn();
    if (turn != null && !turn.ai() && player.equals(turn.username())) {
      return newCard(game, 0).status("Your turn").highlighted(true).build();
    }
    return newCard(game, 1)
        .status(
            turn == null
                ? "Running"
                : turn.ai() || turn.username() == null
                    ? "AI to move"
                    : turn.username() + " to move")
        .build();
  }

  /** A game whose players still gather: how many seats are free, or how many players are ready. */
  private static LobbyCard newSetupCard(final Game game, final int section) {
    final long free = freeSeats(game);
    final List<Seat> humans =
        game.seats().stream().filter(seat -> HUMAN_SEAT.equals(seat.kind())).toList();
    return newCard(game, section)
        .status(
            free > 0
                ? free + " free"
                : "Full · "
                    + humans.stream().filter(Seat::ready).count()
                    + "/"
                    + humans.size()
                    + " ready")
        .highlighted(free > 0)
        .side((game.seats().size() - free) + "/" + game.seats().size() + " seats")
        .build();
  }

  private static long freeSeats(final Game game) {
    return game.seats().stream().filter(seat -> OPEN_SEAT.equals(seat.kind())).count();
  }

  /** What every card of a game shows: its name, settings, map, players and picture. */
  private static LobbyCardBuilder newCard(final Game game, final int section) {
    final boolean passworded = "password".equals(game.visibility());
    return LobbyCard.builder()
        .id(game.id())
        .title(title(game))
        .section(section)
        .passworded(passworded)
        .tags(game.rated() ? List.of("Rated") : List.of())
        .details(
            join(
                // a card says by itself that it needs a password
                passworded ? "Public" : visibility(game),
                pace(game.timeControl()),
                // the game's own name, if the creator's name for the game is the title
                game.title() == null ? "" : game.gameName(),
                game.mapName().equalsIgnoreCase(game.gameName()) ? "" : game.mapName()))
        .comments(players(game))
        .side(LOBBY.equals(game.status()) ? "" : "Round " + game.round())
        .map(game.mapName())
        .map(game.gameName());
  }

  /** The creator's name for the game, or else the game's own. */
  static String title(final Game game) {
    return Optional.ofNullable(game.title()).orElse(game.gameName());
  }

  /** A game in one line, eg "Public · Live · Rated · Big World". */
  static String summary(final Game game) {
    return join(
        visibility(game),
        pace(game.timeControl()),
        game.rated() ? "Rated" : "Unrated",
        game.mapName());
  }

  private static String visibility(final Game game) {
    return switch (Optional.ofNullable(game.visibility()).orElse("link")) {
      case "public" -> "Public";
      case "friends" -> "Friends";
      // everyone sees the game, joining needs the password
      case "password" -> "Public with password";
      default -> "Invite code";
    };
  }

  private static String pace(final @Nullable Pace pace) {
    if (pace == null) {
      return "";
    }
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

  /** The players of the game, its creator first. */
  private static String players(final Game game) {
    return Stream.concat(
            Stream.ofNullable(game.creator()),
            game.seats().stream().map(Seat::username).filter(Objects::nonNull))
        .filter(name -> !name.isBlank())
        .distinct()
        .collect(Collectors.joining(", "));
  }

  private static String join(final String... parts) {
    return Stream.of(parts).filter(part -> !part.isBlank()).collect(Collectors.joining(SEPARATOR));
  }

  /** The nations of a game and who plays each. */
  static List<LobbyCard> seatCards(final Game game, final String player) {
    return game.seats().stream().map(seat -> seatCard(game, seat, player)).toList();
  }

  private static LobbyCard seatCard(final Game game, final Seat seat, final String player) {
    final LobbyCardBuilder card = LobbyCard.builder().id(seat.nation()).title(seat.nation());
    if (OPEN_SEAT.equals(seat.kind())) {
      return card.status("Free").highlighted(true).details("Anyone can take it").build();
    }
    if (!HUMAN_SEAT.equals(seat.kind())) {
      return card.status("Computer").details(join(aiName(seat.kind()), team(seat))).build();
    }
    final boolean gathering = LOBBY.equals(game.status());
    return card.status(
            seat.resigned()
                ? "Resigned"
                : !gathering
                    ? ""
                    : seat.ready() ? "Ready" : seat.invited() ? "Invited" : "Not ready")
        .highlighted(gathering && seat.ready())
        .details(
            join(
                Optional.ofNullable(seat.username()).orElse("")
                    + (player.equals(seat.username()) ? " (you)" : ""),
                team(seat)))
        .build();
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

  private static String team(final Seat seat) {
    // a nation without an alliance is its own team
    return seat.team() == null || seat.team().equals(seat.nation()) ? "" : seat.team();
  }

  /** The friends: requests first, then who is online, then the others. */
  static List<LobbyCard> friendCards(final List<Friend> friends, final Instant now) {
    return friends.stream().map(friend -> friendCard(friend, now)).toList();
  }

  private static LobbyCard friendCard(final Friend friend, final Instant now) {
    final LobbyCardBuilder card =
        LobbyCard.builder()
            .id(friend.username())
            .title(friend.username())
            .side(friend.unread() > 0 ? friend.unread() + " unread" : "");
    if ("incoming".equals(friend.status())) {
      return card.section(0).status("Wants to be your friend").highlighted(true).build();
    }
    if ("outgoing".equals(friend.status())) {
      return card.section(0).status("Request sent").build();
    }
    if (friend.online()) {
      return card.section(1)
          .status(friend.activity() == null ? "Online" : "Playing")
          .highlighted(true)
          .details(Optional.ofNullable(friend.activity()).orElse(""))
          .build();
    }
    return card.section(2)
        .status("Offline")
        .details(
            friend.lastSeen() == null
                ? ""
                : "Last seen "
                    + ago(Duration.between(Instant.ofEpochMilli(friend.lastSeen()), now)))
        .build();
  }

  private static String ago(final Duration time) {
    if (time.toMinutes() < 1) {
      return "just now";
    }
    if (time.toHours() < 1) {
      return time.toMinutes() + " min ago";
    }
    return time.toDays() < 1 ? time.toHours() + " h ago" : time.toDays() + " d ago";
  }
}
