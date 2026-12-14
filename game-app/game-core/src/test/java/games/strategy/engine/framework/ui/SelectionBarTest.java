package games.strategy.engine.framework.ui;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import javax.swing.JButton;
import javax.swing.JLabel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class SelectionBarTest {
  private static final String HINT = "Ctrl- or Shift-click to select several";

  private final JButton action = new JButton("Delete 2");
  private final JButton clear = new JButton("Clear");
  private final SelectionBar bar =
      new SelectionBar(HINT, count -> count + " selected", clear, action);

  @Test
  @DisplayName("One selected entry: the hint how to select several, no actions")
  void oneSelectedShowsHint() {
    bar.showSelected(1);

    assertThat(text()).isEqualTo(HINT);
    assertThat(action.isVisible()).as("nothing to do for several").isFalse();
    assertThat(clear.isVisible()).isFalse();
  }

  @Test
  @DisplayName("Several selected entries: their number, the actions and Clear")
  void severalSelectedShowActions() {
    bar.showSelected(3);

    assertThat(text()).isEqualTo("3 selected");
    assertThat(action.isVisible()).as("eg delete all of them at once").isTrue();
    assertThat(clear.isVisible()).isTrue();
  }

  @Test
  @DisplayName("The bar keeps its height when its buttons show, so the list below does not jump")
  void sameHeightWithButtons() {
    bar.showSelected(1);
    final int withHint = bar.getPreferredSize().height;

    bar.showSelected(2);

    assertThat(bar.getPreferredSize().height).isEqualTo(withHint);
  }

  private String text() {
    return Arrays.stream(bar.getComponents())
        .filter(JLabel.class::isInstance)
        .map(JLabel.class::cast)
        .map(JLabel::getText)
        .findFirst()
        .orElseThrow();
  }
}
