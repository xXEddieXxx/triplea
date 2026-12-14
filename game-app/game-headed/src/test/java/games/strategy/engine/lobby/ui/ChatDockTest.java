package games.strategy.engine.lobby.ui;

import static org.assertj.core.api.Assertions.assertThat;

import games.strategy.engine.lobby.ui.ChatDock.Place;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class ChatDockTest {

  @DisplayName("A chat docks beside a wide page, pops out, and docks again")
  @Test
  void chatDocksAndPopsOut() throws Exception {
    final ChatDock<JPanel> dock = givenCountingDock();
    final List<Place> places = new ArrayList<>();

    SwingUtilities.invokeAndWait(
        () -> {
          dock.showWide();
          places.add(dock.where());
          dock.popOut();
          places.add(dock.where());
          dock.closeCard();
          places.add(dock.where());
          dock.dockAgain();
          places.add(dock.where());
          dock.showNarrow();
          places.add(dock.where());
        });

    assertThat(places)
        .as("popped out it stays out of the dock, also when closed, until docked again")
        .containsExactly(Place.DOCKED, Place.FLOATING, Place.HIDDEN, Place.DOCKED, Place.HIDDEN);
    assertThat(OnlineUi.isWide(1000)).as("too narrow for the column beside").isFalse();
    assertThat(OnlineUi.isWide(1280)).as("room for the docked chat").isTrue();
  }

  @DisplayName("The docked chat is a column of the page without a frame across its top")
  @Test
  void dockedChatHasNoTopBorder() throws Exception {
    final ChatDock<JPanel> dock = givenCountingDock();
    final BufferedImage picture = new BufferedImage(300, 400, BufferedImage.TYPE_INT_ARGB);

    SwingUtilities.invokeAndWait(
        () -> {
          dock.showWide();
          dock.dock().setSize(300, 400);
          final Graphics2D graphics = picture.createGraphics();
          dock.dock().paint(graphics);
          graphics.dispose();
        });

    assertThat(new Color(picture.getRGB(150, 0), true).getAlpha())
        .as("nothing painted at the top edge, as in the app; a card's outline would be there")
        .isZero();
    assertThat(new Color(picture.getRGB(299, 200), true).getAlpha())
        .as("the line at its right parts it from the board, as the right column's does")
        .isNotZero();
  }

  private static ChatDock<JPanel> givenCountingDock() throws Exception {
    final AtomicReference<ChatDock<JPanel>> dock = new AtomicReference<>();
    SwingUtilities.invokeAndWait(
        () -> {
          dock.set(ChatDock.newDock(new JPanel(), "Lobby chat", () -> {}, () -> {}));
          dock.get().channelOpened();
        });
    return dock.get();
  }
}
