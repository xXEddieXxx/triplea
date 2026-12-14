package games.strategy.triplea.settings;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.triplea.swing.key.binding.KeyCode;

final class HotkeyTest {
  private static final String OS_NAME = "os.name";
  private String realOsName;

  @BeforeEach
  void rememberOsName() {
    realOsName = System.getProperty(OS_NAME);
  }

  @AfterEach
  void restoreOsName() {
    System.setProperty(OS_NAME, realOsName);
  }

  @DisplayName("The listing has Ctrl+B for the battle calculator, and keys without Ctrl alone")
  @Test
  void listsCtrlKeysOnWindows() {
    givenOperatingSystem("Windows 11");

    final List<String> keys =
        List.of(
            Hotkey.BATTLE_CALCULATOR.getKeys(),
            Hotkey.POLITICS.getKeys(),
            Hotkey.SHOW_HISTORY.getKeys(),
            Hotkey.NEXT_UNITS.getKeys(),
            Hotkey.ZOOM_IN.getKeys(),
            Hotkey.FILE_MENU.getKeys());

    assertThat(keys)
        .as("the menu key is Ctrl; the unit scroller's keys need no modifier")
        .containsExactly("Ctrl+B", "Ctrl+W", "Ctrl+H", ".", "Ctrl+=", "Alt+F");
  }

  @DisplayName("On macOS the menu key is Cmd, and politics, history and leave use other keys")
  @Test
  void listsCmdKeysOnMac() {
    givenOperatingSystem("Mac OS X");

    final List<String> keys =
        List.of(
            Hotkey.BATTLE_CALCULATOR.getKeys(),
            Hotkey.POLITICS.getKeys(),
            Hotkey.SHOW_HISTORY.getKeys(),
            Hotkey.LEAVE.getKeys(),
            Hotkey.DONE.getKeys());

    assertThat(keys)
        .as("Cmd+W closes, Cmd+H hides and Cmd+Q quits on macOS; Done is bound with Ctrl only")
        .containsExactly("Cmd+B", "Cmd+O", "Cmd+Y", "Cmd+W", "Ctrl+Enter");
    assertThat(Hotkey.POLITICS.getKey())
        .as("the binding takes the key the listing shows")
        .isEqualTo(KeyCode.O);
  }

  @DisplayName("No two shortcuts share modifier and key, on Windows or on macOS")
  @ParameterizedTest
  @ValueSource(strings = {"Windows 11", "Mac OS X"})
  void everyShortcutIsUnique(final String operatingSystem) {
    givenOperatingSystem(operatingSystem);

    final List<String> keys = Arrays.stream(Hotkey.values()).map(Hotkey::getKeys).toList();

    assertThat(keys)
        .as("a shared key runs only one of its actions, eg Cmd+O politics, not the objectives")
        .doesNotHaveDuplicates();
  }

  @DisplayName("A tool tip names the keys that are bound, eg S to skip units, not Space")
  @Test
  void toolTipWithKeys() {
    givenOperatingSystem("Windows 11");

    assertThat(Hotkey.SKIP_UNITS.withKeys("Skip these units"))
        .as("the unit scroller's skip button said Space, which continues a battle")
        .isEqualTo("Skip these units (S)");
    assertThat(Hotkey.ADD_ATTACKERS.withKeys("Add attackers")).isEqualTo("Add attackers (Ctrl+A)");
  }

  private static void givenOperatingSystem(final String name) {
    System.setProperty(OS_NAME, name);
  }
}
