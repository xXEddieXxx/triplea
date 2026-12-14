package games.strategy.engine.framework.startup.mc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import games.strategy.engine.framework.startup.launcher.LaunchAction;
import games.strategy.engine.framework.startup.mc.ServerModel.Hosting;
import games.strategy.engine.framework.startup.ui.panels.main.game.selector.GameSelectorModel;
import java.net.ServerSocket;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class ServerModelTest {
  private final LaunchAction launchAction = mock(LaunchAction.class);

  @DisplayName("Cancelling the host options is told apart from a failure to host")
  @Test
  void cancelledHostOptionsAreNoFailure() {
    when(launchAction.getFallbackConnection(any())).thenReturn(Optional.empty());

    final Hosting hosting = new ServerModel(new GameSelectorModel(), launchAction).initialize();

    assertThat(hosting).as("a cancel shows no failure message").isEqualTo(Hosting.CANCELLED);
  }

  @DisplayName("A port in use fails to host")
  @Test
  void portInUseFails() throws Exception {
    try (ServerSocket portInUse = new ServerSocket(0)) {
      when(launchAction.getFallbackConnection(any()))
          .thenReturn(
              Optional.of(
                  ServerConnectionProps.builder()
                      .name("host")
                      .port(portInUse.getLocalPort())
                      .build()));

      final Hosting hosting = new ServerModel(new GameSelectorModel(), launchAction).initialize();

      assertThat(hosting).as("the caller tells the player why").isEqualTo(Hosting.FAILED);
    }
  }
}
