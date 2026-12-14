package games.strategy.engine.lobby.client.ui;

import com.google.common.annotations.VisibleForTesting;
import games.strategy.engine.framework.GameProcess;
import games.strategy.engine.framework.GameRunner;
import games.strategy.engine.framework.lookandfeel.LookAndFeel;
import games.strategy.engine.framework.map.download.MapPreviews;
import games.strategy.engine.framework.map.download.MapPreviews.Size;
import games.strategy.engine.framework.startup.ui.ServerOptions;
import games.strategy.engine.lobby.client.login.LoginResult;
import games.strategy.engine.lobby.client.ui.LobbyGameTableModel.Column;
import games.strategy.engine.lobby.client.ui.action.ShowPlayersAction;
import games.strategy.engine.lobby.ui.GameBoard;
import games.strategy.engine.lobby.ui.GameBoard.Entry;
import games.strategy.engine.lobby.ui.OnlineUi;
import games.strategy.engine.lobby.ui.OnlineUi.Glyph;
import games.strategy.triplea.settings.ClientSetting;
import java.awt.BorderLayout;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import javax.annotation.Nullable;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JToggleButton;
import javax.swing.SwingUtilities;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;
import lombok.extern.slf4j.Slf4j;
import org.triplea.lobby.common.GameDescription;
import org.triplea.swing.SwingAction;

/**
 * The games of the lobby on the board of the {@link LobbyPanel}, one page from top to bottom: the
 * games the player hosts, the games waiting for players as a table (picture, name, players, round,
 * host, Join), then the running ones as rows (Watch). The lobby does not say which games the player
 * joined. A double click joins a game too; a right click offers more, for moderators also boot and
 * shutdown. The search of the screen's bar filters all of them.
 */
@Slf4j
final class LobbyGamePanel {
  private static final List<String> COLUMNS = List.of("Game", "Players", "Round", "Host");
  private static final int OPEN = 0;

  /** The parts of the board, top to bottom. */
  enum Section {
    /** The games the player hosts, also while they wait for players. */
    HOSTED,
    /** The games waiting for players. */
    OPEN,
    /** The running games, to watch. */
    RUNNING
  }

  private final JFrame parent;
  private final LobbyGameTableModel gameTableModel;
  private final LobbyGameListingModel gameListingModel;
  private final LoginResult loginResult;
  private final MapPreviews previews = new MapPreviews(Size.ROW);
  private final OnlineUi.Column board = new OnlineUi.Column(GameBoard.MAX_WIDTH);
  private final JToggleButton hidePassworded = new JToggleButton("Hide password games");
  private Map<String, String> pictureUrls = Map.of();
  private String search = "";

  /** The games shown last; the board is built again only when they change. */
  private @Nullable List<LobbyCard> shown;

  LobbyGamePanel(
      final JFrame parent,
      final LoginResult loginResult,
      final LobbyGameTableModel lobbyGameTableModel,
      final LobbyGameListingModel gameListingModel) {
    this(
        parent,
        loginResult,
        lobbyGameTableModel,
        gameListingModel,
        GameBoard::installedMapPictures);
  }

  /**
   * @param mapPictures The pictures of the installed maps, see {@link
   *     GameBoard#installedMapPictures}; read once in the background.
   */
  @VisibleForTesting
  LobbyGamePanel(
      final JFrame parent,
      final LoginResult loginResult,
      final LobbyGameTableModel lobbyGameTableModel,
      final LobbyGameListingModel gameListingModel,
      final Supplier<Map<String, String>> mapPictures) {
    this.parent = parent;
    this.loginResult = loginResult;
    this.gameTableModel = lobbyGameTableModel;
    this.gameListingModel = gameListingModel;
    hidePassworded.putClientProperty("JButton.buttonType", "roundRect");
    LookAndFeel.setSmallStyle(hidePassworded);
    hidePassworded.setFocusPainted(false);
    hidePassworded.addActionListener(e -> rebuild());
    gamesChanged();
    lobbyGameTableModel.addTableModelListener(e -> gamesChanged());
    CompletableFuture.supplyAsync(mapPictures)
        .whenComplete(
            (urls, error) -> {
              if (error == null) {
                SwingUtilities.invokeLater(
                    () -> {
                      pictureUrls = urls;
                      rebuild();
                    });
              } else {
                log.info("The installed maps could not be read, the games show no pictures", error);
              }
            });
  }

  /** The board, to be shown by the screen. */
  JComponent board() {
    return OnlineUi.newScroll(board);
  }

  /** The search of the screen's bar: only the games that match show. */
  void search(final String text) {
    search = text;
    rebuild();
  }

  /** The games change often; the board is built again only when what it shows changed. */
  @VisibleForTesting
  void gamesChanged() {
    final List<LobbyCard> now = cards();
    if (!now.equals(shown)) {
      shown = now;
      rebuild();
    }
  }

  /** The games as cards, by host, so that a game keeps its place when others change. */
  @VisibleForTesting
  List<LobbyCard> cards() {
    return IntStream.range(0, gameTableModel.getRowCount())
        .boxed()
        .sorted(Comparator.comparing(row -> text(row, Column.Host).toLowerCase(Locale.ROOT)))
        .map(this::toCard)
        .toList();
  }

