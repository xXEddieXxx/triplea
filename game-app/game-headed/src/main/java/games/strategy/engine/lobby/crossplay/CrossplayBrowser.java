package games.strategy.engine.lobby.crossplay;

import com.google.common.annotations.VisibleForTesting;
import games.strategy.engine.framework.lookandfeel.LookAndFeel;
import games.strategy.engine.framework.map.download.MapPreviews;
import games.strategy.engine.framework.map.download.MapPreviews.Size;
import games.strategy.engine.lobby.crossplay.CrossplayCards.GamesSection;
import games.strategy.engine.lobby.crossplay.CrossplayCards.LobbySection;
import games.strategy.engine.lobby.crossplay.CrossplayClient.ActivePlayer;
import games.strategy.engine.lobby.crossplay.CrossplayClient.ActivePlayers;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Friend;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Game;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Report;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Seat;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Username;
import games.strategy.engine.lobby.ui.ChatTabs;
import games.strategy.engine.lobby.ui.GameBoard;
import games.strategy.engine.lobby.ui.GameBoard.Entry;
import games.strategy.engine.lobby.ui.OnlineUi;
import games.strategy.engine.lobby.ui.OnlineUi.Column;
import games.strategy.engine.lobby.ui.OnlineUi.Glyph;
import games.strategy.engine.lobby.ui.OnlineUi.Surface;
import games.strategy.engine.lobby.ui.OnlineUi.Tone;
import games.strategy.engine.lobby.ui.WarRoom;
import games.strategy.engine.lobby.ui.WarRoom.Area;
import games.strategy.engine.lobby.ui.WarRoom.AreaSwitch;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.KeyboardFocusManager;
import java.awt.event.KeyEvent;
import java.io.Serial;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.annotation.Nullable;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.text.JTextComponent;
import lombok.extern.slf4j.Slf4j;
import org.triplea.swing.SwingAction;

/**
 * What a signed-in player sees and does on the TripleA Mobile server, laid out as a {@link
 * WarRoom}: the chats on the left (the lobby's, the open game's and the private ones as tabs), the
 * board in the middle, the friends on the right. The board has two areas, switched in the bar:
 * Games, the player's own (the games where it is the player's move as tiles, then invitations,
 * waiting, setting up, and finished and the archive folded), and Lobby, the games to join or watch
 * as tables. A game opens as a page in the middle ({@link CrossplayGamePanel}), a profile, the top
 * players and the account as pages too; the arrow goes back. The right column has the friend
 * requests, the friends online and offline, the blocked players and who was active in the last
 * hour, as the server tells them.
 *
 * <p>The bar of the screen gets the switch and the search ({@link #newBarMiddle}), Join by code,
 * New game and the player's picture and name with the menu of profile, top players, account and Log
 * out ({@link #newAccountActions}).
 */
@Slf4j
final class CrossplayBrowser extends JPanel {
  @Serial private static final long serialVersionUID = 7318824419020446153L;

  /** The lobby's chat, open to everyone signed in. */
  @VisibleForTesting static final String LOBBY_CHANNEL = "lobby";

  private static final String AREAS_PAGE = "areas";
  private static final String GAME_PAGE = "game";
  private static final String PLAYER_PAGE = "player ";
  private static final String BACK_KEY = "back";
  private static final int AVATAR_SIZE = 32;
  private static final int OWN_AVATAR_SIZE = 28;
  private static final int COMPACT_AVATAR_SIZE = 36;
  private static final List<String> LOBBY_COLUMNS =
      List.of("Game", "Seats", "Pace", "Rated", "Host");

  /** A game open on TripleA's board, with the chat across the bottom of its window. */
  private record Board(CrossplayTable table, CrossplayChat chat) {}

  private final transient CrossplaySession session;
  private final transient CrossplaySocket socket;
  private final transient Runnable refresh;
  private final transient Runnable signedOut;
  private final transient CrossplayMemory memory;
  // the open boards by game, on the event thread
  private final transient Map<String, Board> playing = new HashMap<>();
  private final transient CrossplayPlayerIcons icons;
  private final transient CrossplayProfiles profiles;
  private final transient MapPreviews tilePreviews = new MapPreviews(Size.TILE);
  private final transient MapPreviews rowPreviews = new MapPreviews(Size.ROW);
  private final CrossplayGamePanel gamePanel;
  private final ChatTabs chats = new ChatTabs();
  private final CrossplayChat lobbyChat;
  private final CrossplayChat gameChat;

  /** The private chats with friends that have a tab, by the friend's name. */
  private final Map<String, CrossplayChat> privateChats = new HashMap<>();

  private final AreaSwitch areas = new AreaSwitch(this::showArea);
  private final JTextField search =
      WarRoom.newSearch("Find a game, map or player", this::rebuildBoards);

  /** The pages about players that are open, the newest first; the arrow goes back one. */
  private final Deque<JComponent> playerPages = new ArrayDeque<>();

  /** The page below the pages about players: the areas or a game. */
  private String shownPage = AREAS_PAGE;

