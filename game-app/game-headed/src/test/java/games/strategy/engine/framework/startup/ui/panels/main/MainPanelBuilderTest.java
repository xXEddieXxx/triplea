package games.strategy.engine.framework.startup.ui.panels.main;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assumptions.assumeThat;

import java.awt.Component;
import java.awt.GraphicsEnvironment;
import javax.swing.JFrame;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class MainPanelBuilderTest {

  @Test
  @DisplayName("While a game loads its window stays, covered and locked, then is as before")
  void coveredWhileLoading() {
    assumeThat(GraphicsEnvironment.isHeadless()).as("a window is needed").isFalse();
    final JFrame setup = new JFrame();
    final Component glassPane = setup.getGlassPane();
    try {
      final Runnable uncover = MainPanelBuilder.coverWhileLoading(setup);
      final boolean covered = setup.getGlassPane() != glassPane && setup.getGlassPane().isVisible();
      final boolean locked = !setup.isEnabled();

      uncover.run();

      assertThat(covered).as("the setup screen does not show while the game loads").isTrue();
      assertThat(locked).as("no second start while the game loads").isTrue();
      assertThat(setup.getGlassPane()).as("as before, eg after a failed start").isSameAs(glassPane);
      assertThat(setup.isEnabled()).isTrue();
    } finally {
      setup.dispose();
    }
  }
}
