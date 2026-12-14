package games.strategy.engine.framework.startup.mc;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class ClientModelTest {

  @DisplayName("A client that cannot join says why before the main menu, which ends a lobby client")
  @Test
  void cannotJoinTellsReasonBeforeMainMenu() {
    final List<String> shown = new ArrayList<>();

    ClientModel.tellCannotJoin("Game is launching", shown::add, () -> shown.add("main menu"));

    assertThat(shown)
        .as("a client for one game of the lobby ends at the main menu: the reason must come first")
        .containsExactly("Could not join game: Game is launching", "main menu");
  }
}