  private final JComponent gamePage;
  private final CardLayout pages = new CardLayout();
  private final JPanel content = new JPanel(pages);
  private final CardLayout areaPages = new CardLayout();
  private final JPanel areaPanel = new JPanel(areaPages);
  private final Column games = new Column(GameBoard.MAX_WIDTH);
  private final Column lobby = new Column(GameBoard.MAX_WIDTH);
  private final Column people = new Column();
  private final JPanel compactPeople = new JPanel();
  private final JCheckBoxMenuItem showOpen = new JCheckBoxMenuItem("Open", true);
  private final JCheckBoxMenuItem showFull = new JCheckBoxMenuItem("Full", true);
  private final JCheckBoxMenuItem showRunning = new JCheckBoxMenuItem("Running", true);
  private final JCheckBoxMenuItem hidePassworded =
      new JCheckBoxMenuItem("Hide password games", false);
  private final JButton filters = new JButton("Filters", OnlineUi.newIcon(Glyph.TUNE, 18));
  private @Nullable JButton accountButton;
  private transient Lists lists = Lists.EMPTY;
  private transient Map<String, String> pictureUrls = Map.of();

  /** What the server said about the last request about a friend, eg a name that does not exist. */
  private String friendMessage = "";

  private boolean showFinished;
  private boolean showArchive;

  /** The archived games, see {@link CrossplayMemory#archive}. */
  private transient Map<String, Long> archive;

  /** The game whose page is open; none on the areas. */
  private @Nullable String openGameId;

  /** The lists of the server, as it sent them. */
  record Lists(
      List<Game> games,
      List<Game> lobby,
      List<Friend> friends,
      ActivePlayers players,
      List<String> blocked) {
    static final Lists EMPTY =
        new Lists(List.of(), List.of(), List.of(), new ActivePlayers(0, List.of()), List.of());
  }

  /**
   * @param mapPictures The preview pictures of the installed maps by their normalized names, see
   *     {@link GameBoard#installedMapPictures}; read once in the background.
   * @param refresh Reads the lists again, soon; they come back through {@link #show}.
   * @param signedOut Runs on the event thread when the sign-in ends by the player's own doing: Log
   *     out, or the account was deleted.
   * @param viewSave Opens a save file on the game's board to look at.
   */
  CrossplayBrowser(
      final CrossplaySession session,
      final CrossplaySocket socket,
      final Supplier<Map<String, String>> mapPictures,
      final CrossplayMemory memory,
      final Runnable refresh,
      final Runnable signedOut,
      final Consumer<Path> viewSave) {
    super(new BorderLayout());
    this.session = session;
    this.socket = socket;
    this.refresh = refresh;
    this.signedOut = signedOut;
    this.memory = memory;
    archive = memory.archive(session.getUsername());
    icons = new CrossplayPlayerIcons(session, this::iconsChanged);
    profiles =
        new CrossplayProfiles(
            this::showPlayerPage,
            session,
            icons,
            refresh,
            signedOut,
            this::report,
            game -> GameBoard.pictureOf(pictureUrls, game.mapName(), game.gameName()));
    lobbyChat = CrossplayChat.newTab(session, socket, icons, profiles::showProfile, chats, "Lobby");
    gameChat = CrossplayChat.newTab(session, socket, icons, profiles::showProfile, chats, "Game");
    gamePanel =
        new CrossplayGamePanel(
            session,
            icons,
            gameChat,
            refresh,
            profiles::showProfile,
            this::showAreas,
            this::pictureUrl,
            viewSave,
            this::play);

    areaPanel.add(OnlineUi.newScroll(games), Area.GAMES.name());
    areaPanel.add(newLobbyArea(), Area.LOBBY.name());
    content.add(areaPanel, AREAS_PAGE);
    gamePage = newSubPage(OnlineUi.newTitle("Online game"), gamePanel, this::showAreas);
    content.add(gamePage, GAME_PAGE);
    compactPeople.setLayout(new BoxLayout(compactPeople, BoxLayout.Y_AXIS));
    add(
        new WarRoom(chats, content, OnlineUi.newScroll(people), OnlineUi.newScroll(compactPeople)),
        BorderLayout.CENTER);
    lobbyChat.open(LOBBY_CHANNEL);
    rebuild();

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

  /** The Lobby area: the filters at the top right, the games to join or watch as tables. */
  private JComponent newLobbyArea() {
    final JPopupMenu filterMenu = new JPopupMenu();
    Stream.of(showOpen, showFull, showRunning, hidePassworded)
        .forEach(
            item -> {
              item.addActionListener(e -> rebuildLobby());
              filterMenu.add(item);
            });
    LookAndFeel.setBorderlessButtonStyle(filters);
    filters.addActionListener(e -> filterMenu.show(filters, 0, filters.getHeight()));
    return OnlineUi.newScroll(lobby);
  }

  /**
   * A page in place of the areas: an arrow back and a title above the content.
   *
   * @param back What the arrow and Escape do.
   */
  private static JComponent newSubPage(
      final JComponent title, final JComponent body, final Runnable back) {
    final JPanel header = new JPanel(new BorderLayout(8, 0));
    header.setBorder(BorderFactory.createEmptyBorder(8, 0, 4, 0));
    header.add(OnlineUi.newIconButton(Glyph.BACK, "Back", back), BorderLayout.WEST);
    header.add(title, BorderLayout.CENTER);
    final JPanel page = new JPanel(new BorderLayout());
    page.add(OnlineUi.centered(header), BorderLayout.NORTH);
    page.add(body, BorderLayout.CENTER);
    // it takes the focus when it opens: Escape is then its own, not the screen's, which leaves the
    // screen and with it the sign-in
    page.setFocusable(true);
    page.getInputMap(WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
        .put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), BACK_KEY);
    page.getActionMap()
        .put(
            BACK_KEY,
            SwingAction.of(
                BACK_KEY,
                () -> {
                  if (escapeGoesBack(
                      KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner())) {
                    back.run();
                  }
                }));
    return page;
  }

