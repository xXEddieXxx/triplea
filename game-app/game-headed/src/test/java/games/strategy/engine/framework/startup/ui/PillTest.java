package games.strategy.engine.framework.startup.ui;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.stream.Stream;
import javax.swing.plaf.basic.BasicHTML;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class PillTest {
  @DisplayName("A pill never reads its word as HTML")
  @Test
  void wordIsNoHtml() {
    final String word = "<HTML><IMG SRC='http://example.org/x.png'> TO MOVE";

    assertThat(Stream.of(Pill.newQuiet(word), Pill.newAccented(word)))
        .as("the word can be a server's, eg a player's name in the status of a game")
        .allMatch(pill -> pill.getClientProperty(BasicHTML.propertyKey) == null);
  }
}
