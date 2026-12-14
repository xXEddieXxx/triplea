package games.strategy.triplea.ui;

import games.strategy.engine.chat.Chat;
import games.strategy.engine.chat.PlayerChatRenderer;
import games.strategy.engine.lobby.ui.OnlineUi;
import games.strategy.engine.lobby.ui.OnlineUi.Surface;
import games.strategy.engine.lobby.ui.OnlineUi.Tone;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import javax.annotation.Nullable;
import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.ListCellRenderer;
import org.triplea.domain.data.UserName;
import org.triplea.http.client.lobby.web.socket.messages.envelopes.chat.ChatParticipant;

/**
 * A player of the game's chat as a row of the lobby's Online list: the first letter of the name on
 * a disc, the name with the flags of the nations played below it and the status beside them (a
 * player without flags: the status, else the nations, else "Observer"), and pills for a moderator
 * and for a player the local player ignores. Texts of players are never read as HTML.
 */
final class GameChatPlayerRenderer implements ListCellRenderer<ChatParticipant> {
  private static final int AVATAR_SIZE = 28;

  private final Chat chat;
  private final PlayerChatRenderer nations;
  private final JLabel avatar = new JLabel();
  private final JLabel name = OnlineUi.newText("");
  private final JLabel detail = OnlineUi.newQuietText("");
  private final JLabel moderator = OnlineUi.newPill("Moderator", Tone.STRONG);
  private final JLabel ignored = OnlineUi.newPill("Ignored", Tone.QUIET);
  private final Surface row = new Surface(new BorderLayout(10, 0), OnlineUi.surface(), 14);
  private final JPanel cell = new JPanel(new BorderLayout());

  /**
   * @param nations Who plays which nations, with their flags.
   */
  GameChatPlayerRenderer(final Chat chat, final PlayerChatRenderer nations) {
    this.chat = chat;
    this.nations = nations;
    final JPanel texts = new JPanel(new GridLayout(0, 1, 0, 1));
    texts.setOpaque(false);
    texts.add(name);
    texts.add(detail);
    final JPanel marks = new JPanel(new FlowLayout(FlowLayout.TRAILING, 4, 0));
    marks.setOpaque(false);
    marks.add(ignored);
    marks.add(moderator);
    row.setBorder(BorderFactory.createEmptyBorder(5, 8, 5, 8));
    row.add(avatar, BorderLayout.WEST);
    row.add(texts, BorderLayout.CENTER);
    row.add(OnlineUi.centeredVertically(marks), BorderLayout.EAST);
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
    final String userName = player.getUserName();
    avatar.setIcon(OnlineUi.newLetterAvatar(userName, AVATAR_SIZE));
    name.setText(userName);
    final Set<String> played = nations.nationsOf(userName);
    final String nationNames = played.stream().sorted().collect(Collectors.joining(", "));
    final Optional<Icon> flags = nations.flagsOf(userName);
    // the flags say the nations, the words only where there are none
    final boolean flagsSayIt =
        flags.isPresent() && (player.getStatus() == null || player.getStatus().isBlank());
    detail.setIcon(flags.orElse(null));
    detail.setText(flagsSayIt ? "" : detailOf(player.getStatus(), nationNames));
    moderator.setVisible(player.isModerator());
    ignored.setVisible(chat.isIgnored(UserName.of(userName)));
    cell.setToolTipText(played.isEmpty() ? null : userName + " plays " + nationNames);
    row.setBackground(isSelected ? OnlineUi.primaryContainer() : OnlineUi.surface());
    cell.setBackground(list.getBackground());
    return cell;
  }

  /** The line below the name: the player's status, else the nations played, else "Observer". */
  static String detailOf(final @Nullable String status, final String nationNames) {
    if (status != null && !status.isBlank()) {
      return status;
    }
    return nationNames.isEmpty() ? "Observer" : nationNames;
  }
}
