package games.strategy.engine.lobby.ui;

import static org.assertj.core.api.Assertions.assertThat;

import games.strategy.engine.framework.map.download.MapPreviews;
import games.strategy.engine.framework.map.download.MapPreviews.Size;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.HashSet;
import java.util.Set;
import javax.swing.JComponent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class OnlineUiTest {
  private static final int WIDTH = 150;
  private static final int HEIGHT = 124;

  @DisplayName(
      "A map that is not installed shows a map icon in its picture's box, not an empty box")
  @Test
  void placeholderForMissingPicture() {
    final JComponent picture = OnlineUi.newMapPicture(new MapPreviews(Size.ROW), "", WIDTH, HEIGHT);

    final Set<Integer> colorsInTheMiddle = colorsInTheMiddleOf(givenPainted(picture));

    assertThat(colorsInTheMiddle)
        .as("the box's color and the lines of the icon in its middle")
        .hasSizeGreaterThan(1);
  }

  private static BufferedImage givenPainted(final JComponent picture) {
    picture.setSize(WIDTH, HEIGHT);
    final BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_ARGB);
    final Graphics2D graphics = image.createGraphics();
    picture.paint(graphics);
    graphics.dispose();
    return image;
  }

  private static Set<Integer> colorsInTheMiddleOf(final BufferedImage image) {
    final Set<Integer> colors = new HashSet<>();
    for (int x = WIDTH / 3; x < 2 * WIDTH / 3; x++) {
      for (int y = HEIGHT / 3; y < 2 * HEIGHT / 3; y++) {
        colors.add(image.getRGB(x, y));
      }
    }
    return colors;
  }
}
