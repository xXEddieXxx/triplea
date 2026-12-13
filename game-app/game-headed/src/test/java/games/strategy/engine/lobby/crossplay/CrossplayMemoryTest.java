package games.strategy.engine.lobby.crossplay;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class CrossplayMemoryTest {
  @DisplayName("The archive is kept as text and read back")
  @Test
  void archiveAsText() {
    final String kept = CrossplayMemory.formatArchive(Map.of("g1", 5L));

    assertThat(CrossplayMemory.parseArchive(kept))
        .as("what is written is read back")
        .containsExactly(Map.entry("g1", 5L));
  }

  @DisplayName("A broken entry of the archive is left out")
  @Test
  void brokenEntries() {
    assertThat(CrossplayMemory.parseArchive("g2|0,broken,|3,g3|x,g4|99999999999999999999"))
        .as("only whole entries count, a number too long for a turn too")
        .containsExactly(Map.entry("g2", 0L));
  }

  @DisplayName("Nothing kept yet is an empty archive")
  @Test
  void nothingKept() {
    assertThat(CrossplayMemory.parseArchive("")).as("the setting is not set").isEmpty();
  }

  @DisplayName("A game archived when the setting is full stays, the oldest one goes")
  @Test
  void newestArchivedStays() {
    final String owner = "https://a alice/";
    final Map<String, Long> full = new LinkedHashMap<>();
    IntStream.range(0, 500).forEach(index -> full.put("game-" + index, 1_700_000_000_000L));
    final String kept = CrossplayMemory.withArchive("", owner, full);
    // as the page does it: the archive read back, the new game last
    final Map<String, Long> more = new LinkedHashMap<>(CrossplayMemory.archiveOf(kept, owner));
    more.put("just-archived", 0L);

    final Map<String, Long> after =
        CrossplayMemory.archiveOf(CrossplayMemory.withArchive(kept, owner, more), owner);

    assertThat(after)
        .as("the order of archiving survives reading and writing")
        .containsKey("just-archived")
        .doesNotContainKey(full.keySet().iterator().next());
  }

  @DisplayName("The archives fit into one setting: the oldest entries go first")
  @Test
  void archiveFitsTheSetting() {
    final Map<String, Long> many = new LinkedHashMap<>();
    IntStream.range(0, 500).forEach(index -> many.put("game-" + index, 1_700_000_000_000L));

    final String kept = CrossplayMemory.withArchive("", "https://a alice/", many);

    assertThat(kept.length())
        .as("a client setting takes no more")
        .isLessThanOrEqualTo(CrossplayMemory.MAX_ARCHIVE_LENGTH);
    assertThat(CrossplayMemory.archiveOf(kept, "https://a alice/"))
        .as("the newest stay")
        .containsKey("game-499")
        .doesNotContainKey("game-0");
  }

  @DisplayName("Each player of each server has an archive of their own in the one setting")
  @Test
  void archivePerPlayer() {
    final String aliceOnA = "https://a alice/";
    final String bobOnA = "https://a bob/";
    final String aliceOnB = "http://b alice/";
    final String kept =
        CrossplayMemory.withArchive(
            CrossplayMemory.withArchive(
                CrossplayMemory.withArchive("", aliceOnA, Map.of("g1", 0L)),
                bobOnA,
                Map.of("g2", 3L)),
            aliceOnB,
            Map.of("g9", 0L));

    final String rewritten = CrossplayMemory.withArchive(kept, aliceOnA, Map.of("g5", 1L));

    assertThat(
            List.of(
                CrossplayMemory.archiveOf(rewritten, aliceOnA),
                CrossplayMemory.archiveOf(rewritten, bobOnA),
                CrossplayMemory.archiveOf(rewritten, aliceOnB)))
        .as("alice's new archive on A replaces only hers there; bob's and the one on B stay")
        .containsExactly(Map.of("g5", 1L), Map.of("g2", 3L), Map.of("g9", 0L));
  }
}
