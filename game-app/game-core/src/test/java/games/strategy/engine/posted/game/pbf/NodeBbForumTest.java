package games.strategy.engine.posted.game.pbf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import games.strategy.engine.posted.game.pbf.NodeBbForum.BotProtection;
import games.strategy.engine.posted.game.pbf.NodeBbForum.Category;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class NodeBbForumTest {

  @DisplayName("The forums keep the names saves store, and TripleA Mobile's game categories")
  @Test
  void forumsAreThoseOfPlayByForum() {
    assertThat(NodeBbForum.ALL)
        .as("a save's FORUM_POSTER_NAME finds its forum as before")
        .extracting(NodeBbForum::name, NodeBbForum::playByForumCategory, NodeBbForum::botProtection)
        .containsExactly(
            tuple("forums.triplea-game.org", 45, BotProtection.NONE),
            tuple("www.axisandallies.org/forums/", 65, BotProtection.PROOF_OF_LIFE_COOKIE));
    assertThat(NodeBbForum.AXIS_AND_ALLIES.gameCategories())
        .as("the game categories below Play Online Axis & Allies, the usual one first")
        .extracting(Category::id)
        .containsExactly(16, 29, 25, 33);
    assertThat(NodeBbForum.ofName("www.axisandallies.org/forums/"))
        .contains(NodeBbForum.AXIS_AND_ALLIES);
    assertThat(NodeBbForum.ofName("PBEM")).as("a game by email has no forum").isEmpty();
    assertThat(List.of(NodeBbForum.TRIPLEA.url(), NodeBbForum.AXIS_AND_ALLIES.url()))
        .as("as old forum games' keys hold them")
        .containsExactly(
            "https://forums.triplea-game.org/", "https://www.axisandallies.org/forums");
  }
}
