package games.strategy.triplea.ui.panels.map;

import static games.strategy.triplea.delegate.GameDataTestUtil.addTo;
import static games.strategy.triplea.delegate.GameDataTestUtil.germans;
import static games.strategy.triplea.delegate.GameDataTestUtil.infantry;
import static games.strategy.triplea.delegate.GameDataTestUtil.italians;
import static games.strategy.triplea.delegate.GameDataTestUtil.territory;
import static org.assertj.core.api.Assertions.assertThat;

import games.strategy.engine.data.GameData;
import games.strategy.engine.data.Territory;
import games.strategy.engine.data.Unit;
import games.strategy.triplea.xml.TestMapGameData;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.swing.JPanel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class MapCursorKeyTest {
  private static final Point FROM = new Point(500, 500);
  private static final Dimension NO_WRAP = new Dimension(0, 0);

  @DisplayName("Alt+Enter passes the player's own units only, as a click on the player's stack")
  @Test
  void clickOnePassesOwnUnitsOnly() {
    final GameData data = TestMapGameData.REVISED.getGameData();
    final Territory germany = givenGermanyWithItalianInfantry(data);

    final List<Unit> units = MapCursorKey.CLICK_ONE.clickedUnits(germany, germans(data));

    assertThat(units)
        .as("the move panel refuses a click that passes allied units, selecting nothing")
        .isNotEmpty()
        .allMatch(unit -> unit.isOwnedBy(germans(data)));
  }

  @DisplayName("Enter passes no units, as a Shift click: the listeners take the movable ones")
  @Test
  void clickPassesNoUnits() {
    final GameData data = TestMapGameData.REVISED.getGameData();
    final Territory germany = givenGermanyWithItalianInfantry(data);

    assertThat(MapCursorKey.CLICK.clickedUnits(germany, germans(data)))
        .as("allied units passed along would make the move panel refuse the click")
        .isEmpty();
  }

  private static Territory givenGermanyWithItalianInfantry(final GameData data) {
    final Territory germany = territory("Germany", data);
    addTo(germany, infantry(data).create(1, italians(data)));
    return germany;
  }

  @DisplayName("Right picks the neighbour closest to straight right, before a nearer one off it")
  @Test
  void picksSmallestAngleFirst() {
    final Map<String, Point> centres =
        Map.of(
            "far straight right", new Point(800, 500),
            "near, a bit up", new Point(600, 450),
            "left", new Point(300, 500));

    final Optional<String> chosen = MapCursorKey.RIGHT.nearestInDirection(FROM, centres, NO_WRAP);

    assertThat(chosen).as("the angle decides before the distance").contains("far straight right");
  }

  @DisplayName("Of neighbours in the same direction the nearer one wins")
  @Test
  void picksNearerOnSameAngle() {
    final Map<String, Point> centres =
        Map.of("far below", new Point(500, 900), "near below", new Point(500, 600));

    final Optional<String> chosen = MapCursorKey.DOWN.nearestInDirection(FROM, centres, NO_WRAP);

    assertThat(chosen).contains("near below");
  }

  @DisplayName("No neighbour 90 degrees or more off the direction is chosen")
  @Test
  void ignoresNeighboursOffTheDirection() {
    final Map<String, Point> centres =
        Map.of("right", new Point(700, 500), "below", new Point(500, 700));

    final Optional<String> chosen = MapCursorKey.UP.nearestInDirection(FROM, centres, NO_WRAP);

    assertThat(chosen).as("nothing lies above").isEmpty();
  }

  @DisplayName("On a map that wraps around, a neighbour across the right edge lies to the right")
  @Test
  void countsAcrossTheWrappingEdge() {
    final Point nearRightEdge = new Point(980, 500);
    final Map<String, Point> centres = Map.of("across the edge", new Point(20, 500));

    final Optional<String> right =
        MapCursorKey.RIGHT.nearestInDirection(nearRightEdge, centres, new Dimension(1000, 0));
    final Optional<String> left =
        MapCursorKey.LEFT.nearestInDirection(nearRightEdge, centres, new Dimension(1000, 0));

    assertThat(right)
        .as("40 px right across the edge, not 960 px left")
        .contains("across the edge");
    assertThat(left).isEmpty();
  }

  @DisplayName(
      "Arrows move, Enter clicks, Alt+Enter adds one, Shift+Enter and menu key right click")
  @Test
  void mapsKeysToActions() {
    assertThat(MapCursorKey.of(givenKey(KeyEvent.VK_UP, 0))).contains(MapCursorKey.UP);
    assertThat(MapCursorKey.of(givenKey(KeyEvent.VK_LEFT, 0))).contains(MapCursorKey.LEFT);
    assertThat(MapCursorKey.of(givenKey(KeyEvent.VK_ENTER, 0))).contains(MapCursorKey.CLICK);
    assertThat(MapCursorKey.of(givenKey(KeyEvent.VK_ENTER, InputEvent.ALT_DOWN_MASK)))
        .contains(MapCursorKey.CLICK_ONE);
    assertThat(MapCursorKey.of(givenKey(KeyEvent.VK_ENTER, InputEvent.SHIFT_DOWN_MASK)))
        .contains(MapCursorKey.RIGHT_CLICK);
    assertThat(MapCursorKey.of(givenKey(KeyEvent.VK_CONTEXT_MENU, 0)))
        .contains(MapCursorKey.CONTEXT_MENU);
  }

  @DisplayName("Shift+arrows (scrolling) and Ctrl+Enter (Done) are left to their bindings")
  @Test
  void leavesOtherKeysAlone() {
    assertThat(MapCursorKey.of(givenKey(KeyEvent.VK_UP, InputEvent.SHIFT_DOWN_MASK)))
        .as("Shift and the arrow keys scroll the map")
        .isEmpty();
    assertThat(MapCursorKey.of(givenKey(KeyEvent.VK_ENTER, InputEvent.CTRL_DOWN_MASK)))
        .as("Ctrl+Enter ends the phase")
        .isEmpty();
  }

  private static KeyEvent givenKey(final int keyCode, final int modifiers) {
    return new KeyEvent(
        new JPanel(), KeyEvent.KEY_PRESSED, 0, modifiers, keyCode, KeyEvent.CHAR_UNDEFINED);
  }
}
