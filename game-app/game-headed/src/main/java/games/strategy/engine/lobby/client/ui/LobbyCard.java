package games.strategy.engine.lobby.client.ui;

import com.google.common.base.Strings;
import java.util.List;
import java.util.Locale;
import lombok.Builder;
import lombok.Singular;

/**
 * An entry of a {@link CardList}, eg a game of the lobby: the title in bold, below it the status
 * and the tags as pills before a line of details, then a line of comments; on the right a short
 * text, eg the number of players. Texts left out are empty.
 *
 * @param id Tells the entry apart from the others, eg to keep it selected when the list changes.
 * @param section The index of the list's section the entry belongs to.
 * @param highlighted Whether the status is in the accent color, eg of a game waiting for players.
 * @param passworded Whether joining needs a password; such entries can be hidden.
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
    String details,
    String comments,
    String side,
    @Singular List<String> maps) {

  public LobbyCard {
    title = Strings.nullToEmpty(title);
    status = Strings.nullToEmpty(status);
    details = Strings.nullToEmpty(details);
    comments = Strings.nullToEmpty(comments);
    side = Strings.nullToEmpty(side);
  }

  /** Whether the search text is part of what the entry shows, whatever the case. */
  boolean matches(final String search) {
    return String.join("\n", title, status, details, comments, String.join("\n", tags))
        .toLowerCase(Locale.ROOT)
        .contains(search.strip().toLowerCase(Locale.ROOT));
  }
}
