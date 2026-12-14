package games.strategy.triplea.ui;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class PoliticalStateOverviewTest {
  @Test
  @DisplayName("The engine's built-in relationship names read as one word")
  void builtInNamesReadAsWords() {
    assertThat(PoliticalStateOverview.displayName("default_allied_relation"))
        .as("prefix and suffix of the engine's name dropped")
        .isEqualTo("Allied");
    assertThat(PoliticalStateOverview.displayName("default_war_relation"))
        .as("war relation reads as War")
        .isEqualTo("War");
  }

  @Test
  @DisplayName("Names a map gives keep their words")
  void mapNamesKeepTheirWords() {
    assertThat(PoliticalStateOverview.displayName("Neutrality"))
        .as("a plain name stays as it is")
        .isEqualTo("Neutrality");
    assertThat(PoliticalStateOverview.displayName("friendly_neutral"))
        .as("underscores become spaces")
        .isEqualTo("Friendly neutral");
  }
}
