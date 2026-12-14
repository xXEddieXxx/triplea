package games.strategy.engine.framework.startup.ui.posted.game;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import games.strategy.engine.data.GameData;
import games.strategy.engine.data.properties.GameProperties;
import games.strategy.engine.random.IRemoteDiceServer;
import games.strategy.triplea.settings.AbstractClientSettingTestCase;
import java.awt.Component;
import java.awt.Container;
import java.util.Optional;
import javax.swing.JButton;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DiceServerEditorTest extends AbstractClientSettingTestCase {

  @Test
  @DisplayName("A game whose dice server is set up shows both addresses on one line")
  void setUpFolds() {
    final DiceServerEditor editor = new DiceServerEditor(() -> {});

    editor.populateFromGameProperties(givenProperties("ann@example.org", "bob@example.org"));

    assertThat(editor.isFolded()).as("both addresses are valid: nothing to fill in").isTrue();
  }

  @Test
  @DisplayName("Change shows the addresses to edit again")
  void changeUnfolds() {
    final DiceServerEditor editor = new DiceServerEditor(() -> {});
    editor.populateFromGameProperties(givenProperties("ann@example.org", "bob@example.org"));

    findButton(editor, "Change").orElseThrow().doClick();

    assertThat(editor.isFolded()).as("the player asked to change them").isFalse();
  }

  @Test
  @DisplayName("A game without both addresses shows the fields to enter them")
  void missingAddressShowsForm() {
    final DiceServerEditor editor = new DiceServerEditor(() -> {});

    editor.populateFromGameProperties(givenProperties("ann@example.org", ""));

    assertThat(editor.isFolded()).as("the other player's address is missing").isFalse();
  }

  private static GameProperties givenProperties(final String email1, final String email2) {
    final GameProperties properties = new GameProperties(mock(GameData.class));
    properties.set(IRemoteDiceServer.EMAIL_1, email1);
    properties.set(IRemoteDiceServer.EMAIL_2, email2);
    return properties;
  }

  private static Optional<JButton> findButton(final Container container, final String text) {
    for (final Component component : container.getComponents()) {
      if (component instanceof JButton button && text.equals(button.getText())) {
        return Optional.of(button);
      }
      if (component instanceof Container child) {
        final Optional<JButton> found = findButton(child, text);
        if (found.isPresent()) {
          return found;
        }
      }
    }
    return Optional.empty();
  }
}
