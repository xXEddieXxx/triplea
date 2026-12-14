package games.strategy.engine.framework.startup.ui.posted.game;

import static org.assertj.core.api.Assertions.assertThat;

import javax.swing.JComponent;
import javax.swing.plaf.basic.BasicHTML;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class HelpTextsTest {

  @Test
  @DisplayName("How play by forum works renders as HTML, not as text lines with tags")
  void playByForumHelpRenders() {
    final JComponent help = HelpTexts.newPlayByForumHelp();

    assertThat(help.getClientProperty(BasicHTML.propertyKey))
        .as("a component with its HTML rendered; a string with line breaks in a dialog is not")
        .isNotNull();
  }
}
