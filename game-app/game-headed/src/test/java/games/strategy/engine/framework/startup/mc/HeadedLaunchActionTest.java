package games.strategy.engine.framework.startup.mc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assumptions.assumeThat;

import java.awt.GraphicsEnvironment;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class HeadedLaunchActionTest {

  @Test
  @DisplayName("The setup's window goes once the game's window shows")
  void setupWindowGoesWhenGameShows() throws Exception {
    assumeThat(GraphicsEnvironment.isHeadless()).as("a window is needed").isFalse();
    final JFrame setup = new JFrame();
    final JPanel setupScreen = new JPanel();
    setup.add(setupScreen);
    // as MainPanelBuilder leaves it while the game loads
    SwingUtilities.invokeAndWait(() -> setup.setVisible(true));
    try {
      new HeadedLaunchAction(setupScreen).hideSetupWindow();
      SwingUtilities.invokeAndWait(() -> {});

      assertThat(setup.isVisible()).as("the game's window is in front now").isFalse();
    } finally {
      SwingUtilities.invokeAndWait(setup::dispose);
    }
  }
}
