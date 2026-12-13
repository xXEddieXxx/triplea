package games.strategy.engine.lobby.client.ui;

import com.google.common.annotations.VisibleForTesting;
import games.strategy.engine.framework.GameProcess;
import games.strategy.engine.framework.GameRunner;
import games.strategy.engine.framework.startup.ui.ServerOptions;
import games.strategy.engine.lobby.client.login.LoginResult;
import games.strategy.engine.lobby.client.ui.LobbyGameTableModel.Column;
import games.strategy.engine.lobby.client.ui.action.ShowPlayersAction;
import games.strategy.triplea.settings.ClientSetting;
import java.awt.BorderLayout;
import java.awt.event.MouseEvent;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import javax.swing.JFrame;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.SwingUtilities;
import org.triplea.lobby.common.GameDescription;
import org.triplea.swing.MouseListenerBuilder;
import org.triplea.swing.SwingAction;

/**
 * The games of the lobby as a {@link CardList}: the games waiting for players under "Open games",
 * the others under "Running", each with the picture of its map if it is installed, the status, the
 * host, the round, the comments and the players; a search and filters above. A double click joins a
 * game; a right click offers more, for moderators also boot and shutdown.
 */
class LobbyGamePanel extends JPanel {
  private static final long serialVersionUID = -2576314388949606337L;

  private static final List<String> SECTIONS = List.of("Open games", "Running");

  private final JFrame parent;
  private final LobbyGameTableModel gameTableModel;
  private final LobbyGameListingModel gameListingModel;
  private final LoginResult loginResult;
  private final CardList gameList;

  LobbyGamePanel(
      final JFrame parent,
      final LoginResult loginResult,
      final LobbyGameTableModel lobbyGameTableModel,
      final LobbyGameListingModel gameListingModel) {
    this(
        parent, loginResult, lobbyGameTableModel, gameListingModel, CardList::installedMapPictures);
  }

  /**
   * @param mapPictures The pictures of the installed maps, see {@link CardList#newWithPictures}.
   */
  @VisibleForTesting
  LobbyGamePanel(
      final JFrame parent,
      final LoginResult loginResult,
      final LobbyGameTableModel lobbyGameTableModel,
      final LobbyGameListingModel gameListingModel,
      final Supplier<Map<String, String>> mapPictures) {
    super(new BorderLayout());
    this.parent = parent;
    this.loginResult = loginResult;
    this.gameTableModel = lobbyGameTableModel;
    this.gameListingModel = gameListingModel;

    gameList =
        CardList.newWithPictures(
            SECTIONS,
            "<html><center>No games right now.<br>Host one, players in the lobby can join it."
                + "</center></html>",
            mapPictures);
    gameList
        .getList()
        .addMouseListener(
            new MouseListenerBuilder()
                .mouseClicked(this::mouseClicked)
                .mousePressed(this::mousePressed)
                .mouseReleased(this::showMenuOnRightClick)
                .build());
    add(gameList, BorderLayout.CENTER);
    gamesChanged();
    lobbyGameTableModel.addTableModelListener(e -> gamesChanged());
  }

