package games.strategy.engine.lobby.crossplay;

import com.google.common.annotations.VisibleForTesting;
import games.strategy.engine.lobby.crossplay.CrossplayClient.LeaderboardEntry;
import games.strategy.engine.lobby.crossplay.CrossplayProfiles.Requests;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.Serial;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import lombok.AccessLevel;
import lombok.Getter;
import org.triplea.swing.SwingComponents;

/**
 * "Top players", as the TripleA Mobile app shows them: the highest ratings with rank, picture,
 * name, rating and the number of rated games. A click on a player, or Enter, opens the profile.
 */
final class CrossplayLeaderboard extends JPanel {
  @Serial private static final long serialVersionUID = -2893417750631158426L;

  /** The rated games a player needs to be on the list. */
  private static final int MIN_GAMES = 5;

  private static final int AVATAR_SIZE = 36;

  private final transient Consumer<String> openProfile;
  private final DefaultListModel<LeaderboardEntry> entries = new DefaultListModel<>();

  @Getter(onMethod_ = @VisibleForTesting, value = AccessLevel.PACKAGE)
  private final JList<LeaderboardEntry> rows = new JList<>(entries);

  /**
   * @param openProfile Opens the profile of a username.
   */
  CrossplayLeaderboard(final CrossplaySession session, final Consumer<String> openProfile) {
    super(new BorderLayout());
    this.openProfile = openProfile;
    rows.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    rows.setCellRenderer(new Row());
    rows.addMouseListener(
        new MouseAdapter() {
          @Override
          public void mouseClicked(final MouseEvent click) {
            final int row = rows.locationToIndex(click.getPoint());
            // below the last player is no player
            if (row >= 0 && rows.getCellBounds(row, row).contains(click.getPoint())) {
              openProfile.accept(entries.get(row).username());
            }
          }
        });
    rows.registerKeyboardAction(
        e -> openSelected(), KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), JComponent.WHEN_FOCUSED);

    final Requests requests = new Requests();
    requests.message().setBorder(BorderFactory.createEmptyBorder(8, 20, 8, 20));
    add(requests.message(), BorderLayout.NORTH);
    add(SwingComponents.newJScrollPane(rows), BorderLayout.CENTER);
    requests.ask(
        () -> session.call(CrossplayClient::leaderboard).entries(),
        loaded -> {
          loaded.forEach(entries::addElement);
          if (loaded.isEmpty()) {
            requests.say("No one yet: " + MIN_GAMES + " rated games put a player on this list");
          }
        });
  }

  @VisibleForTesting
  void openSelected() {
    Optional.ofNullable(rows.getSelectedValue())
        .map(LeaderboardEntry::username)
        .ifPresent(openProfile);
  }

  /** A player of the list: the rank, the picture with the name, the rating and the games. */
  private static final class Row implements ListCellRenderer<LeaderboardEntry> {
    private final JPanel row = new JPanel(new BorderLayout(12, 0));
    private final JLabel rank = new JLabel();
    private final JLabel player = new JLabel();
    private final JLabel rating = new JLabel();

    Row() {
      // a player's name: never read as HTML
      player.putClientProperty("html.disable", Boolean.TRUE);
      player.setIconTextGap(12);
      rank.setPreferredSize(new Dimension(28, AVATAR_SIZE));
      row.setBorder(BorderFactory.createEmptyBorder(6, 20, 6, 20));
      row.add(rank, BorderLayout.WEST);
      row.add(player, BorderLayout.CENTER);
      row.add(rating, BorderLayout.EAST);
    }

    @Override
    public Component getListCellRendererComponent(
        final JList<? extends LeaderboardEntry> list,
        final LeaderboardEntry entry,
        final int index,
        final boolean selected,
        final boolean focused) {
      rank.setText(String.valueOf(index + 1));
      player.setIcon(CrossplayIcons.avatar(entry.username(), entry.icon(), AVATAR_SIZE));
      player.setText(entry.username());
      rating.setText(entry.rating() + "  ·  " + entry.ratedGames() + " rated games");
      row.setBackground(selected ? list.getSelectionBackground() : list.getBackground());
      final Color text = selected ? list.getSelectionForeground() : list.getForeground();
      List.of(rank, player, rating).forEach(label -> label.setForeground(text));
      return row;
    }
  }
}
