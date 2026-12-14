package games.strategy.triplea.settings;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Component;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSlider;
import javax.swing.JSpinner;
import javax.swing.JSpinner.DefaultEditor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.sonatype.goodies.prefs.memory.MemoryPreferences;

final class SelectionComponentFactoryTest {
  @BeforeEach
  void givenClientSettings() {
    ClientSetting.setPreferences(new MemoryPreferences());
  }

  @AfterEach
  void resetClientSettingPreferences() {
    ClientSetting.resetPreferences();
  }

  @DisplayName("A number typed but not confirmed yet is saved when the settings close")
  @Test
  void typedNumberIsSaved() {
    final SelectionComponent<JComponent> pause =
        SelectionComponentFactory.intValueRange(ClientSetting.aiMovePauseDuration, 0, 3000);
    givenTyped((JSpinner) pause.getUiComponent(), "500");

    SaveFunction.saveSettings(List.of(pause), () -> {});

    assertThat(ClientSetting.aiMovePauseDuration.getValueOrThrow())
        .as("Escape or the close button do not move the focus, which would confirm the number")
        .isEqualTo(500);
  }

  @DisplayName("A typed number out of range is a failure the settings window shows")
  @Test
  void typedNumberOutOfRangeIsFailure() {
    final SelectionComponent<JComponent> pause =
        SelectionComponentFactory.intValueRange(ClientSetting.aiMovePauseDuration, 0, 3000);
    givenTyped((JSpinner) pause.getUiComponent(), "5000");

    final SaveFunction.SaveResult result = SaveFunction.saveSettings(List.of(pause), () -> {});

    assertThat(result.hasFailures()).as("the settings window asks before closing").isTrue();
  }

  @DisplayName("A slider saves its value and shows it with the unit")
  @Test
  void sliderSavesItsValue() {
    final SelectionComponent<JComponent> pause =
        SelectionComponentFactory.intSlider(ClientSetting.aiMovePauseDuration, 0, 3000, "ms");
    final JPanel panel = (JPanel) pause.getUiComponent();

    ((JSlider) panel.getComponent(0)).setValue(300);
    SaveFunction.saveSettings(List.of(pause), () -> {});

    assertThat(ClientSetting.aiMovePauseDuration.getValueOrThrow())
        .as("the slid value is saved")
        .isEqualTo(300);
    assertThat(((JLabel) panel.getComponent(1)).getText())
        .as("the value right of the slider follows it")
        .isEqualTo("300 ms");
  }

  @DisplayName("A slider shows a value saved outside its range at the nearest end")
  @Test
  void sliderClampsSavedValue() {
    ClientSetting.aiMovePauseDuration.setValue(5000);

    final JPanel panel =
        (JPanel)
            SelectionComponentFactory.intSlider(ClientSetting.aiMovePauseDuration, 0, 3000, "ms")
                .getUiComponent();

    assertThat(((JSlider) panel.getComponent(0)).getValue())
        .as("a value saved by hand, eg, does not keep the settings from opening")
        .isEqualTo(3000);
  }

  @DisplayName("Closing the settings keeps a theme that is not in the list, eg of an older version")
  @Test
  void unknownThemeIsKept() {
    ClientSetting.lookAndFeel.setValue("com.example.OldLookAndFeel");
    final SelectionComponent<JComponent> theme =
        ClientSettingSwingUiBinding.LOOK_AND_FEEL_PREF_BINDING.newSelectionComponent();

    SaveFunction.saveSettings(List.of(theme), () -> {});

    assertThat(ClientSetting.lookAndFeel.getValueOrThrow())
        .as("the player did not choose a theme, closing must not switch it")
        .isEqualTo("com.example.OldLookAndFeel");
  }

  @DisplayName("A slider over a wide range moves in round steps")
  @Test
  void wideSlidersMoveInSteps() {
    assertThat(
            List.of(
                SelectionComponentFactory.sliderStep(99),
                SelectionComponentFactory.sliderStep(500),
                SelectionComponentFactory.sliderStep(1440),
                SelectionComponentFactory.sliderStep(3000)))
        .as("zoom by one, pixels by 5, seconds by 10, milliseconds by 50")
        .containsExactly(1, 5, 10, 50);
  }

  @DisplayName("The forms of Online & multiplayer space their fields alike and are equally wide")
  @Test
  void formsHaveOneRhythm() {
    final JComponent email =
        SelectionComponentFactory.emailSettings(
                ClientSetting.emailServerHost,
                ClientSetting.emailServerPort,
                ClientSetting.emailServerSecurity,
                ClientSetting.emailUsername,
                ClientSetting.emailPassword)
            .getUiComponent();
    final JComponent dice =
        SelectionComponentFactory.diceRollerOverrideSelection().getUiComponent();
    email.setSize(email.getPreferredSize());
    email.doLayout();

    final List<Component> parts = List.of(email.getComponents());
    final Component serverLabel = parts.get(0);
    final Component serverField = parts.get(1);
    final Component portLabel = parts.get(2);
    assertThat(
            List.of(
                serverField.getY() - (serverLabel.getY() + serverLabel.getHeight()),
                portLabel.getY() - (serverField.getY() + serverField.getHeight())))
        .as("a label sits close above its field, the next label further below it")
        .containsExactly(SelectionComponentFactory.LABEL_GAP, SelectionComponentFactory.GROUP_GAP);
    assertThat(List.of(email.getPreferredSize().width, dice.getPreferredSize().width))
        .as("the forms of a section line up at the right of their rows")
        .containsOnly(SelectionComponentFactory.FORM_WIDTH);
  }

  private static void givenTyped(final JSpinner spinner, final String text) {
    ((DefaultEditor) spinner.getEditor()).getTextField().setText(text);
  }
}