  private LobbyCard toCard(final int row) {
    final String host = text(row, Column.Host);
    final String status = text(row, Column.Status);
    final String round = text(row, Column.Round);
    final String players = text(row, Column.Players);
    final String comments = text(row, Column.Comments);
    // like GameDescription.isBot, from the shown values
    final boolean bot =
        host.startsWith(GameRunner.BOT_GAME_HOST_NAME_PREFIX)
            && GameRunner.BOT_GAME_HOST_COMMENT.equals(comments);
    return LobbyCard.builder()
        .id(gameTableModel.getGameIdForRow(row))
        .title(text(row, Column.Name))
        .section(isOpen(status) ? OPEN : 1)
        .status(status)
        .highlighted(isOpen(status))
        .passworded("*".equals(text(row, Column.P)))
        // a bot's comment only says that it is one
        .tags(bot ? List.of("Bot") : List.of())
        .host(host)
        .round("-".equals(round) ? "" : round)
        .comments(bot ? "" : comments)
        // moderators see when a game started, the table model has that column only for them
        .details(loginResult.isModerator() ? "Started " + text(row, Column.Started) : "")
        .side(players + ("1".equals(players) ? " player" : " players"))
        // both join the game; a running one is joined to watch it
        .action(isOpen(status) ? "Join" : "Watch")
        .map(text(row, Column.Name))
        .build();
  }

  private String text(final int row, final Column column) {
    final Object value = gameTableModel.getValueAt(row, gameTableModel.getColumnIndex(column));
    return value == null ? "" : String.valueOf(value);
  }

  /** A game waiting for players: its status is "Available" or "Waiting For Players". */
  @VisibleForTesting
  static boolean isOpen(final String status) {
    final String lowerCase = status.toLowerCase(Locale.ROOT);
    return lowerCase.contains("available") || lowerCase.contains("waiting");
  }

  /** Whether the player hosts the game, as far as the lobby tells: by the host's name. */
  private boolean hostedByPlayer(final LobbyCard card) {
    return card.host().equalsIgnoreCase(loginResult.getUsername().getValue());
  }

  /** The games of a section as the board shows them, after the search and the filter. */
  @VisibleForTesting
  List<LobbyCard> shownIn(final Section section) {
    return Optional.ofNullable(shown).orElse(List.of()).stream()
        .filter(card -> card.matches(search))
        .filter(card -> !(hidePassworded.isSelected() && card.passworded()))
        .filter(card -> sectionOf(card) == section)
        .toList();
  }

  private Section sectionOf(final LobbyCard card) {
    if (hostedByPlayer(card)) {
      return Section.HOSTED;
    }
    return card.section() == OPEN ? Section.OPEN : Section.RUNNING;
  }

  /**
   * The board top to bottom: what the player hosts (only while there is any), the open games with
   * their filter, the running games (only while there are any). The open games always show, as the
   * part a player comes to the lobby for.
   */
  private void rebuild() {
    board.removeAll();
    board.addGap(4);
    final List<LobbyCard> mine = shownIn(Section.HOSTED);
    if (!mine.isEmpty()) {
      board.addRow(GameBoard.newAccentHeading("Hosted by you", mine.size()));
      board.addRow(GameBoard.newRows(previews, mine.stream().map(this::entryOf).toList()));
      board.addGap(12);
    }
    addOpenGames();
    final List<LobbyCard> running = shownIn(Section.RUNNING);
    if (!running.isEmpty()) {
      board.addGap(12);
      board.addRow(GameBoard.newHeading("Running", running.size()));
      board.addRow(GameBoard.newRows(previews, running.stream().map(this::entryOf).toList()));
    }
    board.addGap(16);
    board.revalidate();
    board.repaint();
  }

  private void addOpenGames() {
    final List<LobbyCard> cards = shownIn(Section.OPEN);
    final boolean anyPassworded =
        Optional.ofNullable(shown).orElse(List.of()).stream().anyMatch(LobbyCard::passworded);
    hidePassworded.setVisible(hidePassworded.isSelected() || anyPassworded);
    final JPanel top = new JPanel(new BorderLayout());
    top.setOpaque(false);
    top.add(GameBoard.newHeading("Open games", cards.size()), BorderLayout.WEST);
    top.add(OnlineUi.centeredVertically(hidePassworded), BorderLayout.EAST);
    board.addRow(top);
    if (cards.isEmpty()) {
      board.addRow(
          OnlineUi.newEmptyState(
              Glyph.GLOBE,
              search.isBlank() && !hidePassworded.isSelected()
                  ? "No games waiting for players. Host one, players in the lobby can join it."
                  : "No open game matches"));
    } else {
      board.addRow(
          GameBoard.newTable(previews, COLUMNS, cards.stream().map(this::entryOf).toList()));
    }
  }

