package games.strategy.triplea.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import games.strategy.engine.chat.Chat;
import games.strategy.engine.chat.PlayerChatRenderer;
import java.awt.Component;
import java.awt.Container;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import javax.swing.ImageIcon;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.triplea.http.client.lobby.web.socket.messages.envelopes.chat.ChatParticipant;

final class GameChatPlayerRendererTest {
  private final Chat chat = mock(Chat.class);
  private final PlayerChatRenderer nations = mock(PlayerChatRenderer.class);

  @Test
  @DisplayName("A player of the game's chat is a row as in the lobby, with the nations played")
  void rowAsInLobbyWithNations() {
    givenAnnaPlaysRussiansAndIsIgnored();

    final Container row =
        (Container)
            new GameChatPlayerRenderer(chat, nations)
                .getListCellRendererComponent(new JList<>(), anna(""), 0, false, false);

    assertThat(shownTexts(row))
        .as("the name and the ignored pill")
        .contains("anna", "Ignored")
        .doesNotContain("Moderator");
    assertThat(all(row).filter(label -> label.getIcon() != null).count())
        .as("the letter avatar and, below the name, the nation's flag")
        .isEqualTo(2);
    assertThat(((JComponent) row).getToolTipText()).isEqualTo("anna plays Russians");
  }

  @Test
  @DisplayName("The line below the name is the status, else the nations, else Observer")
  void detailLine() {
    assertThat(GameChatPlayerRenderer.detailOf("back in 5", "Russians")).isEqualTo("back in 5");
    assertThat(GameChatPlayerRenderer.detailOf("", "Germans, Italians"))
        .isEqualTo("Germans, Italians");
    assertThat(GameChatPlayerRenderer.detailOf(null, ""))
        .as("one who plays no nation watches the game")
        .isEqualTo("Observer");
  }

  private void givenAnnaPlaysRussiansAndIsIgnored() {
    when(chat.isIgnored(any())).thenReturn(true);
    when(nations.nationsOf("anna")).thenReturn(Set.of("Russians"));
    when(nations.flagsOf("anna"))
        .thenReturn(
            Optional.of(new ImageIcon(new BufferedImage(12, 12, BufferedImage.TYPE_INT_ARGB))));
  }

  private static ChatParticipant anna(final String status) {
    return ChatParticipant.builder().userName("anna").playerChatId("1").status(status).build();
  }

  private static List<String> shownTexts(final Container container) {
    return all(container).map(JLabel::getText).toList();
  }

  private static Stream<JLabel> all(final Container container) {
    return Stream.of(container.getComponents())
        .filter(Component::isVisible)
        .flatMap(
            child ->
                Stream.concat(
                    Stream.of(child).filter(JLabel.class::isInstance).map(JLabel.class::cast),
                    child instanceof Container inner ? all(inner) : Stream.empty()));
  }
}
