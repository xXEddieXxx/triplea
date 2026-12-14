package games.strategy.triplea.odds.calculator;

import static games.strategy.triplea.delegate.GameDataTestUtil.british;
import static games.strategy.triplea.delegate.GameDataTestUtil.germans;
import static games.strategy.triplea.delegate.GameDataTestUtil.infantry;
import static games.strategy.triplea.delegate.GameDataTestUtil.russians;
import static games.strategy.triplea.delegate.GameDataTestUtil.territory;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import games.strategy.engine.data.GameData;
import games.strategy.engine.data.Territory;
import games.strategy.engine.data.changefactory.ChangeFactory;
import games.strategy.triplea.settings.AbstractClientSettingTestCase;
import games.strategy.triplea.ui.TooltipProperties;
import games.strategy.triplea.ui.UiContext;
import games.strategy.triplea.xml.TestMapGameData;
import java.awt.Component;
import java.awt.Container;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class BattleCalculatorPanelTest extends AbstractClientSettingTestCase {
  private final GameData gameData = TestMapGameData.REVISED.getGameData();

  @Test
  @DisplayName("Add attackers takes the units of the attacker's allies in the territory too")
  void addAttackersFromTakesAllies() {
    final BattleCalculatorPanel panel = givenPanelWithRussiansAttackingGermans();
    final Territory germany = givenTerritoryWithBritishInfantry();

    final boolean added = panel.addAttackersFrom(germany);

    assertThat(added)
        .as("the British infantry is allied to the Russian attacker, the German units are not")
        .isTrue();
  }

  @Test
  @DisplayName("Add defenders reports a territory without units of the defending side")
  void addDefendersFromReportsMissingUnits() {
    final BattleCalculatorPanel panel = givenPanelWithRussiansAttackingGermans();
    final Territory seaZone = territory("1 Sea Zone", gameData);
    gameData.performChange(ChangeFactory.removeUnits(seaZone, seaZone.getUnits()));

    final boolean added = panel.addDefendersFrom(seaZone);

    assertThat(added).as("an empty sea zone has no defenders to add").isFalse();
  }

  @Test
  @DisplayName("The calculator keeps its columns' widths when results arrive")
  void resultsKeepTheColumns() {
    final BattleCalculatorPanel panel = givenPanelWithRussiansAttackingGermans();
    final List<JLabel> results = resultLabelsOf(panel);
    final List<Integer> placesWithoutResults = placesOf(panel, results);

    results.forEach(result -> result.setText("-123.45 / 120"));

    assertThat(placesOf(panel, results))
        .as("the results' column has room for them before, so no column moves or widens")
        .isEqualTo(placesWithoutResults);
  }

  /** The panel's width and the left edge of each result, laid out at the panel's own size. */
  private static List<Integer> placesOf(final JComponent panel, final List<JLabel> results) {
    panel.setSize(panel.getPreferredSize());
    layOut(panel);
    final List<Integer> places = new ArrayList<>();
    places.add(panel.getPreferredSize().width);
    results.forEach(result -> places.add(SwingUtilities.convertPoint(result, 0, 0, panel).x));
    return places;
  }

  private static void layOut(final Container container) {
    container.doLayout();
    for (final Component child : container.getComponents()) {
      if (child instanceof Container childContainer) {
        layOut(childContainer);
      }
    }
  }

  /** The values of the results, which show "------" while there are none. */
  private static List<JLabel> resultLabelsOf(final Container container) {
    final List<JLabel> labels = new ArrayList<>();
    for (final Component component : container.getComponents()) {
      if (component instanceof JLabel label && "------".equals(label.getText())) {
        labels.add(label);
      } else if (component instanceof Container child) {
        labels.addAll(resultLabelsOf(child));
      }
    }
    return labels;
  }

  private BattleCalculatorPanel givenPanelWithRussiansAttackingGermans() {
    final UiContext uiContext = mock(UiContext.class, RETURNS_DEEP_STUBS);
    when(uiContext.getFlagImageFactory().getSmallFlag(any()))
        .thenReturn(new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB));
    // a final class, which a deep stub cannot stand in for: the real one, without a map's tips
    when(uiContext.getResourceLoader().loadPropertyFile(any())).thenReturn(new Properties());
    final TooltipProperties tooltips = new TooltipProperties(uiContext);
    when(uiContext.getTooltipProperties()).thenReturn(tooltips);
    final BattleCalculatorPanel panel = new BattleCalculatorPanel(gameData, uiContext, null);
    panel.setDefenderWithUnits(germans(gameData), infantry(gameData).create(1, germans(gameData)));
    panel.setAttackerWithUnits(
        russians(gameData), infantry(gameData).create(1, russians(gameData)));
    return panel;
  }

  private Territory givenTerritoryWithBritishInfantry() {
    final Territory germany = territory("Germany", gameData);
    gameData.performChange(
        ChangeFactory.addUnits(germany, infantry(gameData).create(1, british(gameData))));
    return germany;
  }
}