  /** Escape in a field with text belongs to the field: the text must not be lost. */
  @VisibleForTesting
  static boolean escapeGoesBack(final @Nullable Component focusOwner) {
    return !(focusOwner instanceof JTextComponent text
        && text.isEditable()
        && !text.getText().isEmpty());
  }

  @VisibleForTesting
  AreaSwitch getAreas() {
    return areas;
  }

  /** Whether the areas show, not a page in their place. */
  @VisibleForTesting
  boolean areasShown() {
    return areaPanel.isVisible();
  }

  /** For the middle of the screen's bar: Games | Lobby and the search. */
  JComponent newBarMiddle() {
    return WarRoom.newBarMiddle(areas, search);
  }

  /**
   * For the right end of the screen's bar: Join by code, New game, and the player's picture and
   * name, whose menu has the profile, the leaderboard, the account and Log out.
   */
  JComponent newAccountActions() {
    final JButton byCode = new JButton("Join by code", OnlineUi.newIcon(Glyph.KEY, 18));
    LookAndFeel.setBorderlessButtonStyle(byCode);
    byCode.setToolTipText("Join a game whose invite code you have");
    byCode.addActionListener(
        e -> CrossplayNewGame.showJoinByCode(this, session, this::showOwnGame));
    final JButton newGame = new JButton("New game", OnlineUi.newIcon(Glyph.PLUS, 18));
    LookAndFeel.setPrimaryButtonStyle(newGame);
    newGame.addActionListener(e -> CrossplayNewGame.showNewGame(this, session, this::showOwnGame));

    final JPopupMenu menu = new JPopupMenu();
    menu.add("Profile").addActionListener(e -> profiles.showProfile(session.getUsername()));
    menu.add("Top players").addActionListener(e -> profiles.showLeaderboard());
    menu.add("Account").addActionListener(e -> profiles.showAccount());
    menu.addSeparator();
    menu.add("Log out").addActionListener(e -> signedOut.run());
    final JButton account =
        WarRoom.newAccountButton(
            icons.avatar(session.getUsername(), OWN_AVATAR_SIZE),
            session.getUsername(),
            session.getUsername(),
            menu);
    final JPanel actions = new JPanel(new FlowLayout(FlowLayout.TRAILING, 8, 0));
    actions.setOpaque(false);
    actions.add(byCode);
    actions.add(newGame);
    actions.add(account);
    accountButton = account;
    WarRoom.shortenWhenNarrow(this, byCode, account);
    return actions;
  }

  /**
   * Opens a running game on TripleA's board, with the game's chat as a bar at the bottom; a game
   * whose board is open already comes to the front.
   */
  private void play(final Game game) {
    final Board open = playing.get(game.id());
    if (open != null) {
      open.table().toFront();
      return;
    }
    final CrossplayChat chat =
        CrossplayChat.newFolded(session, socket, icons, profiles::showProfile);
    chat.open("game:" + game.id());
    try {
      playing.put(
          game.id(),
          new Board(
              CrossplayTable.open(
                  session,
                  socket,
                  game,
                  OnlineUi.newBottomBar(chat),
                  why ->
                      JOptionPane.showMessageDialog(
                          this, why, "The board could not open", JOptionPane.WARNING_MESSAGE),
                  () -> {
                    playing.remove(game.id());
                    chat.dispose();
                  }),
              chat));
    } catch (final RuntimeException e) {
      // no board that would end the chat
      chat.dispose();
      throw e;
    }
  }

  /** A game the player created or joined opens at once. */
  private void showOwnGame(final Game game) {
    openGame(game);
    refresh.run();
  }

  private void openGame(final Game game) {
    openGameId = game.id();
    gameChat.tab().ifPresent(tab -> tab.setTitle(CrossplayCards.title(game)));
    gamePanel.show(game);
    // the game's chat in front, for who holds a seat
    gameChat.tab().ifPresent(ChatTabs.Tab::select);
    showPage(GAME_PAGE);
    gamePage.requestFocusInWindow();
  }

  /** The private chat with a friend as a tab of the chats, which come into view. */
  private void openChat(final Friend friend) {
    final String name = friend.username();
    final String channel = friend.channel();
    if (channel == null) {
      return;
    }
    final CrossplayChat chat =
        privateChats.computeIfAbsent(
            name,
            friendName -> {
              final CrossplayChat opened =
                  CrossplayChat.newTab(
                      session, socket, icons, profiles::showProfile, chats, "@ " + friendName);
              opened
                  .tab()
                  .ifPresent(
                      tab ->
                          tab.withClose(
                              () -> {
                                privateChats.remove(friendName);
                                opened.dispose();
                              }));
              return opened;
            });
    chat.open(channel);
    chat.tab().ifPresent(ChatTabs.Tab::select);
    chats.dock().showChat();
  }

  /** Back from a game to the areas. */
  private void showAreas() {
    openGameId = null;
    gamePanel.clear();
    showPage(AREAS_PAGE);
    refresh.run();
  }

  /** The player chose an area in the bar: it shows in place of any page. */
  private void showArea(final Area area) {
    if (!AREAS_PAGE.equals(shownPage) || !playerPages.isEmpty()) {
      showAreas();
    }
    areaPages.show(areaPanel, area.name());
  }

