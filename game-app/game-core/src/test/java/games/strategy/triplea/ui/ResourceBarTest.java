package games.strategy.triplea.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import games.strategy.triplea.xml.TestMapGameData;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class ResourceBarTest {
  @Test
  @DisplayName("The resources sit in the turn guide without a frame of their own")
  void noFrame() {
    final ResourceBar bar =
        new ResourceBar(TestMapGameData.REVISED.getGameData(), mock(UiContext.class));

    assertThat(bar.getBorder())
        .as("an etched frame around them looked foreign in the slim top bar")
        .isNull();
  }
}
