package games.strategy.triplea.ui.panels.map;

import games.strategy.engine.data.GamePlayer;
import games.strategy.engine.data.Territory;
import games.strategy.engine.data.Unit;
import games.strategy.triplea.delegate.Matches;
import games.strategy.triplea.settings.Hotkey;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.event.KeyEvent;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** The keys of the map's keyboard cursor: arrows move it, Enter clicks its territory. */
enum MapCursorKey {
  UP(Hotkey.MAP_CURSOR_UP, 0, -1),
  DOWN(Hotkey.MAP_CURSOR_DOWN, 0, 1),
  LEFT(Hotkey.MAP_CURSOR_LEFT, -1, 0),
  RIGHT(Hotkey.MAP_CURSOR_RIGHT, 1, 0),
  /** Like a left click with Shift: selects all units that can move, or the destination. */
  CLICK(Hotkey.MAP_CURSOR_CLICK, 0, 0),
  /** Like a left click on a unit stack: selects one unit more. */
  CLICK_ONE(Hotkey.MAP_CURSOR_CLICK_ONE, 0, 0),
  /** Like a right click beside the units: deselects one unit. */
  RIGHT_CLICK(Hotkey.MAP_CURSOR_RIGHT_CLICK, 0, 0),
  CONTEXT_MENU(Hotkey.MAP_CURSOR_CONTEXT_MENU, 0, 0);

  private final Hotkey hotkey;
  private final int dx;
  private final int dy;

  MapCursorKey(final Hotkey hotkey, final int dx, final int dy) {
    this.hotkey = hotkey;
    this.dx = dx;
    this.dy = dy;
  }

  static Optional<MapCursorKey> of(final KeyEvent event) {
    return Arrays.stream(values()).filter(key -> key.hotkey.matches(event)).findFirst();
  }

  boolean isMove() {
    return dx != 0 || dy != 0;
  }

  boolean isRightClick() {
    return this == RIGHT_CLICK || this == CONTEXT_MENU;
  }

  /**
   * The units this key's click passes to the unit selection listeners, as the mouse would: one unit
   * more takes them from the player's own units there (a stack of the player), the others none (a
   * Shift click lets the listeners take the territory's movable units, a right click beside the
   * units deselects one). All units of the territory would be refused for allied ones.
   */
  List<Unit> clickedUnits(final Territory territory, final GamePlayer player) {
    return this == CLICK_ONE ? territory.getMatches(Matches.unitIsOwnedBy(player)) : List.of();
  }

  /**
   * Of the given centres, the one that lies best in this key's direction from {@code from}: the
   * smallest angle to the direction, then the shortest distance; none that lies 90 degrees or more
   * off. On a map that wraps around, a centre counts across the edge where that is nearer.
   *
   * @param wrapSize the map's size in the directions it wraps, 0 where it does not
   */
  <T> Optional<T> nearestInDirection(
      final Point from, final Map<T, Point> centres, final Dimension wrapSize) {
    return centres.entrySet().stream()
        .map(
            entry -> {
              final double x = wrapped(entry.getValue().x - from.x, wrapSize.width);
              final double y = wrapped(entry.getValue().y - from.y, wrapSize.height);
              final double angle = Math.abs(Math.atan2(dx * y - dy * x, dx * x + dy * y));
              return new Candidate<>(entry.getKey(), angle, Math.hypot(x, y));
            })
        .filter(candidate -> candidate.distance > 0 && candidate.angle < Math.PI / 2)
        .min(
            Comparator.<Candidate<T>>comparingDouble(Candidate::angle)
                .thenComparingDouble(Candidate::distance))
        .map(Candidate::item);
  }

  private static double wrapped(final double delta, final int size) {
    if (size <= 0 || Math.abs(delta) <= size / 2.0) {
      return delta;
    }
    return delta - Math.signum(delta) * size;
  }

  private record Candidate<T>(T item, double angle, double distance) {}
}