  private Entry entryOf(final LobbyCard card) {
    final Entry.EntryBuilder entry = Entry.builder();
    // the host plays in the game's window already
    if (!hostedByPlayer(card)) {
      final JButton action = new JButton(card.action());
      action.setToolTipText(
          card.highlighted()
              ? "Joins the game in a window of its own"
              : "Joins the running game to watch it, in a window of its own");
      action.addActionListener(e -> joinGame(card.id()));
      entry.action(action).doubleClick(() -> joinGame(card.id()));
    }
    return entry
        .title(card.title())
        .picture(GameBoard.pictureOf(pictureUrls, card.maps().toArray(String[]::new)))
        .status(
            Stream.of(
                    card.status(), card.comments(), String.join(", ", card.tags()), card.details())
                .filter(text -> !text.isBlank())
                .collect(Collectors.joining("  ·  ")))
        .locked(card.passworded())
        .cell(card.side())
        .cell(card.round().isEmpty() ? "–" : "Round " + card.round())
        .cell(card.host())
        .menu(newMenu(card.id()))
        .build();
  }

  /** The game's menu, filled when it opens: the board is built often, menus are opened rarely. */
  private JPopupMenu newMenu(final String gameId) {
    final JPopupMenu menu = new JPopupMenu();
    menu.addPopupMenuListener(
        new PopupMenuListener() {
          @Override
          public void popupMenuWillBecomeVisible(final PopupMenuEvent e) {
            menu.removeAll();
            fillMenu(menu, gameId);
          }

          @Override
          public void popupMenuWillBecomeInvisible(final PopupMenuEvent e) {
            // filled anew each time
          }

          @Override
          public void popupMenuCanceled(final PopupMenuEvent e) {
            // filled anew each time
          }
        });
    return menu;
  }

  private void fillMenu(final JPopupMenu menu, final String gameId) {
    menu.add(SwingAction.of("Join Game", () -> joinGame(gameId)));
    menu.add(SwingAction.of("Host Game", this::hostGame));
    menu.add(
        ShowPlayersAction.builder()
            .parentWindow(parent)
            .gameIdSelection(() -> gameTableModel.getGameListingForRow(rowOf(gameId).orElseThrow()))
            .playerToLobbyConnection(gameListingModel.getConnection())
            .build()
            .buildSwingAction());
    if (loginResult.isModerator()) {
      menu.addSeparator();
      menu.add(SwingAction.of("Boot Game", e -> bootGame(gameId)));
      menu.add(SwingAction.of("Shutdown", e -> shutdownGame(gameId)));
    }
  }

  /** The row of a game in the table model; none once the game left the lobby. */
  private Optional<Integer> rowOf(final String gameId) {
    return IntStream.range(0, gameTableModel.getRowCount())
        .filter(row -> gameId.equals(gameTableModel.getGameIdForRow(row)))
        .boxed()
        .findFirst();
  }

  /** Joins a game, in a game window of its own; the lobby stays open. */
  private void joinGame(final String gameId) {
    rowOf(gameId).ifPresent(this::joinGameOfRow);
  }

  private void joinGameOfRow(final int row) {
    final var description = gameTableModel.get(row);
    if (description.getStatus() == GameDescription.GameStatus.LAUNCHING) {
      // GameProcess.joinGame silently no-ops on a launching game; tell the user why so they
      // don't re-click into a dead action believing the click missed.
      JOptionPane.showMessageDialog(
          parent,
          "This game is still starting up. Try joining again in a moment.",
          "Game Starting",
          JOptionPane.INFORMATION_MESSAGE);
      return;
    }
    GameProcess.joinGame(description, loginResult.getUsername());
  }

  /** Hosts a game, in a game window of its own; the lobby stays open. */
  void hostGame() {
    final ServerOptions options = new ServerOptions(parent, loginResult.getUsername(), 3300, true);
    options.setLocationRelativeTo(parent);
    options.setNameEditable(false);
    options.setVisible(true);
    if (!options.getOkPressed()) {
      return;
    }
    GameProcess.hostGame(
        options.getPort(),
        options.getName(),
        options.getComments(),
        options.getPassword(),
        ClientSetting.lobbyUri.getValueOrThrow());
  }

  private void bootGame(final String gameId) {
    final int result =
        JOptionPane.showConfirmDialog(
            parent,
            "Remove the selected game's listing? The game keeps running, and its host re-lists it"
                + " within seconds if still online.",
            "Remove Game From Lobby",
            JOptionPane.OK_CANCEL_OPTION);
    if (result != JOptionPane.OK_OPTION) {
      return;
    }
    gameListingModel.bootGame(gameId);
    JOptionPane.showMessageDialog(parent, "The selected game's listing has been removed.");
  }

  private void shutdownGame(final String gameId) {
    final int result =
        JOptionPane.showConfirmDialog(
            parent,
            "Shut down the selected game? It will close for all players in it.",
            "Shut Down Game",
            JOptionPane.OK_CANCEL_OPTION);
    if (result != JOptionPane.OK_OPTION) {
      return;
    }
    gameListingModel.sendShutdownRequest(gameId);
    JOptionPane.showMessageDialog(parent, "The selected game will shut down shortly.");
  }
}
