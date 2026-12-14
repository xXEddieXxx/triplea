package games.strategy.engine.data;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GameDataGameNotesTest {
  @TempDir Path mapFolder;

  @Test
  @DisplayName("A save of a game its map renamed since still shows the notes of the map's game")
  void notesOfRenamedGame() throws IOException {
    givenMapOfOneGame("Lord of the Rings: War of the Ring", "<p>How to play</p>");
    final GameData save = new GameData();
    save.setGameName("Lord of the Rings: Middle Earth");

    final String notes = save.loadGameNotes(mapFolder);

    assertThat(notes)
        .as("map.yml no longer names the saved game, but the map has just this one game")
        .contains("How to play");
  }

  @Test
  @DisplayName("The XML export finds the XML of a one-game map that renamed the saved game")
  void xmlOfRenamedGame() throws IOException {
    givenMapOfOneGame("Lord of the Rings: War of the Ring", "");
    final GameData save = new GameData();
    save.setGameName("Lord of the Rings: Middle Earth");

    final Optional<Path> xml = save.getGameXmlPath(mapFolder);

    assertThat(xml)
        .as("the map's only game is the saved one under its new name")
        .contains(mapFolder.resolve("games").resolve("lotr.xml"));
  }

  private void givenMapOfOneGame(final String gameName, final String notes) throws IOException {
    Files.writeString(
        mapFolder.resolve("map.yml"),
        "map_name: lotr\ngames:\n  - game_name: \""
            + gameName
            +
"""
"
    file_name: lotr.xml
""");
    final Path games = Files.createDirectories(mapFolder.resolve("games"));
    Files.writeString(games.resolve("lotr.xml"), "<game/>");
    Files.writeString(games.resolve("lotr.notes.html"), notes);
  }
}
