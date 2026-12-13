package games.strategy.engine.lobby.crossplay;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import javax.annotation.Nullable;

/** What the cross-platform page keeps, in memory: tests stay off the player's settings. */
final class TestMemory implements CrossplayMemory {
  private @Nullable String refreshToken;
  private final Map<String, Map<String, Long>> archives = new HashMap<>();

  static TestMemory newEmpty() {
    return new TestMemory();
  }

  static TestMemory newSignedIn(final String refreshToken) {
    final TestMemory memory = new TestMemory();
    memory.refreshToken = refreshToken;
    return memory;
  }

  @Override
  public synchronized Optional<String> refreshToken() {
    return Optional.ofNullable(refreshToken);
  }

  @Override
  public synchronized void keepRefreshToken(final String kept) {
    refreshToken = kept;
  }

  @Override
  public synchronized void forgetRefreshToken() {
    refreshToken = null;
  }

  @Override
  public synchronized Map<String, Long> archive(final String username) {
    return archives.getOrDefault(username, Map.of());
  }

  @Override
  public synchronized void keepArchive(final String username, final Map<String, Long> kept) {
    archives.put(username, Map.copyOf(kept));
  }
}
