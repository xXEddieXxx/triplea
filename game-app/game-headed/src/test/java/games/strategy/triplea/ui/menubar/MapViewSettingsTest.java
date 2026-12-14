package games.strategy.triplea.ui.menubar;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import games.strategy.triplea.settings.MapSetting;
import games.strategy.triplea.settings.ToggleSwitch;
import games.strategy.triplea.ui.UiContext;
import games.strategy.triplea.ui.panels.map.MapPanel;
import javax.swing.JCheckBox;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class MapViewSettingsTest {
  private final UiContext uiContext = mock(UiContext.class);
  private final MapPanel map = mock(MapPanel.class);

  @DisplayName("Show the units is a switch like the other on/off settings, and hides the units")
  @Test
  void showUnitsIsASwitch() {
    when(uiContext.getShowUnits()).thenReturn(true);
    final MapSetting showUnits = MapViewSettings.newShowUnits(uiContext, map);

    ((JCheckBox) showUnits.control()).doClick();

    assertThat(showUnits.control())
        .as("all other on/off settings of the page are switches")
        .isInstanceOf(ToggleSwitch.class);
    verify(uiContext).setShowUnits(false);
    verify(map).resetMap();
  }
}
