package games.strategy.engine.lobby.client.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import games.strategy.engine.chat.Chat;
import java.awt.Component;
import java.awt.Container;
import java.util.List;
import java.util.stream.Stream;
import javax.swing.JLabel;
import javax.swing.JList;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.triplea.http.client.lobby.web.socket.messages.envelopes.chat.ChatParticipant;

final class OnlinePlayerRendererTest {

  @DisplayName("A player's row shows name, status and a pill for a moderator and for the ignored")
  @Test
  void rowShowsStatusAndBadges() {
    final Chat chat = mock(Chat.class);
    when(chat.isIgnored(any())).thenReturn(true);
    final ChatParticipant moderator =
        ChatParticipant.builder()
            .userName("anna")
            .playerChatId("1")
            .isModerator(true)
            .status("looking for a game")
            .build();

    final Component row =
        new OnlinePlayerRenderer(chat)
            .getListCellRendererComponent(new JList<>(), moderator, 0, false, false);

    assertThat(shownTexts((Container) row))
        .as("what the old list wrote as \"anna [Mod] (looking for a game)\" and the ignore icon")
        .contains("anna", "looking for a game", "Moderator", "Ignored");
  }

  private static List<String> shownTexts(final Container container) {
    return all(container).filter(Component::isVisible).map(JLabel::getText).toList();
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
