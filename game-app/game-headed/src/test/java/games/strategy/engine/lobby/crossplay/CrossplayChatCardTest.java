package games.strategy.engine.lobby.crossplay;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class CrossplayChatCardTest {
  private static final Dimension WINDOW = new Dimension(1200, 800);
  private static final Rectangle CARD = new Rectangle(800, 100, 380, 480);

  @DisplayName("A card dragged beyond the window's edge stops at the edge")
  @Test
  void movedCardStaysInside() {
    final Rectangle moved =
        CrossplayChatCard.dragged(CARD, CrossplayChatCard.MOVE, new Point(500, -300), WINDOW);

    assertThat(moved)
        .as("its size unchanged, at the top right corner")
        .isEqualTo(new Rectangle(820, 0, 380, 480));
  }

  @DisplayName("A card resized beyond the window ends at the window's edge")
  @Test
  void resizedCardEndsAtTheEdge() {
    final Rectangle resized =
        CrossplayChatCard.dragged(
            CARD, CrossplayChatCard.RIGHT | CrossplayChatCard.BOTTOM, new Point(400, 400), WINDOW);

    assertThat(resized)
        .as("the left and top edges stay, the others stop at the window")
        .isEqualTo(new Rectangle(800, 100, 400, 700));
  }

  @DisplayName("A card resized smaller than the smallest size keeps the smallest size")
  @Test
  void resizedCardKeepsTheSmallestSize() {
    final Rectangle resized =
        CrossplayChatCard.dragged(
            CARD, CrossplayChatCard.LEFT | CrossplayChatCard.TOP, new Point(1000, 1000), WINDOW);

    assertThat(resized.getSize())
        .as("the dragged edges stop where the card is as small as it gets")
        .isEqualTo(CrossplayChatCard.MIN_SIZE);
    assertThat(resized.x + resized.width)
        .as("the right edge was not dragged")
        .isEqualTo(CARD.x + CARD.width);
  }

  @DisplayName("A card of a window that became smaller fits into it")
  @Test
  void cardFitsASmallerWindow() {
    final Rectangle kept = CrossplayChatCard.keptInside(CARD, new Dimension(600, 400));

    assertThat(kept)
        .as("no larger than the window, and inside it")
        .isEqualTo(new Rectangle(220, 0, 380, 400));
  }
}
