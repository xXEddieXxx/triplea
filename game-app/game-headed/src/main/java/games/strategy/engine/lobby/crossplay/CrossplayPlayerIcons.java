package games.strategy.engine.lobby.crossplay;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import javax.annotation.Nullable;
import javax.swing.Icon;
import javax.swing.SwingUtilities;

/**
 * Which profile icon each player has. The server names most players without their icon, eg the
 * player of a seat or the writer of a chat message; those are asked for in the background, all that
 * are missing with one request, and until the answer is there a player shows as the first letter of
 * the name. For the event thread only.
 */
final class CrossplayPlayerIcons {
  private static final int NAMES_PER_REQUEST = 50;

  private final CrossplaySession session;
  private final Runnable changed;
  private final Map<String, String> known = new HashMap<>();
  private final Set<String> wanted = new HashSet<>();
  private boolean asking;

  /**
   * @param changed Runs on the event thread whenever icons became known: show the players again.
   */
  CrossplayPlayerIcons(final CrossplaySession session, final Runnable changed) {
    this.session = session;
    this.changed = changed;
  }

  /** The round picture of a player, see {@link CrossplayIcons#avatar(String, String, int)}. */
  Icon avatar(final String username, final int size) {
    return CrossplayIcons.avatar(username, of(username).orElse(null), size);
  }

  /** The icon id of a player; none while it is not known, it is asked for then. */
  Optional<String> of(final String username) {
    final Optional<String> icon = Optional.ofNullable(known.get(key(username)));
    if (icon.isEmpty() && wanted.add(username)) {
      ask();
    }
    return icon;
  }

  /** An icon the server sent along, eg with a friend or a profile. */
  void learn(final String username, final @Nullable String icon) {
    if (icon != null) {
      final String before = known.put(key(username), icon);
      // a player picked another icon: the places that show the old one paint again
      if (before != null && !before.equals(icon)) {
        changed.run();
      }
    }
  }

  private static String key(final String username) {
    return username.toLowerCase(Locale.ROOT);
  }

  private void ask() {
    if (asking || wanted.isEmpty()) {
      return;
    }
    asking = true;
    // the server answers for that many names of a request, the others are asked for next
    final List<String> names = wanted.stream().limit(NAMES_PER_REQUEST).toList();
    CompletableFuture.supplyAsync(
            () -> session.call((api, token) -> api.icons(token, String.join(",", names))))
        .whenComplete(
            (icons, error) ->
                SwingUtilities.invokeLater(
                    () -> {
                      asking = false;
                      wanted.removeAll(names);
                      if (error == null) {
                        // a name the server does not know, eg of a deleted account, is not asked
                        // for again
                        icons.forEach((name, icon) -> known.put(key(name), icon));
                        names.forEach(name -> known.putIfAbsent(key(name), CrossplayIcons.DEFAULT));
                        changed.run();
                      }
                      ask();
                    }));
  }
}
