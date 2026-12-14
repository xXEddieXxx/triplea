package org.triplea.swing;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Font;
import java.awt.Insets;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.BorderFactory;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class WrappingTextTest {
  private static final String LONG_TEXT =
      "A long description that needs several lines when the window is narrow, "
          + "and must never make the window wider than it is.";

  @DisplayName("A long text asks for no width, so it never widens its window")
  @Test
  void preferredWidthIsZero() {
    final WrappingText text = new WrappingText(LONG_TEXT);

    assertThat(text.getPreferredSize().width)
        .as("the layout decides the width, the text wraps into it")
        .isZero();
  }

  @DisplayName("Narrower text grows taller instead of wider")
  @Test
  void narrowTextWrapsIntoMoreLines() {
    final WrappingText wide = givenTextWithWidth(800);
    final WrappingText narrow = givenTextWithWidth(150);

    assertThat(narrow.getPreferredSize().height)
        .as("the same text needs more lines at 150 px than at 800 px")
        .isGreaterThan(wide.getPreferredSize().height);
  }

  @DisplayName("After a theme change the text still looks like a label, not like a text area")
  @Test
  void keepsLabelLookAfterThemeChange() {
    final WrappingText text = new WrappingText(LONG_TEXT);

    text.updateUI();

    assertThat(text.getFont())
        .as("updateUI installs the text area font again")
        .isEqualTo(UIManager.getFont("Label.font"));
    assertThat(text.getInsets()).as("and its border").isEqualTo(new Insets(0, 0, 0, 0));
  }

  @DisplayName("In a vertical box the text keeps its height, the room left over goes elsewhere")
  @Test
  void neverHigherThanItsText() {
    final WrappingText text = givenTextWithWidth(300);

    assertThat(text.getMaximumSize().height)
        .as("eg the title of the side panel's purchase above its buttons, not a gap under it")
        .isEqualTo(text.getPreferredSize().height);
  }

  @DisplayName("A font and border of its own, eg of a heading, stay after a theme change")
  @Test
  void keepsOwnFontAfterThemeChange() {
    final WrappingText text = new WrappingText(LONG_TEXT);
    final Font bold = text.getFont().deriveFont(Font.BOLD);
    text.setFont(bold);
    text.setBorder(BorderFactory.createEmptyBorder(0, 5, 8, 0));

    text.updateUI();

    assertThat(text.getFont()).as("the title of the game's action panel is bold").isEqualTo(bold);
    assertThat(text.getInsets()).isEqualTo(new Insets(0, 5, 8, 0));
  }

  @DisplayName("A heading's style follows a new text size, as bold and 2 points larger")
  @Test
  void fontStyleFollowsTextSize() {
    final Font labelFont = UIManager.getFont("Label.font");
    final WrappingText heading =
        new WrappingText(font -> font.deriveFont(Font.BOLD, font.getSize2D() + 2));
    try {
      UIManager.put("Label.font", labelFont.deriveFont(labelFont.getSize2D() + 6));

      heading.updateUI();

      assertThat(heading.getFont().getSize2D())
          .as("the text size setting made the label font 6 points larger, the heading too")
          .isEqualTo(labelFont.getSize2D() + 8);
      assertThat(heading.getFont().isBold()).isTrue();
    } finally {
      UIManager.put("Label.font", labelFont);
    }
  }

  @DisplayName("A text set on the event thread leaves the caret at the start, so nothing scrolls")
  @Test
  void textSetOnEventThreadDoesNotMoveCaret() throws Exception {
    final AtomicInteger caret = new AtomicInteger(-1);

    SwingUtilities.invokeAndWait(
        () -> {
          final WrappingText text = new WrappingText(LONG_TEXT);
          text.setText(LONG_TEXT + " Changed.");
          caret.set(text.getCaretPosition());
        });

    assertThat(caret.get())
        .as("a caret at the end scrolls the details of the Load game page to their last line")
        .isZero();
  }

  private static WrappingText givenTextWithWidth(final int width) {
    final WrappingText text = new WrappingText(LONG_TEXT);
    // the wrapped height is computed for the current size, as after a layout
    text.setSize(width, 1000);
    return text;
  }
}
