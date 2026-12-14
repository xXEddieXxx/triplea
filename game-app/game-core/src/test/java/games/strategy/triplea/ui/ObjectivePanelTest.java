package games.strategy.triplea.ui;

import static org.assertj.core.api.Assertions.assertThat;

import games.strategy.triplea.ui.ObjectiveSections.Objective;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import javax.swing.Icon;
import javax.swing.JLabel;
import javax.swing.JPanel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class ObjectivePanelTest {

  @Test
  @DisplayName("A section of the map's objectives shows as words, not as its key")
  void sectionTitleInWords() {
    assertThat(ObjectivePanel.sectionTitle("Victory_Conditions"))
        .as("Oil and Snow's last section; a heading of one long word does not fit a narrow panel")
        .isEqualTo("Victory Conditions");
    assertThat(ObjectivePanel.sectionTitle("Vichy-French")).isEqualTo("Vichy-French");
  }

  @Test
  @DisplayName("A change within 10 s of the last test waits the rest of the time, then is tested")
  void changeTooSoonWaitsForTheRest() {
    final Instant lastReload = Instant.parse("2026-01-01T10:00:00Z");

    final Duration soon = ObjectivePanel.untilDue(lastReload, lastReload.plusSeconds(4));
    final Duration late = ObjectivePanel.untilDue(lastReload, lastReload.plusSeconds(11));

    assertThat(soon).as("4 s after the last test, 6 s are left to wait").hasSeconds(6);
    assertThat(late.isNegative()).as("after 10 s the objectives are tested at once").isTrue();
  }

  @Test
  @DisplayName("A section's heading and its count are whole where both do not fit on one line")
  void headingNeverCut() {
    final JLabel title = new JLabel("VICTORY CONDITIONS");
    final JLabel count = new JLabel("0 of 2 met");
    final JPanel heading = ObjectivePanel.newHeading(title, count);

    heading.setSize(title.getPreferredSize().width + 10, 100);
    heading.doLayout();

    assertThat(List.of(title.getWidth(), count.getWidth()))
        .as("the side panel's narrowest has room for the title, not for the count beside it")
        .containsExactly(title.getPreferredSize().width + 10, title.getPreferredSize().width + 10);
    assertThat(count.getY())
        .as("the count below the title")
        .isGreaterThanOrEqualTo(title.getHeight());
  }

  @Test
  @DisplayName("A met objective shows a painted check in a disc, one not met an empty ring")
  void markPaintedNotGlyph() {
    final JLabel met = ObjectivePanel.newMark(new Objective("Hold Paris", true, "Met now", ""));
    final JLabel open = ObjectivePanel.newMark(new Objective("Hold Rome", false, "Not met", ""));

    assertThat(met.getText() + open.getText())
        .as("no ✓ or ○ glyph, which fonts on Windows may lack")
        .doesNotContain("✓", "○");
    assertThat(centerAlpha(met)).as("the disc of a met objective is filled").isEqualTo(255);
    assertThat(centerAlpha(open)).as("the ring of one not met is empty inside").isZero();
    assertThat(List.of(met, open))
        .extracting(mark -> mark.getAccessibleContext().getAccessibleName())
        .as("screen readers say what the mark means")
        .containsExactly("Met", "Not met");
  }

  private static int centerAlpha(final JLabel mark) {
    final Icon icon = mark.getIcon();
    final BufferedImage image =
        new BufferedImage(icon.getIconWidth(), icon.getIconHeight(), BufferedImage.TYPE_INT_ARGB);
    final Graphics2D graphics = image.createGraphics();
    icon.paintIcon(mark, graphics, 0, 0);
    graphics.dispose();
    return image.getRGB(icon.getIconWidth() / 2, icon.getIconHeight() / 2) >>> 24;
  }
}