  /** The areas or a game, in place of the pages about players. */
  private void showPage(final String page) {
    playerPages.forEach(content::remove);
    playerPages.clear();
    shownPage = page;
    pages.show(content, page);
  }

  /**
   * A page about players, eg a profile, over the page that is shown; its arrow and Escape go back
   * to that page.
   */
  private void showPlayerPage(final String title, final JComponent body) {
    final JComponent page = newSubPage(OnlineUi.newTitle(title), body, this::backFromPlayerPage);
    playerPages.push(page);
    content.add(page, playerPageName());
    pages.show(content, playerPageName());
    page.requestFocusInWindow();
  }

  private void backFromPlayerPage() {
    content.remove(playerPages.pop());
    pages.show(content, playerPages.isEmpty() ? shownPage : playerPageName());
  }

  /** The newest page about players is the top of the stack; its name tells it from the others. */
  private String playerPageName() {
    return PLAYER_PAGE + playerPages.size();
  }

  private void report(final String username) {
    // the dialog offers the name and the status of a player; the name is preselected
    CrossplayReport.show(
        this,
        session,
        Report.builder().username(username).reason("").category("name").target("name"));
  }

  /** The sign-in ended: the boards opened from here close (their socket ends). */
  void close() {
    List.copyOf(playing.values()).forEach(board -> board.table().leave());
  }

  /** Shows the lists as the server sent them last. */
  void show(final Lists read) {
    read.friends().forEach(friend -> icons.learn(friend.username(), friend.icon()));
    read.players().players().forEach(active -> icons.learn(active.username(), active.icon()));
    // read every few seconds: what did not change stays, with the mouse over it
    final boolean changed = !read.equals(lists);
    lists = read;
    // a new turn of the player or an invitation brings a game back; none before the first reading
    final Map<String, Long> kept =
        CrossplayCards.keptArchive(archive, read.games(), session.getUsername());
    final boolean archiveChanged = !read.games().isEmpty() && !kept.equals(archive);
    if (archiveChanged) {
      archive = kept;
      memory.keepArchive(session.getUsername(), kept);
    }
    if (changed || archiveChanged) {
      rebuild();
    }
    final String player = session.getUsername();
    // as the mobile app counts: the games waiting for the player
    areas.showCount(
        Area.GAMES,
        read.games().stream()
            .filter(
                game ->
                    CrossplayCards.isMyTurn(game, player) || CrossplayCards.invites(game, player))
            .count());
    Optional.ofNullable(openGameId).flatMap(this::game).ifPresent(gamePanel::show);
  }

  /** The game as the lists have it; the player's own list knows it best. */
  private Optional<Game> game(final String id) {
    return Stream.concat(lists.games().stream(), lists.lobby().stream())
        .filter(game -> game.id().equals(id))
        .findFirst();
  }

  private void rebuild() {
    rebuildBoards();
    rebuildPeople();
  }

  private void rebuildBoards() {
    rebuildGames();
    rebuildLobby();
  }

  private void rebuildGames() {
    games.removeAll();
    games.addGap(4);
    final String player = session.getUsername();
    final List<Game> found =
        lists.games().stream()
            .filter(game -> CrossplayCards.matches(game, search.getText()))
            .toList();
    if (lists.games().isEmpty()) {
      games.addRow(
          OnlineUi.newEmptyState(
              Glyph.FLAG, "No games yet. Start one with New game, or join one in the Lobby."));
    } else if (found.isEmpty()) {
      games.addRow(OnlineUi.newEmptyState(Glyph.FLAG, "No game of yours matches the search"));
    }
    final Map<Boolean, List<Game>> archived =
        found.stream().collect(Collectors.partitioningBy(game -> archive.containsKey(game.id())));
    final Map<GamesSection, List<Game>> bySection =
        archived.get(false).stream()
            .collect(
                Collectors.groupingBy(
                    game -> CrossplayCards.gamesSection(game, player),
                    () -> new EnumMap<>(GamesSection.class),
                    Collectors.toList()));
    // what waits for the player on top, as tiles; the rest as compact rows
    Optional.ofNullable(bySection.get(GamesSection.YOUR_TURN))
        .ifPresent(
            mine -> {
              games.addRow(
                  GameBoard.newAccentHeading(GamesSection.YOUR_TURN.toString(), mine.size()));
              games.addRow(
                  GameBoard.newTiles(tilePreviews, mine.stream().map(this::tileOf).toList()));
            });
    Stream.of(GamesSection.INVITATIONS, GamesSection.WAITING, GamesSection.SETTING_UP)
        .filter(bySection::containsKey)
        .forEach(
            section -> {
              final List<Game> sectionGames = bySection.get(section);
              games.addRow(GameBoard.newHeading(section.toString(), sectionGames.size()));
              games.addRow(
                  GameBoard.newRows(
                      rowPreviews,
                      sectionGames.stream()
                          .map(
                              game ->
                                  section == GamesSection.INVITATIONS
                                      ? invitationOf(game)
                                      : rowOf(game))
                          .toList()));
            });
    // folded, as in the app: the games that need the player stay on top
    addFolded(
        GamesSection.FINISHED.toString(),
        bySection.getOrDefault(GamesSection.FINISHED, List.of()),
        showFinished,
        () -> showFinished = !showFinished);
    addFolded("Archive", archived.get(true), showArchive, () -> showArchive = !showArchive);
    games.addGap(16);
    games.revalidate();
    games.repaint();
  }

