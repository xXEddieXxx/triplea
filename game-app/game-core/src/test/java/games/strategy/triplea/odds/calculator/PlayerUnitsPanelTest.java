package games.strategy.triplea.odds.calculator;

import static games.strategy.triplea.delegate.GameDataTestUtil.germans;
import static games.strategy.triplea.delegate.GameDataTestUtil.infantry;
import static games.strategy.triplea.delegate.GameDataTestUtil.japanese;
import static games.strategy.triplea.delegate.GameDataTestUtil.russians;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import games.strategy.engine.data.GameData;
import games.strategy.engine.data.Unit;
import games.strategy.triplea.ui.TooltipProperties;
import games.strategy.triplea.ui.UiContext;
import games.strategy.triplea.xml.TestMapGameData;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Properties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PlayerUnitsPanelTest {
  private final GameData gameData = TestMapGameData.REVISED.getGameData();

  @Test
  @DisplayName("A side holds the units of several nations")
  void holdsUnitsOfSeveralNations() {
    final PlayerUnitsPanel panel = givenPanel();
    final List<Unit> units = infantry(gameData).create(2, germans(gameData));
    units.addAll(infantry(gameData).create(1, japanese(gameData)));

    panel.init(germans(gameData), units, true, null);

    assertThat(panel.getUnits())
        .as("2 German and 1 Japanese infantry")
        .extracting(Unit::getOwner)
        .containsExactlyInAnyOrder(germans(gameData), germans(gameData), japanese(gameData));
    assertThat(panel.getPlayers()).containsExactly(germans(gameData), japanese(gameData));
  }

  @Test
  @DisplayName("Adding an ally shows its column and keeps the units entered so far")
  void addPlayerKeepsUnits() {
    final PlayerUnitsPanel panel = givenPanel();
    panel.init(germans(gameData), infantry(gameData).create(3, germans(gameData)), true, null);

    panel.addPlayer(japanese(gameData));

    assertThat(panel.getPlayers())
        .as("the ally has a column although it has no units yet")
        .contains(japanese(gameData));
    assertThat(panel.getUnits()).hasSize(3);
  }

  @Test
  @DisplayName("Choosing another main nation drops the added allies without units")
  void otherMainPlayerDropsAddedAllies() {
    final PlayerUnitsPanel panel = givenPanel();
    panel.init(germans(gameData), List.of(), true, null);
    panel.addPlayer(japanese(gameData));

    panel.init(russians(gameData), List.of(), true, null);

    assertThat(panel.getPlayers()).containsExactly(russians(gameData));
  }

  private PlayerUnitsPanel givenPanel() {
    final UiContext uiContext = mock(UiContext.class, RETURNS_DEEP_STUBS);
    when(uiContext.getFlagImageFactory().getSmallFlag(any()))
        .thenReturn(new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB));
    // a final class, which a deep stub cannot stand in for: the real one, without a map's tips
    when(uiContext.getResourceLoader().loadPropertyFile(any())).thenReturn(new Properties());
    final TooltipProperties tooltips = new TooltipProperties(uiContext);
    when(uiContext.getTooltipProperties()).thenReturn(tooltips);
    return new PlayerUnitsPanel(gameData, uiContext, false);
  }
}
