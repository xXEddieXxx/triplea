package org.triplea.swing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.awt.Dimension;
import java.awt.Rectangle;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JPanel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.triplea.test.common.swing.DisabledInHeadlessGraphicsEnvironment;

@ExtendWith(DisabledInHeadlessGraphicsEnvironment.class)
final class JDialogBuilderTest {

  @DisplayName("A dialog opens in the middle of its parent, owned by it")
  @Test
  void centeredOnParent() {
    final JFrame parent = givenShowingFrame();
    try {
      final JDialog dialog =
          new JDialogBuilder().parent(parent).title("Charts").add(givenContent()).build();

      final Rectangle bounds = dialog.getBounds();
      assertThat(dialog.getOwner()).as("closed with its parent").isSameAs(parent);
      assertThat(bounds.getCenterX())
          .as("its middle, not its corner, on the parent's middle")
          .isCloseTo(parent.getBounds().getCenterX(), within(1.0));
      assertThat(bounds.getCenterY())
          .as("its middle, not its corner, on the parent's middle")
          .isCloseTo(parent.getBounds().getCenterY(), within(1.0));
      dialog.dispose();
    } finally {
      parent.dispose();
    }
  }

  private static JFrame givenShowingFrame() {
    final JFrame frame = new JFrame();
    frame.setBounds(100, 100, 800, 600);
    frame.setVisible(true);
    return frame;
  }

  private static JPanel givenContent() {
    final JPanel content = new JPanel();
    content.setPreferredSize(new Dimension(300, 200));
    return content;
  }
}
