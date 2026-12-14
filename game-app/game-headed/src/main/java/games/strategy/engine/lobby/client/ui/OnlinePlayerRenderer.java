package games.strategy.engine.lobby.client.ui;

import games.strategy.engine.chat.Chat;
import games.strategy.engine.lobby.ui.OnlineUi;
import games.strategy.engine.lobby.ui.OnlineUi.Surface;
import games.strategy.engine.lobby.ui.OnlineUi.Tone;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.ListCellRenderer;
import org.triplea.domain.data.UserName;
import org.triplea.http.client.lobby.web.socket.messages.envelopes.chat.ChatParticipant;

/**
 * A player of the lobby's Online list as a row of the cross-platform screen: the first letter of
 * the name on a disc, the name with the status below it, and pills for a moderator and for a player
 * the local player ignores. Texts of players are never read as HTML.
 */
final class OnlinePlayerRenderer implements ListCellRenderer<ChatParticipant> {
  private static final int AVATAR_SIZE = 32;

  private final Chat chat;
  private final JLabel avatar = new JLabel();
  private final JLabel name = OnlineUi.newText("");
  private final JLabel status = OnlineUi.newQuietText("");
  private final JLabel moderator = OnlineUi.newPill("Moderator", Tone.STRONG);
  private final JLabel ignored = OnlineUi.newPill("Ignored", Tone.QUIET);
  private final Surface row = new Surface(new BorderLayout(10, 0), OnlineUi.surface(), 14);
  private final JPanel cell = new JPanel(new BorderLayout());

  OnlinePlayerRenderer(final Chat chat) {
    this.chat = chat;
    final JPanel texts = new JPanel(new GridLayout(0, 1, 0, 1));
    texts.setOpaque(false);
    texts.add(name);
    texts.add(status);
    final JPanel pills = new JPanel(new FlowLayout(FlowLayout.TRAILING, 4, 0));
    pills.setOpaque(false);
    pills.add(ignored);
    pills.add(moderator);
    row.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
    row.add(avatar, BorderLayout.WEST);
    row.add(texts, BorderLayout.CENTER);
    row.add(OnlineUi.centeredVertically(pills), BorderLayout.EAST);
    // room between the rows, in the list's color
    cell.setBorder(BorderFactory.createEmptyBorder(0, 0, 4, 0));
    cell.add(row);
  }

  @Override
  public Component getListCellRendererComponent(
      final JList<? extends ChatParticipant> list,
      final ChatParticipant player,
      final int index,
      final boolean isSelected,
      final boolean cellHasFocus) {
    avatar.setIcon(OnlineUi.newLetterAvatar(player.getUserName(), AVATAR_SIZE));
    name.setText(player.getUserName());
    status.setText(player.getStatus());
    moderator.setVisible(player.isModerator());
    ignored.setVisible(chat.isIgnored(UserName.of(player.getUserName())));
    row.setBackground(isSelected ? OnlineUi.primaryContainer() : OnlineUi.surface());
    cell.setBackground(list.getBackground());
    return cell;
  }
}
