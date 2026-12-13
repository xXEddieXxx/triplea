package games.strategy.engine.lobby.crossplay;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.base.Suppliers;
import games.strategy.engine.framework.lookandfeel.LookAndFeel;
import games.strategy.engine.lobby.client.ui.CardList;
import games.strategy.engine.lobby.client.ui.LobbyCard;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Friend;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Game;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.io.Serial;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import lombok.AccessLevel;
import lombok.Getter;
import org.triplea.swing.JLabelBuilder;

/**
 * What a signed-in player sees of the TripleA Mobile server, laid out as the mobile app's Online
 * screen: the tabs Games (the player's own, those waiting for the player first), Lobby (open, full
 * and running games) and Friends, each a {@link CardList} with search and filters; beside them the
 * selected game with its nations and who plays them.
 */
final class CrossplayBrowser extends JPanel {
  @Serial private static final long serialVersionUID = 7318824419020446153L;

  private static final int SIDE_COLUMN_WIDTH = 360;
  private static final int GAMES_TAB = 0;
  private static final int LOBBY_TAB = 1;
  private static final int FRIENDS_TAB = 2;

  @Getter(onMethod_ = @VisibleForTesting, value = AccessLevel.PACKAGE)
  private final JTabbedPane tabs = new JTabbedPane();

  private final CardList games;
  private final CardList lobby;
  private final CardList friends =
      CardList.newPlain(CrossplayCards.FRIENDS_SECTIONS, "No friends yet.");

  @Getter(onMethod_ = @VisibleForTesting, value = AccessLevel.PACKAGE)
  private final CardList seats =
      CardList.newPlain(CrossplayCards.SEATS_SECTIONS, "Select a game to see who plays it.");

  private final JLabel gameTitle = new JLabelBuilder().bold().adjustFontSize(2).build();
  private final JLabel gameSummary = new JLabel();
  private transient Map<String, Game> gamesById = Map.of();
  private String player = "";

  /** The lists of the server, as it sent them. */
  record Lists(List<Game> games, List<Game> lobby, List<Friend> friends) {
    static final Lists EMPTY = new Lists(List.of(), List.of(), List.of());
  }

  /**
   * @param mapPictures The pictures of the installed maps, see {@link CardList#newWithPictures}.
   */
  CrossplayBrowser(final Supplier<Map<String, String>> mapPictures) {
    super(new BorderLayout(16, 0));
    // both lists show the same pictures: the installed maps are read once
    final Supplier<Map<String, String>> pictures = Suppliers.memoize(mapPictures::get);
    games =
        CardList.newWithPictures(
            CrossplayCards.GAMES_SECTIONS,
            "No games yet. The games you have a seat in show here.",
            pictures);
    lobby =
        CardList.newWithPictures(CrossplayCards.LOBBY_SECTIONS, "No games right now.", pictures);
    Stream.of(games, lobby, friends)
        .forEach(list -> list.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0)));
    tabs.addTab("Games", games);
    tabs.addTab("Lobby", lobby);
    tabs.addTab("Friends", friends);
    tabs.addChangeListener(e -> showSelectedGame());
    games.addSelectionListener(selected -> showSelectedGame());
    lobby.addSelectionListener(selected -> showSelectedGame());
    add(tabs, BorderLayout.CENTER);
    add(newGameDetails(), BorderLayout.EAST);
  }

  private JComponent newGameDetails() {
    // names of games are the players' own words: never read as HTML
    gameTitle.putClientProperty("html.disable", Boolean.TRUE);
    gameSummary.putClientProperty("html.disable", Boolean.TRUE);
    gameSummary.setForeground(LookAndFeel.getSecondaryTextColor());
    final JPanel heading = new JPanel(new GridLayout(0, 1, 0, 4));
    heading.add(LookAndFeel.newSectionLabel("Selected game"));
    heading.add(gameTitle);
    heading.add(gameSummary);
    final JLabel note =
        new JLabel(
            "<html>Playing from the desktop is not possible yet: take your seat and play your"
                + " turns in the TripleA Mobile app.</html>");
    note.setForeground(LookAndFeel.getSecondaryTextColor());

    final JPanel details = new JPanel(new BorderLayout(0, 10));
    details.setPreferredSize(new Dimension(SIDE_COLUMN_WIDTH, 0));
    details.add(heading, BorderLayout.NORTH);
    details.add(seats, BorderLayout.CENTER);
    details.add(note, BorderLayout.SOUTH);
    return details;
  }

  /** Shows the lists as the server sent them last; the selected entries stay selected. */
  void show(final Lists lists, final String signedInPlayer) {
    player = signedInPlayer;
    gamesById =
        Stream.concat(lists.lobby().stream(), lists.games().stream())
            .collect(Collectors.toMap(Game::id, Function.identity(), (first, second) -> second));
    final List<LobbyCard> gameCards = CrossplayCards.gameCards(lists.games(), player);
    games.setCards(gameCards);
    lobby.setCards(CrossplayCards.lobbyCards(lists.lobby()));
    friends.setCards(CrossplayCards.friendCards(lists.friends(), Instant.now()));
    // as the mobile app counts on its tabs: the games waiting for the player, the new requests
    tabs.setTitleAt(
        GAMES_TAB,
        withCount("Games", gameCards.stream().filter(card -> card.section() == 0).count()));
    tabs.setTitleAt(
        FRIENDS_TAB,
        withCount(
            "Friends",
            lists.friends().stream().filter(friend -> "incoming".equals(friend.status())).count()));
    // the selected game can have changed where its card did not, eg its nations
    showSelectedGame();
  }

  private static String withCount(final String title, final long count) {
    return count == 0 ? title : title + "  ·  " + count;
  }

  private void showSelectedGame() {
    final Optional<Game> game =
        switch (tabs.getSelectedIndex()) {
          case GAMES_TAB -> selectedGame(games);
          case LOBBY_TAB -> selectedGame(lobby);
          default -> Optional.empty();
        };
    gameTitle.setText(game.map(CrossplayCards::title).orElse(" "));
    gameSummary.setText(game.map(CrossplayCards::summary).orElse(" "));
    seats.setCards(
        game.map(selected -> CrossplayCards.seatCards(selected, player)).orElse(List.of()));
  }

  private Optional<Game> selectedGame(final CardList list) {
    return list.getSelected().map(LobbyCard::id).map(gamesById::get);
  }
}