  private void addFolded(
      final String title, final List<Game> folded, final boolean open, final Runnable toggle) {
    if (folded.isEmpty()) {
      return;
    }
    games.addRow(
        newFoldedHeading(
            title + " · " + folded.size(),
            open,
            () -> {
              toggle.run();
              rebuildGames();
            }));
    if (open) {
      games.addRow(GameBoard.newRows(rowPreviews, folded.stream().map(this::rowOf).toList()));
    }
  }

  /** Puts a game into the archive of this computer, or takes it out. */
  @VisibleForTesting
  void toggleArchive(final Game game) {
    final Map<String, Long> changed = new LinkedHashMap<>(archive);
    if (changed.remove(game.id()) == null) {
      changed.put(game.id(), CrossplayCards.turnOf(game, session.getUsername()));
    }
    // in the order of archiving, the newest last
    archive = changed;
    memory.keepArchive(session.getUsername(), archive);
    rebuildGames();
  }

  private static JComponent newFoldedHeading(
      final String text, final boolean open, final Runnable toggle) {
    final Surface row = new Surface(new BorderLayout(), UIManager.getColor("Panel.background"));
    row.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));
    row.add(OnlineUi.newHeading(text), BorderLayout.CENTER);
    row.add(new JLabel(OnlineUi.newIcon(open ? Glyph.UP : Glyph.DOWN, 18)), BorderLayout.EAST);
    return row.withAction(open ? "Fold " + text : "Unfold " + text, toggle);
  }

  /** A game where it is the player's move: a tile with the main button Play. */
  private Entry tileOf(final Game game) {
    final String player = session.getUsername();
    final List<String> chips = new ArrayList<>();
    Optional.of(CrossplayCards.paceOf(game)).filter(pace -> !pace.isEmpty()).ifPresent(chips::add);
    if (game.rated()) {
      chips.add("Rated");
    }
    Optional.ofNullable(game.endOffer())
        .map(offer -> CrossplayCards.endOffer(offer, player))
        .ifPresent(chips::add);
    final Entry.EntryBuilder tile =
        Entry.builder()
            .title(CrossplayCards.title(game))
            .picture(pictureUrl(game))
            .line(CrossplayCards.sides(game, player))
            .lineIcon(myNation(game).map(nation -> CrossplayIcons.flag(nation, 16)).orElse(null))
            .chips(chips)
            .status(withError(game, CrossplayCards.details(game)))
            .waiting(true)
            .menu(newArchiveMenu(game))
            .open(() -> openGame(game));
    if (CrossplayCards.hasSeat(game, player)) {
      // straight onto the board, as the app's tap on a game: the page is one click away
      final JButton play = new JButton("Play");
      LookAndFeel.setPrimaryButtonStyle(play);
      play.setToolTipText("Open " + CrossplayCards.title(game) + " on TripleA's map");
      play.addActionListener(e -> play(game));
      tile.action(play);
    }
    return tile.build();
  }

  private Optional<String> myNation(final Game game) {
    return game.seats().stream()
        .filter(seat -> session.getUsername().equalsIgnoreCase(seat.username()))
        .map(Seat::nation)
        .findFirst();
  }

  private static String withError(final Game game, final String status) {
    return game.error() == null ? status : game.error();
  }

  /** One of the player's games that waits for others, sets up or is over: a compact row. */
  private Entry rowOf(final Game game) {
    final String player = session.getUsername();
    final String result =
        "finished".equals(game.status()) ? CrossplayCards.result(game, player) : "";
    final Entry.EntryBuilder row =
        Entry.builder()
            .title(CrossplayCards.title(game))
            .picture(pictureUrl(game))
            .status(
                withError(
                    game,
                    Stream.of(
                            result.isEmpty() ? CrossplayCards.statusLine(game, player) : result,
                            CrossplayCards.details(game))
                        .filter(text -> !text.isBlank())
                        .collect(Collectors.joining(" · "))))
            .menu(newArchiveMenu(game))
            .open(() -> openGame(game));
    if (CrossplayCards.RUNNING.equals(game.status()) && CrossplayCards.hasSeat(game, player)) {
      // straight onto the board, as the app's tap on a game: the page is one click away
      final JButton play = new JButton("Play");
      play.setToolTipText("Open " + CrossplayCards.title(game) + " on TripleA's map");
      play.addActionListener(e -> play(game));
      row.action(play);
    }
    return row.build();
  }

  /** As the app's long press: a game the player does not want to see for now. */
  private JPopupMenu newArchiveMenu(final Game game) {
    final JPopupMenu menu = new JPopupMenu();
    menu.add(archive.containsKey(game.id()) ? "Unarchive" : "Archive")
        .addActionListener(e -> toggleArchive(game));
    return menu;
  }

  /** A friend gave the player a seat: open the game, where Ready accepts, or give the seat back. */
  private Entry invitationOf(final Game game) {
    final String player = session.getUsername();
    final List<String> nations = CrossplayCards.invitedSeats(game, player);
    final JButton decline = new JButton("Decline");
    decline.addActionListener(
        e -> {
          // on the game's page, where what the server answers shows
          openGame(game);
          gamePanel.declineInvitation(game, nations);
        });
    final JButton open = new JButton("Answer");
    LookAndFeel.setPrimaryButtonStyle(open);
    open.addActionListener(e -> openGame(game));
    return Entry.builder()
        .title(CrossplayCards.title(game))
        .picture(pictureUrl(game))
        .status(
            Optional.ofNullable(game.creator()).orElse("A friend")
                + " invites you as "
                + nations.stream()
                    .map(CrossplayCards::displayName)
                    .collect(Collectors.joining(", ")))
        .waiting(true)
        .action(decline)
        .action(open)
        .open(() -> openGame(game))
        .build();
  }

  private void rebuildLobby() {
    lobby.removeAll();
    final String player = session.getUsername();
    final Map<LobbySection, List<Game>> bySection = new EnumMap<>(LobbySection.class);
    lists.lobby().stream()
        .filter(game -> CrossplayCards.matches(game, search.getText()))
        .filter(game -> !(hidePassworded.isSelected() && "password".equals(game.visibility())))
        .forEach(
            game ->
                CrossplayCards.lobbySection(game, player)
                    .filter(this::isShown)
                    .ifPresent(
                        section ->
                            bySection.computeIfAbsent(section, s -> new ArrayList<>()).add(game)));
    final long active =
        Stream.of(showOpen, showFull, showRunning).filter(item -> !item.isSelected()).count()
            + (hidePassworded.isSelected() ? 1 : 0);
    filters.setText(active == 0 ? "Filters" : "Filters · " + active);
    final JPanel top = new JPanel(new BorderLayout());
    top.setOpaque(false);
    top.add(filters, BorderLayout.EAST);
    lobby.addGap(4);
    lobby.addRow(top);
    if (bySection.isEmpty()) {
      final boolean filtered = active > 0 || !search.getText().isBlank();
      lobby.addRow(
          OnlineUi.newEmptyState(
              Glyph.GLOBE,
              filtered ? "No games match" : "No games right now. Start one with New game."));
    }
    bySection.forEach(
        (section, sectionGames) -> {
          lobby.addRow(GameBoard.newHeading(section.toString(), sectionGames.size()));
          lobby.addRow(
              GameBoard.newTable(
                  rowPreviews,
                  LOBBY_COLUMNS,
                  sectionGames.stream().map(game -> lobbyRowOf(game, section)).toList()));
        });
    lobby.addGap(16);
    lobby.revalidate();
    lobby.repaint();
  }

  private boolean isShown(final LobbySection section) {
    return switch (section) {
      case OPEN -> showOpen.isSelected();
      case FULL -> showFull.isSelected();
      default -> showRunning.isSelected();
    };
  }

  /**
   * A game of the lobby: Join takes a free seat at once, a click on the row only looks at the game.
   * A running game is watched in the app; on the desktop its page shows who plays.
   */
  private Entry lobbyRowOf(final Game game, final LobbySection section) {
    final String player = session.getUsername();
    final boolean mine = CrossplayCards.hasSeat(game, player);
    final Entry.EntryBuilder row =
        Entry.builder()
            .title(CrossplayCards.title(game))
            .picture(pictureUrl(game))
            .status(
                section == LobbySection.WATCH
                    ? CrossplayCards.watchStatus(game)
                    : CrossplayCards.details(game))
            .locked("password".equals(game.visibility()))
            .cell(CrossplayCards.seats(game))
            .cell(CrossplayCards.paceOf(game))
            .cell(game.rated() ? "Rated" : "Casual")
            .cell(Optional.ofNullable(game.creator()).orElse(""))
            .open(() -> openGame(game));
    if (section != LobbySection.WATCH) {
      final JButton action =
          new JButton(mine ? "Open" : section == LobbySection.OPEN ? "Join" : "View");
      if (section == LobbySection.OPEN && !mine) {
        action.addActionListener(
            e -> {
              openGame(game);
              gamePanel.takeFreeSeat(game);
            });
      } else {
        action.addActionListener(e -> openGame(game));
      }
      row.action(action);
    }
    return row.build();
  }

  /**
   * The right column: what the server says about the friends and who was around, each only when
   * there is something; the compact column of a narrow window has their pictures.
   */
  private void rebuildPeople() {
    people.removeAll();
    compactPeople.removeAll();
    if (!friendMessage.isEmpty()) {
      final JLabel message = OnlineUi.newQuietText(friendMessage);
      message.setBorder(BorderFactory.createEmptyBorder(10, 2, 0, 2));
      people.addRow(message);
    }
    final List<Friend> requests =
        lists.friends().stream().filter(friend -> !"accepted".equals(friend.status())).toList();
    final List<Friend> online =
        lists.friends().stream()
            .filter(friend -> "accepted".equals(friend.status()) && friend.online())
            .toList();
    final List<Friend> offline =
        lists.friends().stream()
            .filter(friend -> "accepted".equals(friend.status()) && !friend.online())
            .toList();
    if (!requests.isEmpty()) {
      // in the highlight's color while one waits for the player's answer
      people.addRow(
          requests.stream().anyMatch(friend -> "incoming".equals(friend.status()))
              ? GameBoard.newAccentHeading("Requests", requests.size())
              : GameBoard.newHeading("Requests", requests.size()));
      requests.forEach(friend -> people.addRow(newRequestRow(friend)));
    }
    people.addRow(newFriendsHeading(online.size()));
    online.forEach(friend -> people.addRow(newFriendRow(friend)));
    offline.forEach(friend -> people.addRow(newFriendRow(friend)));
    if (online.isEmpty() && offline.isEmpty()) {
      final JLabel none = OnlineUi.newQuietText("No friends yet");
      none.setToolTipText("Add one by name with +, or from a profile");
      none.setBorder(BorderFactory.createEmptyBorder(2, 2, 6, 2));
      people.addRow(none);
    }
    final ActivePlayers active = lists.players();
    if (active.total() > 0) {
      final JLabel heading = GameBoard.newHeading("Recently active", active.total());
      heading.setToolTipText(active.total() + " players were active in the last hour");
      people.addRow(heading);
      final Set<String> known =
          Stream.concat(
                  Stream.of(session.getUsername()), lists.friends().stream().map(Friend::username))
              .collect(Collectors.toSet());
      active.players().stream()
          .filter(player -> !known.contains(player.username()))
          .forEach(player -> people.addRow(newActiveRow(player)));
    }
    if (!lists.blocked().isEmpty()) {
      people.addRow(GameBoard.newHeading("Blocked", lists.blocked().size()));
      lists.blocked().forEach(name -> people.addRow(newBlockedRow(name)));
    }
    people.addGap(12);
    people.revalidate();
    people.repaint();
    rebuildCompactPeople(requests, online, active);
  }

  private JComponent newFriendsHeading(final int online) {
    final JPanel row = new JPanel(new BorderLayout());
    row.setOpaque(false);
    final JLabel heading = OnlineUi.newHeading("Friends · " + online + " online");
    heading.setBorder(BorderFactory.createEmptyBorder(16, 2, 6, 2));
    row.add(heading, BorderLayout.CENTER);
    final JButton add =
        OnlineUi.newIconButton(
            Glyph.PLUS,
            "Add friend",
            () ->
                Optional.ofNullable(
                        JOptionPane.showInputDialog(
                            this, "Username", "Add friend", JOptionPane.PLAIN_MESSAGE))
                    .ifPresent(this::addFriend));
    row.add(OnlineUi.centeredVertically(add), BorderLayout.EAST);
    return row;
  }

  private void rebuildCompactPeople(
      final List<Friend> requests, final List<Friend> online, final ActivePlayers active) {
    compactPeople.add(Box.createVerticalStrut(8));
    requests.stream()
        .filter(friend -> "incoming".equals(friend.status()))
        .forEach(
            friend ->
                addCompact(
                    friend.username(),
                    null,
                    friend.username() + " wants to be your friend",
                    () -> profiles.showProfile(friend.username())));
    online.forEach(
        friend ->
            addCompact(
                friend.username(),
                dotOf(friend),
                friend.username() + " · " + CrossplayCards.friendStatus(friend, Instant.now()),
                () -> openChat(friend)));
    if (active.total() > 0) {
      final JLabel total = OnlineUi.newQuietText(String.valueOf(active.total()));
      total.setToolTipText(active.total() + " active in the last hour");
      total.setIcon(OnlineUi.newIcon(Glyph.GLOBE, 16));
      total.setAlignmentX(CENTER_ALIGNMENT);
      total.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0));
      compactPeople.add(total);
    }
    compactPeople.revalidate();
    compactPeople.repaint();
  }

  private void addCompact(
      final String name, final @Nullable Color dot, final String tip, final Runnable action) {
    final JButton button =
        new JButton(
            CrossplayIcons.avatar(name, icons.of(name).orElse(null), COMPACT_AVATAR_SIZE, dot));
    LookAndFeel.setBorderlessButtonStyle(button);
    button.setToolTipText(tip);
    button.getAccessibleContext().setAccessibleName(tip);
    button.setMargin(new Insets(3, 3, 3, 3));
    button.setAlignmentX(CENTER_ALIGNMENT);
    button.addActionListener(e -> action.run());
    compactPeople.add(button);
  }

  private static Color dotOf(final Friend friend) {
    if (!friend.online()) {
      return CrossplayIcons.OFFLINE;
    }
    return friend.activity() == null ? CrossplayIcons.ONLINE : CrossplayIcons.PLAYING;
  }

  /** A friend: a click opens the private chat, the picture the profile, the menu the rest. */
  private JComponent newFriendRow(final Friend friend) {
    final String name = friend.username();
    final Surface row =
        newPersonRow(name, dotOf(friend), CrossplayCards.friendStatus(friend, Instant.now()));
    if (!friend.online()) {
      // offline friends recede
      row.getComponent(1).setForeground(LookAndFeel.getSecondaryTextColor());
    }
    row.withAction("Chat with " + name, () -> openChat(friend));
    final JPopupMenu menu = new JPopupMenu();
    menu.add("Chat").addActionListener(e -> openChat(friend));
    menu.add("Profile").addActionListener(e -> profiles.showProfile(name));
    menu.add("Remove friend")
        .addActionListener(
            e -> {
              if (confirmed(
                  "Remove " + name + "?",
                  "To be friends again, one of you sends a new request.",
                  "Remove")) {
                sendAboutFriends((api, token) -> api.removeFriend(token, name), "");
              }
            });
    menu.add("Block")
        .addActionListener(
            e -> {
              if (confirmed(
                  "Block " + name + "?",
                  "Ends the friendship and hides their messages.",
                  "Block")) {
                sendAboutFriends((api, token) -> api.block(token, new Username(name)), "");
              }
            });
    menu.add("Report").addActionListener(e -> report(name));
    row.setComponentPopupMenu(menu);
    if (friend.unread() > 0) {
      row.add(
          OnlineUi.centeredVertically(
              OnlineUi.newPill(String.valueOf(friend.unread()), Tone.STRONG)),
          BorderLayout.EAST);
    }
    return row;
  }

  /** A request: the other's to accept or decline, or the player's own to withdraw. */
  private JComponent newRequestRow(final Friend friend) {
    final String name = friend.username();
    final boolean incoming = "incoming".equals(friend.status());
    final Surface row =
        newPersonRow(name, null, CrossplayCards.friendStatus(friend, Instant.now()));
    if (incoming) {
      row.setBackground(OnlineUi.primaryContainer());
    }
    final JPanel end = new JPanel(new FlowLayout(FlowLayout.TRAILING, 2, 0));
    end.setOpaque(false);
    if (incoming) {
      end.add(
          OnlineUi.newIconButton(
              Glyph.CHECK,
              "Accept " + name,
              () -> sendAboutFriends((api, token) -> api.acceptFriend(token, name), "")));
    }
    end.add(
        OnlineUi.newIconButton(
            Glyph.CLOSE,
            incoming ? "Decline " + name : "Withdraw the request to " + name,
            () -> sendAboutFriends((api, token) -> api.removeFriend(token, name), "")));
    row.add(OnlineUi.centeredVertically(end), BorderLayout.EAST);
    return row;
  }

  /** Who was active and is no friend yet: a click shows the profile, + asks to be friends. */
  private JComponent newActiveRow(final ActivePlayer player) {
    final String name = player.username();
    final Surface row =
        newPersonRow(
            name,
            player.online() ? CrossplayIcons.ONLINE : CrossplayIcons.OFFLINE,
            player.online() ? "online" : "active in the last hour");
    row.withAction("Profile of " + name, () -> profiles.showProfile(name));
    row.add(
        OnlineUi.centeredVertically(
            OnlineUi.newIconButton(
                Glyph.PLUS, "Add " + name + " as a friend", () -> addFriend(name))),
        BorderLayout.EAST);
    return row;
  }

  /** A player in the right column: the picture with a status dot, the name and a line below. */
  private Surface newPersonRow(final String name, final @Nullable Color dot, final String status) {
    final Surface row =
        new Surface(new BorderLayout(10, 0), UIManager.getColor("Panel.background"), 12);
    row.setBorder(BorderFactory.createEmptyBorder(5, 6, 5, 4));
    row.add(
        new JLabel(CrossplayIcons.avatar(name, icons.of(name).orElse(null), AVATAR_SIZE, dot)),
        BorderLayout.WEST);
    final JPanel texts = new JPanel(new GridLayout(0, 1, 0, 1));
    texts.setOpaque(false);
    final JLabel nameLabel = OnlineUi.newText(name);
    texts.add(nameLabel);
    final JLabel statusLabel = OnlineUi.newQuietText(status);
    LookAndFeel.setSmallStyle(statusLabel);
    texts.add(statusLabel);
    row.add(texts, BorderLayout.CENTER);
    return row;
  }

  private JComponent newBlockedRow(final String name) {
    final JPanel row = new JPanel(new BorderLayout());
    row.setOpaque(false);
    row.setBorder(BorderFactory.createEmptyBorder(2, 6, 2, 0));
    row.add(OnlineUi.newText(name), BorderLayout.CENTER);
    final JButton unblock = new JButton("Unblock");
    LookAndFeel.setBorderlessButtonStyle(unblock);
    unblock.addActionListener(
        e ->
            sendAboutFriends(
                (api, token) -> api.unblock(token, name), name + " is no longer blocked."));
    row.add(unblock, BorderLayout.EAST);
    return row;
  }

  /** Sends a friend request; what the server says shows above the friends. */
  @VisibleForTesting
  void addFriend(final String typed) {
    final String name = typed.strip();
    if (!name.isEmpty()) {
      sendAboutFriends(
          (api, token) -> api.requestFriend(token, new Username(name)),
          "Request sent to " + name + ".");
    }
  }

  /** Sends a request about the friends and reads the lists again; one that fails says why. */
  private void sendAboutFriends(
      final BiConsumer<CrossplayClient, String> request, final String done) {
    CompletableFuture.runAsync(() -> session.run(request))
        .whenComplete(
            (sent, error) ->
                SwingUtilities.invokeLater(
                    () -> {
                      friendMessage = error == null ? done : CrossplaySession.describe(error);
                      rebuildPeople();
                      if (error == null) {
                        refresh.run();
                      }
                    }));
  }

  private boolean confirmed(final String title, final String text, final String yes) {
    final Object[] answers = {yes, "Cancel"};
    return JOptionPane.showOptionDialog(
            this,
            text,
            title,
            JOptionPane.OK_CANCEL_OPTION,
            JOptionPane.PLAIN_MESSAGE,
            null,
            answers,
            answers[1])
        == 0;
  }

  /** The preview of the game's map if it is installed here, else empty. */
  private String pictureUrl(final Game game) {
    return GameBoard.pictureOf(pictureUrls, game.mapName(), game.gameName());
  }

  /** Icons of players became known: everything that shows a player is painted again. */
  private void iconsChanged() {
    final Icon own = icons.avatar(session.getUsername(), OWN_AVATAR_SIZE);
    Optional.ofNullable(accountButton).ifPresent(account -> account.setIcon(own));
    rebuildPeople();
    gamePanel.iconsChanged();
    lobbyChat.iconsChanged();
    privateChats.values().forEach(CrossplayChat::iconsChanged);
    playing.values().forEach(board -> board.chat().iconsChanged());
  }

  @Override
  public Dimension getPreferredSize() {
    return new Dimension(0, 0);
  }
}
