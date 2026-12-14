package games.strategy.triplea.ui;

import static games.strategy.triplea.delegate.GameDataTestUtil.germans;
import static games.strategy.triplea.delegate.GameDataTestUtil.territory;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import games.strategy.engine.data.GameData;
import games.strategy.engine.data.Resource;
import games.strategy.engine.data.Territory;
import games.strategy.triplea.settings.AbstractClientSettingTestCase;
import games.strategy.triplea.xml.TestMapGameData;
import java.awt.Component;
import java.awt.Container;
import java.util.Optional;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.triplea.java.collections.IntegerMap;

final class BottomBarTest extends AbstractClientSettingTestCase {

  @Test
  @DisplayName("The bar under the map is a line high while no territory is under the mouse")
  void lineHighWithoutTerritory() {
    final BottomBar bar = new BottomBar(mock(UiContext.class), false);

    assertThat(bar.getPreferredSize().height)
        .as("its parts take the bar's height; the player's details that gave it one moved away")
        .isGreaterThan(bar.getFontMetrics(bar.getFont()).getHeight());
  }

  @Test
  @DisplayName("The territory's name keeps its width, so its details follow it from the left")
  void territoryDetailsAsOneGroup() throws Exception {
    final GameData gameData = TestMapGameData.REVISED.getGameData();
    final BottomBar bar = new BottomBar(givenUiContext(gameData), false);
    bar.setSize(1600, 32);
    final Territory germany = territory("Germany", gameData);

    bar.setTerritory(germany);
    SwingUtilities.invokeAndWait(() -> layOut(bar));

    final JLabel name = findLabel(bar, "Germany").orElseThrow();
    assertThat(name.getWidth())
        .as("a name as wide as the bar left pushed production and units to the right")
        .isEqualTo(name.getPreferredSize().width);
  }

  private static UiContext givenUiContext(final GameData gameData) {
    final UiContext uiContext = mock(UiContext.class, RETURNS_DEEP_STUBS);
    when(uiContext.getCurrentPlayer()).thenReturn(germans(gameData));
    when(uiContext.isShowUnitsInStatusBar()).thenReturn(false);
    when(uiContext.getResourceImageFactory().getLabel(any(Resource.class), any(IntegerMap.class)))
        .thenAnswer(invocation -> new JLabel("10"));
    when(uiContext.getResourceImageFactory().getLabel(any(Resource.class), anyString()))
        .thenAnswer(invocation -> new JLabel("10"));
    return uiContext;
  }

  private static void layOut(final Container container) {
    container.doLayout();
    for (final Component child : container.getComponents()) {
      if (child instanceof Container childContainer) {
        layOut(childContainer);
      }
    }
  }

  private static Optional<JLabel> findLabel(final Container container, final String text) {
    for (final Component child : container.getComponents()) {
      if (child instanceof JLabel label
          && label.getText() != null
          && label.getText().contains(text)) {
        return Optional.of(label);
      }
      if (child instanceof Container childContainer) {
        final Optional<JLabel> found = findLabel(childContainer, text);
        if (found.isPresent()) {
          return found;
        }
      }
    }
    return Optional.empty();
  }
}
