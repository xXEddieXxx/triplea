package games.strategy.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.awt.Dimension;
import java.awt.Polygon;
import java.lang.reflect.InvocationTargetException;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

final class UtilTest {

  /**
   * @param run Runnable to be executed
   * @throws Throwable target exception raised in the Runnable executed in Event Dispatch Thread
   */
  static void runInEvenDispatchThreadAndRethrow(final Runnable run) throws Throwable {
    try {
      SwingUtilities.invokeAndWait(run);
    } catch (final InvocationTargetException e) {
      throw e.getTargetException();
    }
  }

  @Test
  void ensureOnEventDispatchThread() {
    assertDoesNotThrow(() -> runInEvenDispatchThreadAndRethrow(Util::ensureOnEventDispatchThread));
    assertThrows(IllegalStateException.class, Util::ensureOnEventDispatchThread); // negative test
  }

  @Test
  void ensureNotOnEventDispatchThread() {
    assertAll(Util::ensureNotOnEventDispatchThread); // positive test
    assertThrows(
        IllegalStateException.class,
        () -> runInEvenDispatchThreadAndRethrow(Util::ensureNotOnEventDispatchThread));
  }

  @Nested
  final class TranslatePolygonTest {
    private final Polygon polygon = new Polygon(new int[] {1, 2, 3}, new int[] {4, 5, 6}, 3);

    @Test
    void shouldTranslatePolygonBySpecifiedDisplacement() {
      final Polygon translatedPolygon = Util.translatePolygon(polygon, 2, -5);

      assertThat(translatedPolygon.xpoints).isEqualTo(new int[] {3, 4, 5});
      assertThat(translatedPolygon.ypoints).isEqualTo(new int[] {-1, 0, 1});
      assertThat(translatedPolygon.npoints).isEqualTo(3);
    }

    @Test
    void shouldNotModifyOriginalPolygon() {
      Util.translatePolygon(polygon, 2, -5);

      assertThat(polygon.xpoints).isEqualTo(new int[] {1, 2, 3});
      assertThat(polygon.ypoints).isEqualTo(new int[] {4, 5, 6});
      assertThat(polygon.npoints).isEqualTo(3);
    }
  }

  @Nested
  final class FitOnScreen {
    private final Dimension screen = new Dimension(1920, 1040);

    @Test
    @DisplayName("A window as high as many screens gets most of the screen, its content scrolls")
    void tallWindowFits() {
      final Dimension size = Util.fitOnScreen(new Dimension(1213, 11_536), screen);

      assertThat(size.height)
          .as("the unit help of Revised was 11536 px high, its OK button out of reach")
          .isLessThanOrEqualTo(screen.height)
          .isPositive();
      assertThat(size.width).as("narrow enough already").isEqualTo(1213);
    }

    @Test
    @DisplayName("A small window keeps its size")
    void smallWindowKeepsItsSize() {
      assertThat(Util.fitOnScreen(new Dimension(400, 300), screen))
          .isEqualTo(new Dimension(400, 300));
    }
  }
}
