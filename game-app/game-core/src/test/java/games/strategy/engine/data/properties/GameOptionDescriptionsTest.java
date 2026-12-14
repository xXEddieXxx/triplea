package games.strategy.engine.data.properties;

import static org.assertj.core.api.Assertions.assertThat;

import games.strategy.triplea.Constants;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.ListResourceBundle;
import java.util.Properties;
import java.util.ResourceBundle;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class GameOptionDescriptionsTest {
  @DisplayName("The common options of the WW2 maps have an explanation")
  @Test
  void commonOptionsAreExplained() {
    assertThat(
            List.of(
                Constants.LOW_LUCK,
                Constants.WW2V3_TECH_MODEL,
                Constants.KAMIKAZE,
                Constants.TWO_HIT_BATTLESHIPS_REPAIR_BEGINNING_OF_TURN,
                Constants.USE_POLITICS,
                Constants.TOTAL_VICTORY,
                Constants.LAND_BATTLE_ROUNDS,
                Constants.TECH_DEVELOPMENT))
        .allSatisfy(
            name ->
                assertThat(GameOptionDescriptions.find(name))
                    .as("a short text for the '?' next to %s", name)
                    .hasValueSatisfying(text -> assertThat(text).isNotBlank()));
  }

  @DisplayName("Options named after a nation or alliance share one explanation")
  @Test
  void perNationOptionsAreExplained() {
    assertThat(GameOptionDescriptions.find("Germans bid"))
        .as("'* bid' stands for the bid of every nation")
        .hasValueSatisfying(text -> assertThat(text).contains("PUs"));
    assertThat(GameOptionDescriptions.find("Axis Total Victory VCs")).isPresent();
  }

  @DisplayName("Of two keys with '*' that match, the longer, more specific one explains the option")
  @Test
  void mostSpecificWildcardWins() {
    final ResourceBundle texts =
        givenBundle(
            new Object[][] {
              {"* VCs", "Victory cities"},
              {"* Total Victory VCs", "Victory cities for a total victory"},
              {"* Victory VCs", "Victory cities for a victory"}
            });

    assertThat(GameOptionDescriptions.find("Axis Total Victory VCs", texts))
        .as("every key ends the name; the longest is the most specific, whatever the hash order")
        .contains("Victory cities for a total victory");
  }

  private static ResourceBundle givenBundle(final Object[][] contents) {
    return new ListResourceBundle() {
      @Override
      protected Object[][] getContents() {
        return contents;
      }
    };
  }

  @DisplayName("An option the engine does not know has no explanation")
  @Test
  void mapOwnOptionsHaveNone() {
    assertThat(GameOptionDescriptions.find("AI Bonus Attack"))
        .as("a map's own option: nothing is invented for it")
        .isEmpty();
  }

  @DisplayName("The German texts explain the same options as the English ones")
  @Test
  void germanCoversTheSameOptions() throws IOException {
    assertThat(givenTexts("options_de.properties").keySet())
        .as("a missing German text would show the English one")
        .containsExactlyInAnyOrderElementsOf(givenTexts("options.properties").keySet());
  }

  private static Properties givenTexts(final String file) throws IOException {
    final Properties texts = new Properties();
    try (InputStream in =
        GameOptionDescriptionsTest.class.getResourceAsStream(
            "/i18n/games/strategy/engine/data/properties/" + file)) {
      texts.load(new InputStreamReader(in, StandardCharsets.UTF_8));
    }
    return texts;
  }
}
