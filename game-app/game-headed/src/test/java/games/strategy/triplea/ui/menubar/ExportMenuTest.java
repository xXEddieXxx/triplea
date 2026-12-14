package games.strategy.triplea.ui.menubar;

import static org.assertj.core.api.Assertions.assertThat;

import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.WindowConstants;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.triplea.test.common.swing.DisabledInHeadlessGraphicsEnvironment;

@ExtendWith(DisabledInHeadlessGraphicsEnvironment.class)
final class ExportMenuTest {

  @DisplayName("Export Setup Charts is a window of the game, gone when it is closed")
  @Test
  void setupChartsBelongToTheGame() {
    final JFrame game = new JFrame();
    try {
      final JDialog charts = ExportMenu.newSetupChartsDialog(game, new JPanel());

      assertThat(charts.getOwner())
          .as("an ownerless frame stayed open after the game")
          .isSameAs(game);
      assertThat(charts.getDefaultCloseOperation())
          .as("closing it frees it, not only hides it")
          .isEqualTo(WindowConstants.DISPOSE_ON_CLOSE);
      charts.dispose();
    } finally {
      game.dispose();
    }
  }
}
