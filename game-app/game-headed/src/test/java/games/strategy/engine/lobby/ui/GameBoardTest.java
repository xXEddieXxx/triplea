package games.strategy.engine.lobby.ui;

import static org.assertj.core.api.Assertions.assertThat;

import games.strategy.engine.lobby.ui.GameBoard.Entry;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class GameBoardTest {

  @DisplayName(
      "Tiles of the games waiting for the player sit side by side as the board's width holds")
  @Test
  void tileColumns() {
    assertThat(
            List.of(
                GameBoard.tileColumns(560),
                GameBoard.tileColumns(900),
                GameBoard.tileColumns(1120)))
        .as("a narrow board one below the other, a wide one two side by side")
        .containsExactly(1, 2, 2);
  }

  @DisplayName("A narrow board leaves out the last columns of a table, never the name")
  @Test
  void fittingCells() {
    assertThat(
            List.of(
                GameBoard.fittingCells(1100, 4, 80),
                GameBoard.fittingCells(700, 4, 80),
                GameBoard.fittingCells(300, 4, 80)))
        .as("all four columns at 1100 px, fewer at 700 px, none beside a name that needs the room")
        .containsExactly(4, 2, 0);
  }

  @DisplayName("A game named like a file shows with spaces in its name on the board")
  @Test
  void readableTitle() {
    final Entry game = Entry.builder().title("WWII_Oil_and_Snow_April_1941").build();

    assertThat(game.title())
        .as("the server's name of a running game, as both lobbies show it")
        .isEqualTo("WWII Oil and Snow April 1941");
  }

  @DisplayName("A game shows the picture of the first of its names that is installed")
  @Test
  void pictureOf() {
    final Map<String, String> pictures = Map.of("bigworld", "file:/big.png");

    assertThat(
            List.of(
                GameBoard.pictureOf(pictures, "unknown_map", "Big World"),
                GameBoard.pictureOf(pictures, "nothing")))
        .as("by the normalized names of the map and the game; none without")
        .containsExactly("file:/big.png", "");
  }
}
