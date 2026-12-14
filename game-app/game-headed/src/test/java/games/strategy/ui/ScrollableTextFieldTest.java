package games.strategy.ui;

import static org.assertj.core.api.Assertions.assertThat;

import games.strategy.ui.ScrollableTextField.ArrowIcon;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.triplea.swing.IntTextField;

final class ScrollableTextFieldTest {
  @Test
  @DisplayName("The buttons keep some room from the field, they do not touch it")
  void roomBetweenFieldAndButtons() {
    final ScrollableTextField field = new ScrollableTextField(0, 10);
    field.setSize(field.getPreferredSize());
    layOut(field);

    final Component text = field.getComponent(0);
    final Container upAndDown = (Container) field.getComponent(1);
    final Component upButton = upAndDown.getComponent(0);

    assertThat(upAndDown.getX() + upButton.getX() - (text.getX() + text.getWidth()))
        .as("eg in the purchase window, field and arrow buttons apart")
        .isGreaterThanOrEqualTo(4);
  }

  @Test
  @DisplayName("The arrows are painted in the button's text color, so they show on dark themes")
  void arrowsInTextColor() {
    final JButton button = new JButton();
    button.setForeground(Color.WHITE);
    final BufferedImage image = new BufferedImage(20, 20, BufferedImage.TYPE_INT_ARGB);
    final Graphics2D g = image.createGraphics();

    ArrowIcon.MAX.paintIcon(button, g, 2, 2);
    g.dispose();

    assertThat(image.getRGB(2 + 4, 2))
        .as("the bar of the max arrow at its top, in the text color")
        .isEqualTo(Color.WHITE.getRGB());
  }

  @Test
  @DisplayName("Each button says what it does")
  void buttonsHaveToolTips() {
    final ScrollableTextField field = new ScrollableTextField(0, 10);

    assertThat(buttonsOf(field))
        .extracting(JButton::getToolTipText)
        .as("one more, one less, as many as possible, none")
        .containsExactly("One more", "One less", "As many as possible", "None");
  }

  private static List<JButton> buttonsOf(final ScrollableTextField field) {
    return Arrays.stream(field.getComponents())
        .filter(JPanel.class::isInstance)
        .flatMap(pair -> Arrays.stream(((JPanel) pair).getComponents()))
        .filter(JButton.class::isInstance)
        .map(JButton.class::cast)
        .toList();
  }

  @Test
  void minimumSizeIsPreferredSize() {
    final ScrollableTextField textField = new ScrollableTextField(0, 5);

    assertThat(textField.getMinimumSize()).isEqualTo(textField.getPreferredSize());
  }

  @Test
  void arrowButtonsStayOnTheTextFieldRowWhenTheCellIsTooNarrow() {
    final ScrollableTextField textField = new ScrollableTextField(0, 5);
    // like a purchase window cell: a label above the field that makes the cell want more width
    final JPanel cell = new JPanel(new GridBagLayout());
    final GridBagConstraints constraints = new GridBagConstraints();
    constraints.gridy = 0;
    cell.add(new JLabel("a label wider than the text field and its buttons"), constraints);
    constraints.gridy = 1;
    cell.add(textField, constraints);

    cell.setSize(cell.getPreferredSize().width - 1, cell.getPreferredSize().height);
    layOut(cell);

    final Component arrowButtons = textField.getComponent(1);
    assertThat(arrowButtons.getY()).isZero();
    assertThat(arrowButtons.getX() + arrowButtons.getWidth())
        .isLessThanOrEqualTo(textField.getWidth());
  }

  @Test
  void typingAValueUpdatesWhichArrowButtonsAreEnabled() {
    final ScrollableTextField textField = new ScrollableTextField(0, 5);
    final IntTextField text = (IntTextField) textField.getComponent(0);
    final Container upDown = (Container) textField.getComponent(1);
    final JButton upButton = (JButton) upDown.getComponent(0);
    final JButton downButton = (JButton) upDown.getComponent(1);

    text.setText("3");

    assertThat(downButton.isEnabled()).isTrue();
    assertThat(upButton.isEnabled()).isTrue();

    text.setText("5");

    assertThat(upButton.isEnabled()).isFalse();
  }

  private static void layOut(final Container container) {
    container.doLayout();
    for (final Component child : container.getComponents()) {
      if (child instanceof Container childContainer) {
        layOut(childContainer);
      }
    }
  }
}
