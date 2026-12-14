package games.strategy.engine.framework.startup.ui.posted.game.pbf;

import static org.assertj.core.api.Assertions.assertThat;

import games.strategy.engine.posted.game.pbf.NodeBbForum;
import games.strategy.triplea.settings.AbstractClientSettingTestCase;
import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.swing.JLabel;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ForumPosterEditorTest extends AbstractClientSettingTestCase {

  @Test
  @DisplayName("The sign-in shows on one line, not again on the forum choice")
  void signInShowsOnce() {
    final ForumPosterEditorViewModel viewModel = new ForumPosterEditorViewModel(() -> {});

    final ForumPosterEditor editor = new ForumPosterEditor(viewModel);

    final List<String> texts = visibleLabelTexts(editor);
    assertThat(texts)
        .as("the line under the forum choice tells the sign-in")
        .containsOnlyOnce(viewModel.getSignInText());
    assertThat(texts)
        .as("the compact forum choice shows the forums' names only")
        .noneMatch(text -> text.toLowerCase(Locale.ROOT).contains("signed in"));
  }

  @Test
  @DisplayName("The thread's field has room for an address and takes the row's spare width")
  void threadFieldFillsItsRow() {
    final ForumPosterEditorViewModel viewModel = new ForumPosterEditorViewModel(() -> {});
    // signed out of the A&A forum: the thread's address with its buttons, and the login
    viewModel.setForumSelection(NodeBbForum.AXIS_AND_ALLIES.name());
    final ForumPosterEditor editor = new ForumPosterEditor(viewModel);
    final JTextField threadField = givenVisibleField(editor, "Game thread");

    layOut(editor, editor.getPreferredSize().width);
    final int atPreferredWidth = threadField.getWidth();
    layOut(editor, editor.getPreferredSize().width + 300);

    assertThat(atPreferredWidth)
        .as("the cards' column may be no wider than this card: an address still fits")
        .isGreaterThanOrEqualTo(150);
    assertThat(threadField.getWidth())
        .as("a wider card gives its spare width to the field, not beside the buttons")
        .isEqualTo(atPreferredWidth + 300);
  }

  private static JTextField givenVisibleField(final Container container, final String label) {
    return allComponents(container).stream()
        .filter(JLabel.class::isInstance)
        .map(JLabel.class::cast)
        .filter(name -> name.getText().equals(label) && name.getParent().isVisible())
        .map(name -> (JTextField) name.getLabelFor())
        .findFirst()
        .orElseThrow();
  }

  private static List<Component> allComponents(final Container container) {
    final List<Component> all = new ArrayList<>();
    for (final Component component : container.getComponents()) {
      all.add(component);
      if (component instanceof Container child) {
        all.addAll(allComponents(child));
      }
    }
    return all;
  }

  private static void layOut(final Container container, final int width) {
    container.setSize(width, container.getPreferredSize().height);
    layOutChildren(container);
  }

  private static void layOutChildren(final Container container) {
    container.doLayout();
    for (final Component component : container.getComponents()) {
      if (component instanceof Container child) {
        layOutChildren(child);
      }
    }
  }

  private static List<String> visibleLabelTexts(final Container container) {
    final List<String> texts = new ArrayList<>();
    for (final Component component : container.getComponents()) {
      if (!component.isVisible()) {
        continue;
      }
      if (component instanceof JLabel label) {
        texts.add(label.getText());
      }
      if (component instanceof JTextArea text) {
        texts.add(text.getText());
      }
      if (component instanceof Container child) {
        texts.addAll(visibleLabelTexts(child));
      }
    }
    return texts;
  }
}
