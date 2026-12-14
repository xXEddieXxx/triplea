package games.strategy.engine.framework;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import games.strategy.engine.data.GameData;
import java.io.IOException;
import java.io.ObjectOutputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.GZIPOutputStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.triplea.io.IoUtils;

final class GameDataManagerTest {
  @Nested
  final class RoundTripTest {
    @Test
    void shouldPreserveGameName() throws Exception {
      final GameData data = new GameData();
      final byte[] bytes = IoUtils.writeToMemory(os -> GameDataManager.saveGame(os, data));
      final GameData loaded =
          IoUtils.readFromMemory(bytes, GameDataManager::loadGame).orElseThrow();
      assertEquals(loaded.getGameName(), data.getGameName());
    }
  }

  @Nested
  final class LoadGameOrThrowTest {
    @TempDir Path folder;

    @Test
    @DisplayName("A save whose data fails while it is set up is one checked failure with the cause")
    void runtimeFailureIsAnIoException() throws IOException {
      final Path save = givenSaveWithBrokenDelegateList();

      assertThatThrownBy(() -> GameDataManager.loadGameOrThrow(save))
          .as("the Load game page catches the IOException and shows the save as unreadable")
          .isInstanceOf(IOException.class)
          .hasCauseInstanceOf(NullPointerException.class);
    }

    private Path givenSaveWithBrokenDelegateList() throws IOException {
      final Path save = folder.resolve("broken.tsvg");
      try (ObjectOutputStream out =
          new ObjectOutputStream(new GZIPOutputStream(Files.newOutputStream(save)))) {
        out.writeObject("version");
        out.writeObject(new GameData());
        // where the delegate list starts: reading it fails with a NullPointerException
        out.writeObject(null);
      }
      return save;
    }
  }

  @Nested
  final class SaveGameTest {
    @Test
    void shouldCloseOutputStream() throws Exception {
      final OutputStream os = mock(OutputStream.class);

      GameDataManager.saveGame(os, new GameData());

      verify(os).close();
    }
  }
}
