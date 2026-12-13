package games.strategy.engine.lobby.crossplay;

import static org.assertj.core.api.Assertions.assertThat;

import games.strategy.engine.lobby.crossplay.CrossplayAchievements.Badge;
import games.strategy.engine.lobby.crossplay.CrossplayAchievements.Scenario;
import java.util.List;
import java.util.OptionalInt;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class CrossplayAchievementsTest {
  @DisplayName("A nation's better units need games against players, every other icon is free")
  @Test
  void gamesNeeded() {
    assertThat(
            List.of(
                "unit:Germans/armour",
                "unit:Russians/bomber",
                "unit:Japanese/carrier",
                "unit:Germans/infantry",
                "unit:Germans/artillery",
                "unit:armour",
                "unit:Neutral/armour",
                "flag:Germans",
                "emblem:default"))
        .extracting(CrossplayAchievements::gamesNeeded)
        .as("as IconUnlocks of the app: tiers of 1, 5 and 10 games for the eight nations only")
        .containsExactly(
            OptionalInt.of(1),
            OptionalInt.of(5),
            OptionalInt.of(10),
            OptionalInt.empty(),
            OptionalInt.empty(),
            OptionalInt.empty(),
            OptionalInt.empty(),
            OptionalInt.empty(),
            OptionalInt.empty());
  }

  @DisplayName("An icon unlocks with the game that reaches its tier")
  @Test
  void unlocksWithGames() {
    assertThat(
            List.of(
                CrossplayAchievements.isUnlocked("unit:Germans/armour", 0),
                CrossplayAchievements.isUnlocked("unit:Germans/armour", 1),
                CrossplayAchievements.isUnlocked("unit:British/submarine", 4),
                CrossplayAchievements.isUnlocked("unit:British/submarine", 5),
                CrossplayAchievements.isUnlocked("unit:Americans/battleship", 9),
                CrossplayAchievements.isUnlocked("unit:Americans/battleship", 10),
                CrossplayAchievements.isUnlocked("flag:Germans", 0)))
        .as("locked below the tier, unlocked from it on; a flag needs nothing")
        .containsExactly(false, true, false, true, false, true, true);
    assertThat(List.of(CrossplayAchievements.requirement(1), CrossplayAchievements.requirement(5)))
        .as("the words of the app, one game in the singular")
        .containsExactly("1 game against players", "5 games against players");
  }

  @DisplayName("Every badge of the catalog has an id of its own, a name and a description")
  @Test
  void catalogNamesEveryBadge() {
    assertThat(CrossplayAchievements.catalog())
        .as("10 general badges and three for each of the 20 scenarios")
        .hasSize(70)
        .allSatisfy(
            badge -> {
              assertThat(badge.name()).as("the name of " + badge.id()).isNotBlank();
              assertThat(badge.description()).as("what " + badge.id() + " needs").isNotBlank();
              assertThat(CrossplayAchievements.badge(badge.id()))
                  .as("found by the id a profile names")
                  .contains(badge);
            })
        .extracting(Badge::id)
        .doesNotHaveDuplicates();
    assertThat(CrossplayAchievements.badge("unit:Germans/armour"))
        .as("an icon id, or the badge of a newer server, is no badge here")
        .isEmpty();
  }

  @DisplayName("A scenario is found by its name as the server shortens it")
  @Test
  void scenarioKeys() {
    assertThat(CrossplayAchievements.SCENARIOS)
        .extracting(Scenario::key)
        .as("lower case, without spaces, _ and -; other signs stay")
        .contains("worldwariiv31941", "bigworld:1942", "middleearthbattleforarda(v2)")
        .doesNotHaveDuplicates();
    assertThat(CrossplayAchievements.scenario("bigworld:1942").map(Scenario::name))
        .as("the key of a profile's map progress")
        .contains("Big World : 1942");
    assertThat(CrossplayAchievements.badge("map_master:bigworld:1942").map(Badge::name))
        .as("a scenario's badges carry its key")
        .contains("Big World : 1942 – Map Master");
  }
}
