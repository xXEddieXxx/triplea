package games.strategy.engine.lobby.crossplay;

import games.strategy.triplea.settings.ClientSetting;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * What the cross-platform page keeps on this computer: the sign-in, so that the player need not log
 * in again, and the games the player archived.
 */
interface CrossplayMemory {
  /** What one client setting holds, {@link java.util.prefs.Preferences#MAX_VALUE_LENGTH}. */
  int MAX_ARCHIVE_LENGTH = 8192;

  /** The refresh token of the player's sign-in on this server, if one is kept. */
  Optional<String> refreshToken();

  /** Keeps the newest refresh token; the server issues a new one with every trade. */
  void keepRefreshToken(String refreshToken);

  /** The player logged out, or the server ended the sign-in. */
  void forgetRefreshToken();

  /**
   * The games a player archived, by id, each with the start of the player's turn it was archived in
   * (0 if it was not the player's turn): a later turn of the player takes the game out of the
   * archive. Each player has an archive of their own.
   */
  Map<String, Long> archive(String username);

  void keepArchive(String username, Map<String, Long> archive);

  /** The client settings of TripleA, the sign-in encrypted, for the server at this address. */
  static CrossplayMemory newClientSettings(final URI server) {
    return new CrossplayMemory() {
      // a sign-in is only good on the server that issued it, eg not on a test server
      private final String prefix = server + " ";

      @Override
      public Optional<String> refreshToken() {
        return ClientSetting.crossplaySignIn
            .getValue()
            .map(String::new)
            .filter(kept -> kept.startsWith(prefix))
            .map(kept -> kept.substring(prefix.length()));
      }

      @Override
      public void keepRefreshToken(final String refreshToken) {
        ClientSetting.crossplaySignIn.setValueAndFlush((prefix + refreshToken).toCharArray());
      }

      @Override
      public void forgetRefreshToken() {
        // only this server's: a log out on a test server keeps the sign-in on the public one
        if (refreshToken().isPresent()) {
          ClientSetting.crossplaySignIn.resetValue();
        }
      }

      // the entries of all players and servers in one setting, each id after "<server> <name>/"
      @Override
      public Map<String, Long> archive(final String username) {
        return archiveOf(
            ClientSetting.crossplayArchive.getValue().orElse(""), prefix + username + "/");
      }

      @Override
      public void keepArchive(final String username, final Map<String, Long> archive) {
        ClientSetting.crossplayArchive.setValueAndFlush(
            withArchive(
                ClientSetting.crossplayArchive.getValue().orElse(""),
                prefix + username + "/",
                archive));
      }
    };
  }

  /** The archive of one owner ("<server> <name>/") among the kept entries of all. */
  static Map<String, Long> archiveOf(final String kept, final String owner) {
    return parseArchive(kept).entrySet().stream()
        .filter(entry -> entry.getKey().startsWith(owner))
        .collect(
            Collectors.toMap(
                entry -> entry.getKey().substring(owner.length()),
                Map.Entry::getValue,
                (first, second) -> first,
                // oldest first, as archived
                LinkedHashMap::new));
  }

  /**
   * The kept entries with one owner's archive replaced; the others' stay as they are, as long as
   * all fit into one setting.
   */
  static String withArchive(
      final String kept, final String owner, final Map<String, Long> archive) {
    final Map<String, Long> all = new LinkedHashMap<>(parseArchive(kept));
    // entries that stay keep their place, new ones come last: the order is the order of archiving
    all.keySet()
        .removeIf(
            key -> key.startsWith(owner) && !archive.containsKey(key.substring(owner.length())));
    archive.forEach((id, turn) -> all.put(owner + id, turn));
    // shortcut: a setting takes at most 8192 characters, some 80 games of all players; the oldest
    // entries go first, their games show again. Several settings when players archive more.
    String formatted = formatArchive(all);
    while (formatted.length() > MAX_ARCHIVE_LENGTH) {
      all.remove(all.keySet().iterator().next());
      formatted = formatArchive(all);
    }
    return formatted;
  }

  /** Entries "id|turn", comma separated; one that cannot be read is left out. */
  static Map<String, Long> parseArchive(final String kept) {
    return Stream.of(kept.split(","))
        .map(entry -> entry.split("\\|"))
        .filter(parts -> parts.length == 2 && !parts[0].isBlank() && parts[1].matches("\\d{1,18}"))
        .collect(
            Collectors.toMap(
                parts -> parts[0],
                parts -> Long.parseLong(parts[1]),
                (first, second) -> first,
                LinkedHashMap::new));
  }

  static String formatArchive(final Map<String, Long> archive) {
    return archive.entrySet().stream()
        .map(entry -> entry.getKey() + "|" + entry.getValue())
        .collect(Collectors.joining(","));
  }
}
