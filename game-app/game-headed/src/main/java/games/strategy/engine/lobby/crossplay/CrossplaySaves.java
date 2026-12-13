package games.strategy.engine.lobby.crossplay;

import feign.FeignException;
import feign.Response;
import games.strategy.engine.data.GameData;
import games.strategy.engine.framework.GameDataManager;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import lombok.experimental.UtilityClass;

/**
 * The saves of the TripleA Mobile server's games: standard TripleA saves (gzip), as the server's
 * engine writes them before every question of a game.
 */
@UtilityClass
class CrossplaySaves {
  private static final int HTTP_OK = 200;

  /**
   * A save of a game.
   *
   * @param version Its number: the server counts the saves of a game up.
   */
  record Save(long version, byte[] bytes) {}

  /** Blocks. The latest save of a game the player has a seat in. */
  static Save latest(final CrossplaySession session, final String gameId) {
    return session.call(
        (api, token) -> {
          try (Response response = api.save(token, gameId)) {
            if (response.status() != HTTP_OK) {
              // as for any other request, eg an expired token is traded and asked again
              throw FeignException.errorStatus("save", response);
            }
            final Collection<String> version = response.headers().get("X-Game-Version");
            if (version == null || version.isEmpty()) {
              // without its number the board could not tell a newer save from this one
              throw new IllegalStateException("The server sent a save without its version");
            }
            return new Save(
                Long.parseLong(version.iterator().next()),
                response.body().asInputStream().readAllBytes());
          } catch (final IOException e) {
            throw new UncheckedIOException("The save could not be read", e);
          }
        });
  }

  /** The game of a save; a save this TripleA cannot read is an error. */
  static GameData load(final byte[] save) {
    return GameDataManager.loadGame(new ByteArrayInputStream(save))
        .orElseThrow(() -> new IllegalStateException("This TripleA cannot read the game's save"));
  }

  /** The save as a file of its own, which goes when TripleA ends. */
  static Path toFile(final byte[] save) {
    try {
      final Path file = Files.createTempFile("crossplay-", ".tsvg");
      file.toFile().deleteOnExit();
      return Files.write(file, save);
    } catch (final IOException e) {
      throw new UncheckedIOException("The save could not be written", e);
    }
  }
}
