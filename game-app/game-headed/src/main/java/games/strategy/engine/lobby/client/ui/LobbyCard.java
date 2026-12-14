package games.strategy.engine.lobby.client.ui;

import com.google.common.base.Strings;
import java.util.List;
import java.util.Locale;
import lombok.Builder;
import lombok.Singular;

/**
 * A game of the lobby as the board of {@link LobbyGamePanel} shows it: in the Lobby area's table
 * while it waits for players, else as a row of the Games area. Texts left out are empty.
 *
 * @param id Tells the game apart from the others, eg to join it.
 * @param section 0 for a game waiting for players, 1 for the others.
 * @param highlighted Whether the game waits for players.
 * @param passworded Whether joining needs a password; such games can be hidden.
 * @param host Who hosts the game.
 * @param round The round of a running game, empty before it.
 * @param side How many players are in, eg "3 players".
 * @param action The text of the game's button, eg "Join"; none when empty.
 * @param maps The names of the map or the game whose picture the entry shows, the first installed.
 */
@Builder
public record LobbyCard(
    String id,
    String title,
    int section,
    String status,
    boolean highlighted,
    boolean passworded,
    @Singular List<String> tags,
    String host,
    String round,
    String details,
    String comments,
    String side,
    String action,
    @Singular List<String> maps) {

  public LobbyCard {
    title = Strings.nullToEmpty(title);
    status = Strings.nullToEmpty(status);
    host = Strings.nullToEmpty(host);
    round = Strings.nullToEmpty(round);
    details = Strings.nullToEmpty(details);
    comments = Strings.nullToEmpty(comments);
    side = Strings.nullToEmpty(side);
    action = Strings.nullToEmpty(action);
  }

  /** Whether the search text is part of what the entry shows, whatever the case. */
  boolean matches(final String search) {
    return String.join("\n", title, status, host, details, comments, String.join("\n", tags))
        .toLowerCase(Locale.ROOT)
        .contains(search.strip().toLowerCase(Locale.ROOT));
  }
}
