package games.strategy.engine.framework.startup.ui.posted.game;

import static games.strategy.engine.framework.startup.ui.posted.game.FormRow.Validity.INVALID;
import static games.strategy.engine.framework.startup.ui.posted.game.FormRow.Validity.VALID;
import static org.assertj.core.api.Assertions.assertThat;

import com.formdev.flatlaf.FlatClientProperties;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import javax.swing.JButton;
import javax.swing.JTextField;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class FormRowTest {
  private static final String HINT = "Mostly your email address";
  private static final String ERROR = "Enter your email username";

  private final JTextField field = new JTextField();

  private FormRow givenRow() {
    return new FormRow("Username", field, HINT, ERROR);
  }

  @Test
  @DisplayName("A field the player has not edited shows its hint, not the error")
  void noErrorBeforeEdit() {
    final FormRow row = givenRow();

    row.showValidity(INVALID);

    assertThat(row.getMessage().getText()).as("the empty form has no errors yet").isEqualTo(HINT);
    assertThat(field.getClientProperty(FlatClientProperties.OUTLINE)).isNull();
  }

  @Test
  @DisplayName("A value the program sets, eg of a loaded game, is no edit of the player")
  void programmaticValueIsNoEdit() {
    final FormRow row = givenRow();

    field.setText("not focused");
    row.showValidity(INVALID);

    assertThat(row.getMessage().getText())
        .as("only typing into the focused field counts")
        .isEqualTo(HINT);
  }

  @Test
  @DisplayName("An invalid field the player edited shows the error under it and an error outline")
  void errorAfterEdit() {
    final FormRow row = givenRow();

    row.markEdited();
    row.showValidity(INVALID);

    assertThat(row.getMessage().getText()).isEqualTo(ERROR);
    assertThat(row.getMessage().isVisible()).isTrue();
    assertThat(field.getClientProperty(FlatClientProperties.OUTLINE))
        .isEqualTo(FlatClientProperties.OUTLINE_ERROR);
  }

  @Test
  @DisplayName("Once the edited field is valid again its hint returns and the outline goes")
  void hintAfterFix() {
    final FormRow row = givenRow();
    row.markEdited();
    row.showValidity(INVALID);

    row.showValidity(VALID);

    assertThat(row.getMessage().getText()).isEqualTo(HINT);
    assertThat(field.getClientProperty(FlatClientProperties.OUTLINE)).isNull();
  }

  @Test
  @DisplayName("A row without a hint and without an error to show has no message line")
  void noMessageLine() {
    final FormRow row = new FormRow("Port", field, "", ERROR);

    row.showValidity(INVALID);

    assertThat(row.getMessage().isVisible())
        .as("an empty line would add room under the field")
        .isFalse();
  }

  @Test
  @DisplayName("A loaded value replaces what the player typed: the error goes, the hint returns")
  void loadedValueForgetsEdit() {
    final FormRow row = givenRow();
    field.setText("abc");
    row.markEdited();
    row.showValidity(INVALID);

    field.setText("");

    assertThat(row.getMessage().getText())
        .as("eg another game chosen in the setup sets its own, empty address")
        .isEqualTo(HINT);
    assertThat(field.getClientProperty(FlatClientProperties.OUTLINE)).isNull();
  }

  @Test
  @DisplayName("Only the player's keys or mouse in the field count as the player's input")
  void playersInput() {
    final KeyEvent keyInField =
        new KeyEvent(field, KeyEvent.KEY_TYPED, 0, 0, KeyEvent.VK_UNDEFINED, 'a');
    final KeyEvent keyElsewhere =
        new KeyEvent(new JTextField(), KeyEvent.KEY_TYPED, 0, 0, KeyEvent.VK_UNDEFINED, 'a');
    final ActionEvent okButton =
        new ActionEvent(new JButton("OK"), ActionEvent.ACTION_PERFORMED, "");

    assertThat(FormRow.isPlayersInput(keyInField, field)).isTrue();
    assertThat(FormRow.isPlayersInput(keyElsewhere, field)).isFalse();
    assertThat(FormRow.isPlayersInput(okButton, field))
        .as("the OK of the game chooser loads the game's values while the field has the focus")
        .isFalse();
    assertThat(FormRow.isPlayersInput(null, field)).as("not on the event thread").isFalse();
  }
}
