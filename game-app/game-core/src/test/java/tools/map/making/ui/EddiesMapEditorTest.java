package tools.map.making.ui;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class EddiesMapEditorTest {
  private static final String LOCAL_APP_DATA = "C:\\Users\\player\\AppData\\Local";

  @DisplayName("On Windows the editor starts from the folder its installer uses")
  @Test
  void windowsStartsTheInstalledProgram() {
    final Path exe = Path.of(LOCAL_APP_DATA, "Eddies Map Editor", "Eddies Map Editor.exe");

    final Optional<List<String>> command =
        EddiesMapEditor.findOnWindows(LOCAL_APP_DATA, exe::equals);

    assertThat(command)
        .as("the installer puts it under LOCALAPPDATA, for the player alone")
        .contains(List.of(exe.toString()));
  }

  @DisplayName("On macOS the editor starts as an app from Applications")
  @Test
  void macStartsTheApp() {
    final Path app = Path.of("/Applications", "Eddies Map Editor.app");

    final Optional<List<String>> command = EddiesMapEditor.findOnMac(app::equals);

    assertThat(command).as("open -a starts an app").contains(List.of("open", "-a", app.toString()));
  }

  @DisplayName("Without an installed editor there is nothing to start: its download page opens")
  @Test
  void notInstalledFindsNothing() {
    final Optional<List<String>> command =
        EddiesMapEditor.findOnWindows(LOCAL_APP_DATA, path -> false);

    assertThat(command).as("eg Linux, or not installed yet").isEmpty();
  }
}