  /** The games change often; the selected one stays selected wherever it moved. */
  @VisibleForTesting
  void gamesChanged() {
    gameList.setCards(cards());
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
        .section(isOpen(status) ? 0 : 1)
        .status(status)
        .highlighted(isOpen(status))
        .passworded("*".equals(text(row, Column.P)))
        // a bot's comment only says that it is one
        .tags(bot ? List.of("Bot") : List.of())
        .comments(bot ? "" : comments)
        .details(
            "Hosted by "
                + host
                + ("-".equals(round) ? "" : "  ·  Round " + round)
                // moderators see when a game started, the table model has that column only for them
                + (loginResult.isModerator() ? "  ·  Started " + text(row, Column.Started) : ""))
        .side(players + ("1".equals(players) ? " player" : " players"))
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

  @VisibleForTesting
  CardList getGameList() {
    return gameList;
  }

  /** Calls the listener with whether a game is selected, whenever that changes. */
  void addSelectionListener(final Consumer<Boolean> gameSelected) {
    gameList.addSelectionListener(selected -> gameSelected.accept(selected.isPresent()));
  }

  private void mouseClicked(final MouseEvent mouseEvent) {
    // not on a heading or below the games, whatever is selected
    if (mouseEvent.getClickCount() == 2 && gameList.cardAt(mouseEvent.getPoint()).isPresent()) {
      joinGame();
    }
    showMenuOnRightClick(mouseEvent);
  }

  private void mousePressed(final MouseEvent mouseEvent) {
    // right clicks do not select a game by default, so select the game at the mouse; a click on a
    // heading or below the games selects none, so that a double click there joins no game
    final JList<LobbyCard> list = gameList.getList();
    gameList
        .cardAt(mouseEvent.getPoint())
        .ifPresentOrElse(card -> list.setSelectedValue(card, false), list::clearSelection);
    showMenuOnRightClick(mouseEvent);
  }

  private void showMenuOnRightClick(final MouseEvent mouseEvent) {
    if (!mouseEvent.isPopupTrigger() || !SwingUtilities.isRightMouseButton(mouseEvent)) {
      return;
    }
    if (gameList.getSelected().isEmpty()) {
      return;
    }

    final JPopupMenu menu = new JPopupMenu();
    List.of(
            SwingAction.of("Join Game", this::joinGame),
            SwingAction.of("Host Game", this::hostGame),
            ShowPlayersAction.builder()
                .parentWindow(parent)
                .gameIdSelection(
                    () -> gameTableModel.getGameListingForRow(selectedRow().orElseThrow()))
                .playerToLobbyConnection(gameListingModel.getConnection())
                .build()
                .buildSwingAction())
        .forEach(menu::add);

    if (loginResult.isModerator()) {
      menu.addSeparator();
      List.of(
              SwingAction.of("Boot Game", e -> bootGame()),
              SwingAction.of("Shutdown", e -> shutdownGame()))
          .forEach(menu::add);
    }
    menu.show(gameList.getList(), mouseEvent.getX(), mouseEvent.getY());
  }

  /** The row of the selected game in the table model; none while no game is selected. */
  private OptionalInt selectedRow() {
    final Optional<String> selected = selectedGameId();
    return IntStream.range(0, gameTableModel.getRowCount())
        .filter(row -> selected.equals(Optional.of(gameTableModel.getGameIdForRow(row))))
        .findFirst();
  }

  private Optional<String> selectedGameId() {
    return gameList.getSelected().map(LobbyCard::id);
  }

  /** Joins the selected game, in a game window of its own; the lobby stays open. */
  void joinGame() {
    selectedRow().ifPresent(this::joinGameOfRow);
  }

  private void joinGameOfRow(final int row) {
    final var description = gameTableModel.get(row);
    if (description.getStatus() == GameDescription.GameStatus.LAUNCHING) {
      // GameProcess.joinGame silently no-ops on a launching game; tell the user why so they
      // don't re-click into a dead action believing the click missed.
      JOptionPane.showMessageDialog(
          JOptionPane.getFrameForComponent(this),
          "This game is still starting up. Try joining again in a moment.",
          "Game Starting",
          JOptionPane.INFORMATION_MESSAGE);
      return;
    }
    GameProcess.joinGame(description, loginResult.getUsername());
  }

  /** Hosts a game, in a game window of its own; the lobby stays open. */
  void hostGame() {
    final ServerOptions options =
        new ServerOptions(
            JOptionPane.getFrameForComponent(this), loginResult.getUsername(), 3300, true);
    options.setLocationRelativeTo(JOptionPane.getFrameForComponent(this));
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

  private void bootGame() {
    // read before asking: the game can leave the lobby while the question is open
    final Optional<String> gameId = selectedGameId();
    if (gameId.isEmpty()) {
      return;
    }
    final int result =
        JOptionPane.showConfirmDialog(
            null,
            "Remove the selected game's listing? The game keeps running, and its host re-lists it"
                + " within seconds if still online.",
            "Remove Game From Lobby",
            JOptionPane.OK_CANCEL_OPTION);
    if (result != JOptionPane.OK_OPTION) {
      return;
    }
    gameListingModel.bootGame(gameId.get());
    JOptionPane.showMessageDialog(null, "The selected game's listing has been removed.");
  }

  private void shutdownGame() {
    // read before asking: the game can leave the lobby while the question is open
    final Optional<String> gameId = selectedGameId();
    if (gameId.isEmpty()) {
      return;
    }
    final int result =
        JOptionPane.showConfirmDialog(
            null,
            "Shut down the selected game? It will close for all players in it.",
            "Shut Down Game",
            JOptionPane.OK_CANCEL_OPTION);
    if (result != JOptionPane.OK_OPTION) {
      return;
    }
    gameListingModel.sendShutdownRequest(gameId.get());
    JOptionPane.showMessageDialog(parent, "The selected game will shut down shortly.");
  }
}
