package games.strategy.engine.lobby.crossplay;

import com.google.common.annotations.VisibleForTesting;
import games.strategy.engine.framework.lookandfeel.LookAndFeel;
import games.strategy.engine.framework.map.download.MapPreviews;
import games.strategy.engine.framework.map.download.MapPreviews.Size;
import games.strategy.engine.framework.map.file.system.loader.InstalledMapsListing;
import games.strategy.engine.lobby.crossplay.CrossplayCards.GamesSection;
import games.strategy.engine.lobby.crossplay.CrossplayCards.LobbySection;
import games.strategy.engine.lobby.crossplay.CrossplayClient.ActivePlayer;
import games.strategy.engine.lobby.crossplay.CrossplayClient.ActivePlayers;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Friend;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Game;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Report;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Username;
import games.strategy.engine.lobby.crossplay.CrossplayUi.Column;
import games.strategy.engine.lobby.crossplay.CrossplayUi.Glyph;
import games.strategy.engine.lobby.crossplay.CrossplayUi.Surface;
import games.strategy.engine.lobby.crossplay.CrossplayUi.Tone;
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
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.JTextComponent;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.triplea.swing.SwingAction;

/**
 * What a signed-in player sees and does on the TripleA Mobile server, laid out as the mobile app's
 * Online screen: one column of cards in the middle of the window under the tabs Games (the player's
 * own: invitations, your turn, waiting, setting up, finished), Lobby (open, full and running games,
 * with a search, filters and the lobby's chat folded below) and Friends (requests, online, offline,
 * blocked). A round button at the bottom right starts something new: a game, or a friend request. A
 * game opens as a page of its own ({@link CrossplayGamePanel}), a friend as the private chat with
 * them; the arrow at the top goes back to the tabs.
 *
 * <p>Who is active, the player's own profile, the leaderboard, the account and logging out are in
 * the bar of the screen ({@link #newAccountActions}).
 */
@Slf4j
final class CrossplayBrowser extends JPanel {
  @Serial private static final long serialVersionUID = 7318824419020446153L;

  /** The lobby's chat, open to everyone signed in. */
  @VisibleForTesting static final String LOBBY_CHANNEL = "lobby";

  private static final String TABS_PAGE = "tabs";
  private static final String GAME_PAGE = "game";
  private static final String CHAT_PAGE = "chat";
  private static final String BACK_KEY = "back";
  private static final int GAMES_TAB = 0;
  private static final int FRIENDS_TAB = 2;
  private static final int AVATAR_SIZE = 40;
  private static final int OWN_AVATAR_SIZE = 30;
  private static final int THUMB_SIZE = 52;
  private static final int GAP = 8;

  /** A game open on TripleA's board, with the chat across the bottom of its window. */
  private record Board(CrossplayTable table, CrossplayChat chat) {}

  /** Room below the last card, so that the round button never hides it. */
  private static final int ROOM_FOR_BUTTON = 80;

  @Getter(onMethod_ = @VisibleForTesting, value = AccessLevel.PACKAGE)
  private final JTabbedPane tabs = new JTabbedPane();

  private final transient CrossplaySession session;
  private final transient CrossplaySocket socket;
  private final transient Runnable refresh;
  private final transient Runnable signedOut;
  private final transient CrossplayMemory memory;
  // the open boards by game, on the event thread
  private final transient Map<String, Board> playing = new HashMap<>();
  private final transient CrossplayPlayerIcons icons;
  private final transient CrossplayProfiles profiles;
  private final transient MapPreviews previews = new MapPreviews(Size.ROW);
  private final CrossplayGamePanel gamePanel;
  private final CrossplayChat lobbyChat;
  private final CrossplayChat privateChat;
  private final JComponent gamePage;
  private final JComponent chatPage;
  private final CardLayout pages = new CardLayout();
  private final JPanel content = new JPanel(pages);
  private final Column games = new Column();
  private final Column lobby = new Column();
  private final Column friends = new Column();
  private final JTextField lobbySearch = new JTextField();
  private final JCheckBoxMenuItem showOpen = new JCheckBoxMenuItem("Open", true);
  private final JCheckBoxMenuItem showFull = new JCheckBoxMenuItem("Full", true);
  private final JCheckBoxMenuItem showRunning = new JCheckBoxMenuItem("Running", true);
  private final JCheckBoxMenuItem hidePassworded =
      new JCheckBoxMenuItem("Hide password games", false);
  private final JButton filters = CrossplayUi.newIconButton(Glyph.TUNE, "Filters");
  private final JLabel chatTitle = CrossplayUi.newTitle("");
  private final JButton activePlayers = new JButton();
  private final JButton ownProfile = new JButton();
  private transient Lists lists = Lists.EMPTY;
  private transient Map<String, String> pictureUrls = Map.of();

  /** What the server said about the last request about a friend, eg a name that does not exist. */
  private String friendMessage = "";

  private boolean showFinished;
  private boolean showArchive;

  /** The archived games, see {@link CrossplayMemory#archive}. */
  private transient Map<String, Long> archive;

  /** The game whose page is open; none on the tabs. */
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
   *     {@link games.strategy.engine.lobby.client.ui.CardList#installedMapPictures}; read once in
   *     the background.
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
    profiles = new CrossplayProfiles(this, session, icons, refresh, signedOut, this::report);
    lobbyChat = CrossplayChat.newFolded(session, socket, icons, profiles::showProfile);
    privateChat = CrossplayChat.newPage(session, socket, icons, profiles::showProfile);
    gamePanel =
        new CrossplayGamePanel(
            session,
            icons,
            CrossplayChat.newFolded(session, socket, icons, profiles::showProfile),
            refresh,
            profiles::showProfile,
            this::showTabs,
            this::pictureUrl,
            viewSave,
            this::play);

    tabs.putClientProperty("JTabbedPane.tabAreaAlignment", "center");
    tabs.putClientProperty("JTabbedPane.minimumTabWidth", 130);
    tabs.addTab("Games", CrossplayUi.withFloating(CrossplayUi.newScroll(games), newPlusButton()));
    tabs.addTab("Lobby", newLobbyTab());
    tabs.addTab(
        "Friends", CrossplayUi.withFloating(CrossplayUi.newScroll(friends), newAddFriendButton()));
    // the lobby's chat stays at the bottom whichever tab is shown
    final JPanel tabsPage = new JPanel(new BorderLayout());
    tabsPage.add(tabs, BorderLayout.CENTER);
    tabsPage.add(CrossplayUi.newBottomBar(lobbyChat), BorderLayout.SOUTH);
    content.add(tabsPage, TABS_PAGE);
    gamePage = newSubPage(CrossplayUi.newTitle("Online game"), gamePanel);
    chatPage = newSubPage(chatTitle, CrossplayUi.centered(withBottomRoom(privateChat)));
    content.add(gamePage, GAME_PAGE);
    content.add(chatPage, CHAT_PAGE);
    add(content, BorderLayout.CENTER);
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

  private JComponent newLobbyTab() {
    lobbySearch.putClientProperty("JTextField.placeholderText", "Game, map or player");
    lobbySearch.putClientProperty("JTextField.showClearButton", true);
    lobbySearch.putClientProperty("FlatLaf.style", "arc: 999; margin: 4,10,4,6");
    lobbySearch
        .getDocument()
        .addDocumentListener(
            new DocumentListener() {
              @Override
              public void insertUpdate(final DocumentEvent e) {
                rebuildLobby();
              }

              @Override
              public void removeUpdate(final DocumentEvent e) {
                rebuildLobby();
              }

              @Override
              public void changedUpdate(final DocumentEvent e) {
                rebuildLobby();
              }
            });
    final JPopupMenu filterMenu = new JPopupMenu();
    Stream.of(showOpen, showFull, showRunning, hidePassworded)
        .forEach(
            item -> {
              item.addActionListener(e -> rebuildLobby());
              filterMenu.add(item);
            });
    filters.addActionListener(e -> filterMenu.show(filters, 0, filters.getHeight()));
    final JPanel bar = new JPanel(new BorderLayout(8, 0));
    bar.setBorder(BorderFactory.createEmptyBorder(10, 0, 4, 0));
    bar.add(lobbySearch, BorderLayout.CENTER);
    bar.add(filters, BorderLayout.EAST);

    final JPanel tab = new JPanel(new BorderLayout());
    tab.add(CrossplayUi.centered(bar), BorderLayout.NORTH);
    tab.add(CrossplayUi.withFloating(CrossplayUi.newScroll(lobby), newPlusButton()));
    return tab;
  }

  private static JComponent withBottomRoom(final JComponent component) {
    final JPanel holder = new JPanel(new BorderLayout());
    holder.setBorder(BorderFactory.createEmptyBorder(4, 0, 12, 0));
    holder.add(component);
    return holder;
  }

  /** The + of the Games and Lobby tabs: a new game, or one by its invite code. */
  private JButton newPlusButton() {
    final JButton plus =
        CrossplayUi.newFloatingButton(Glyph.PLUS, "New game or join with code", "");
    final JPopupMenu menu = new JPopupMenu();
    menu.add("New game")
        .addActionListener(e -> CrossplayNewGame.showNewGame(this, session, this::showOwnGame));
    menu.add("Join with code")
        .addActionListener(e -> CrossplayNewGame.showJoinByCode(this, session, this::showOwnGame));
    plus.addActionListener(e -> menu.show(plus, 0, -menu.getPreferredSize().height));
    return plus;
  }

  private JButton newAddFriendButton() {
    final JButton add = CrossplayUi.newFloatingButton(Glyph.PLUS, "Add friend", "Add friend");
    add.addActionListener(
        e ->
            Optional.ofNullable(
                    JOptionPane.showInputDialog(
                        this, "Username", "Add friend", JOptionPane.PLAIN_MESSAGE))
                .ifPresent(this::addFriend));
    return add;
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

  /** A page in place of the tabs: an arrow back and a title above the content. */
  private JComponent newSubPage(final JComponent title, final JComponent body) {
    final JPanel header = new JPanel(new BorderLayout(8, 0));
    header.setBorder(BorderFactory.createEmptyBorder(8, 0, 4, 0));
    header.add(CrossplayUi.newIconButton(Glyph.BACK, "Back", this::showTabs), BorderLayout.WEST);
    header.add(title, BorderLayout.CENTER);
    final JPanel page = new JPanel(new BorderLayout());
    page.add(CrossplayUi.centered(header), BorderLayout.NORTH);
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
                    showTabs();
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
                  CrossplayUi.newBottomBar(chat),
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
    gamePanel.show(game);
    pages.show(content, GAME_PAGE);
    gamePage.requestFocusInWindow();
  }

  private void openChat(final Friend friend) {
    chatTitle.setText(friend.username());
    chatTitle.setIcon(icons.avatar(friend.username(), OWN_AVATAR_SIZE));
    chatTitle.setIconTextGap(10);
    Optional.ofNullable(friend.channel()).ifPresent(privateChat::open);
    pages.show(content, CHAT_PAGE);
    chatPage.requestFocusInWindow();
  }

  /** Back from a game or a chat. */
  private void showTabs() {
    openGameId = null;
    gamePanel.clear();
    // a private chat that is not shown is not read: the friend's new messages count as unread
    privateChat.close();
    pages.show(content, TABS_PAGE);
    refresh.run();
  }

  /**
   * For the bar of the screen: who is active (a click lists them), and the player's own picture,
   * whose menu has the profile, the leaderboard, the account and Log out.
   */
  JComponent newAccountActions() {
    activePlayers.setIcon(CrossplayUi.newIcon(Glyph.PERSON, 20));
    activePlayers.setToolTipText("Active players");
    LookAndFeel.setBorderlessButtonStyle(activePlayers);
    activePlayers.addActionListener(e -> showActivePlayers());

    ownProfile.setIcon(icons.avatar(session.getUsername(), OWN_AVATAR_SIZE));
    ownProfile.setToolTipText(session.getUsername());
    ownProfile.getAccessibleContext().setAccessibleName("Menu of " + session.getUsername());
    LookAndFeel.setBorderlessButtonStyle(ownProfile);
    final JPopupMenu menu = new JPopupMenu();
    menu.add("Profile").addActionListener(e -> profiles.showProfile(session.getUsername()));
    menu.add("Top players").addActionListener(e -> profiles.showLeaderboard());
    menu.add("Account").addActionListener(e -> profiles.showAccount());
    menu.addSeparator();
    menu.add("Log out").addActionListener(e -> signedOut.run());
    ownProfile.addActionListener(
        e ->
            menu.show(
                ownProfile,
                ownProfile.getWidth() - menu.getPreferredSize().width,
                ownProfile.getHeight()));

    final JPanel actions = new JPanel(new FlowLayout(FlowLayout.TRAILING, 4, 0));
    actions.setOpaque(false);
    actions.add(activePlayers);
    actions.add(ownProfile);
    return actions;
  }

  /** As the app's sheet: who was here in the last hour, with Add friend for strangers. */
  private void showActivePlayers() {
    final ActivePlayers active = lists.players();
    final Column column = new Column();
    column.addRow(CrossplayUi.newHeading("Active players"));
    if (active.total() > active.players().size()) {
      column.addRow(
          CrossplayUi.newQuietText(active.players().size() + " of " + active.total() + " shown"));
    }
    final Set<String> known =
        Stream.concat(
                Stream.of(session.getUsername()), lists.friends().stream().map(Friend::username))
            .collect(Collectors.toSet());
    final JPopupMenu popup = new JPopupMenu();
    active
        .players()
        .forEach(
            player -> {
              column.addRow(newActivePlayerRow(player, known.contains(player.username()), popup));
              column.addGap(4);
            });
    final JScrollPane scroll = CrossplayUi.newScroll(column);
    scroll.setPreferredSize(
        new Dimension(360, Math.min(420, column.getPreferredSize().height + 8)));
    popup.add(scroll);
    popup.show(activePlayers, activePlayers.getWidth() - 360, activePlayers.getHeight());
  }

  private JComponent newActivePlayerRow(
      final ActivePlayer player, final boolean known, final JPopupMenu popup) {
    icons.learn(player.username(), player.icon());
    final Surface row =
        new Surface(new BorderLayout(10, 0), UIManager.getColor("PopupMenu.background"));
    row.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
    row.withAction(
        "Profile of " + player.username(),
        () -> {
          popup.setVisible(false);
          profiles.showProfile(player.username());
        });
    row.add(
        new JLabel(
            avatar(
                player.username(),
                player.online() ? CrossplayIcons.ONLINE : CrossplayIcons.OFFLINE)),
        BorderLayout.WEST);
    row.add(
        newNameAndStatus(player.username(), player.online() ? "online" : "active in the last hour"),
        BorderLayout.CENTER);
    if (!known) {
      final JButton add = new JButton("Add friend");
      LookAndFeel.setBorderlessButtonStyle(add);
      add.addActionListener(
          e -> {
            popup.setVisible(false);
            addFriend(player.username());
          });
      row.add(CrossplayUi.centeredVertically(add), BorderLayout.EAST);
    }
    return row;
  }

  private void report(final String username) {
    // the dialog offers the name and the status of a player; the name is preselected
    CrossplayReport.show(
        this,
        session,
        Report.builder().username(username).reason("").category("name").target("name"));
  }

  /** The sign-in ended: the windows opened from here close, the boards too (their socket ends). */
  void close() {
    profiles.close();
    List.copyOf(playing.values()).forEach(board -> board.table().leave());
  }

  /** Shows the lists as the server sent them last. */
  void show(final Lists read) {
    read.friends().forEach(friend -> icons.learn(friend.username(), friend.icon()));
    read.players().players().forEach(active -> icons.learn(active.username(), active.icon()));
    // read every few seconds: cards that did not change stay, with the mouse over one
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
    // as the mobile app counts on its tabs: the games waiting for the player, and the requests
    // and unread private messages
    tabs.setTitleAt(
        GAMES_TAB,
        withCount(
            "Games",
            read.games().stream()
                .filter(
                    game ->
                        CrossplayCards.isMyTurn(game, player)
                            || CrossplayCards.invites(game, player))
                .count()));
    tabs.setTitleAt(
        FRIENDS_TAB,
        withCount(
            "Friends",
            read.friends().stream()
                .filter(friend -> "incoming".equals(friend.status()) || friend.unread() > 0)
                .count()));
    activePlayers.setText(String.valueOf(read.players().total()));
    Optional.ofNullable(openGameId).flatMap(this::game).ifPresent(gamePanel::show);
  }

  private static String withCount(final String title, final long count) {
    return count == 0 ? title : title + "  ·  " + count;
  }

  /** The game as the lists have it; the player's own list knows it best. */
  private Optional<Game> game(final String id) {
    return Stream.concat(lists.games().stream(), lists.lobby().stream())
        .filter(game -> game.id().equals(id))
        .findFirst();
  }

  private void rebuild() {
    rebuildGames();
    rebuildLobby();
    rebuildFriends();
  }

  private void rebuildGames() {
    games.removeAll();
    final String player = session.getUsername();
    if (lists.games().isEmpty()) {
      games.addRow(
          CrossplayUi.newEmptyState(
              Glyph.FLAG, "No games yet. Start one with +, or take a seat in the lobby."));
    }
    final Map<Boolean, List<Game>> archived =
        lists.games().stream()
            .collect(Collectors.partitioningBy(game -> archive.containsKey(game.id())));
    final Map<GamesSection, List<Game>> bySection =
        archived.get(false).stream()
            .collect(
                Collectors.groupingBy(
                    game -> CrossplayCards.gamesSection(game, player),
                    () -> new EnumMap<>(GamesSection.class),
                    Collectors.toList()));
    bySection.forEach(
        (section, sectionGames) -> {
          final String heading = section + " · " + sectionGames.size();
          if (section == GamesSection.FINISHED) {
            // folded, as in the app: the games that need the player stay on top
            games.addRow(
                newFoldedHeading(
                    heading,
                    showFinished,
                    () -> {
                      showFinished = !showFinished;
                      rebuildGames();
                    }));
            if (!showFinished) {
              return;
            }
          } else {
            games.addRow(CrossplayUi.newHeading(heading));
          }
          sectionGames.forEach(
              game -> {
                games.addRow(
                    section == GamesSection.INVITATIONS
                        ? newInvitationCard(game)
                        : newGameCard(game, section == GamesSection.YOUR_TURN));
                games.addGap(GAP);
              });
        });
    final List<Game> inArchive = archived.get(true);
    if (!inArchive.isEmpty()) {
      games.addRow(
          newFoldedHeading(
              "Archive · " + inArchive.size(),
              showArchive,
              () -> {
                showArchive = !showArchive;
                rebuildGames();
              }));
      if (showArchive) {
        inArchive.forEach(
            game -> {
              games.addRow(newGameCard(game, false));
              games.addGap(GAP);
            });
      }
    }
    games.addGap(ROOM_FOR_BUTTON);
    games.revalidate();
    games.repaint();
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

  private JComponent newFoldedHeading(
      final String text, final boolean open, final Runnable toggle) {
    final Surface row = new Surface(new BorderLayout(), UIManager.getColor("Panel.background"));
    row.add(CrossplayUi.newHeading(text), BorderLayout.CENTER);
    row.add(new JLabel(CrossplayUi.newIcon(open ? Glyph.UP : Glyph.DOWN, 18)), BorderLayout.EAST);
    return row.withAction(open ? "Fold " + text : "Unfold " + text, toggle);
  }

  /** One of the player's games: a click opens it; the player's turn stands out. */
  private JComponent newGameCard(final Game game, final boolean myTurn) {
    final String player = session.getUsername();
    final String status = CrossplayCards.statusLine(game, player);
    final String result =
        "finished".equals(game.status()) ? CrossplayCards.result(game, player) : "";
    final Surface card =
        Surface.newCard(myTurn ? CrossplayUi.primaryContainer() : CrossplayUi.surface());
    card.withAction("Open " + CrossplayCards.title(game), () -> openGame(game));
    card.add(newThumb(game), BorderLayout.WEST);
    // as the app's long press: a game the player does not want to see for now
    final JPopupMenu menu = new JPopupMenu();
    menu.add(archive.containsKey(game.id()) ? "Unarchive" : "Archive")
        .addActionListener(e -> toggleArchive(game));
    card.setComponentPopupMenu(menu);
    final JButton more =
        CrossplayUi.newIconButton(Glyph.MORE, "More for " + CrossplayCards.title(game));
    more.addActionListener(e -> menu.show(more, 0, more.getHeight()));
    if (CrossplayCards.RUNNING.equals(game.status()) && CrossplayCards.hasSeat(game, player)) {
      // straight onto the board, as the app's tap on a game: the page is one click away
      final JButton play = new JButton("Play");
      play.setToolTipText("Open " + CrossplayCards.title(game) + " on TripleA's map");
      if (myTurn) {
        LookAndFeel.setPrimaryButtonStyle(play);
      }
      play.addActionListener(e -> play(game));
      card.add(CrossplayUi.centeredVertically(newButtonRow(play, more)), BorderLayout.EAST);
    } else {
      card.add(CrossplayUi.centeredVertically(more), BorderLayout.EAST);
    }
    final JLabel statusLabel = CrossplayUi.newText(status);
    // color and a trophy, so the outcome never depends on color alone
    if ("Won".equals(result)) {
      statusLabel.setForeground(CrossplayUi.won());
      statusLabel.setIcon(CrossplayUi.newIcon(Glyph.TROPHY, 16));
    } else if ("Lost".equals(result)) {
      statusLabel.setForeground(CrossplayUi.lost());
    }
    card.add(
        newTexts(
            CrossplayUi.newTitle(CrossplayCards.title(game)),
            statusLabel,
            CrossplayUi.newQuietText(CrossplayCards.details(game)),
            game.error() == null ? null : CrossplayUi.newErrorText(game.error())),
        BorderLayout.CENTER);
    return card;
  }

  /** A friend gave the player a seat: open the game, where Ready accepts, or give the seat back. */
  private JComponent newInvitationCard(final Game game) {
    final String player = session.getUsername();
    final List<String> nations = CrossplayCards.invitedSeats(game, player);
    final Surface card = Surface.newCard(CrossplayUi.primaryContainer());
    card.withAction("Open the game", () -> openGame(game));
    card.add(newThumb(game), BorderLayout.WEST);
    card.add(
        newTexts(
            CrossplayUi.newTitle(
                Optional.ofNullable(game.creator()).orElse("A friend") + " invites you"),
            CrossplayUi.newText(
                CrossplayCards.title(game)
                    + " · you play "
                    + nations.stream()
                        .map(CrossplayCards::displayName)
                        .collect(Collectors.joining(", "))),
            null,
            null),
        BorderLayout.CENTER);
    final JButton decline = new JButton("Decline");
    decline.addActionListener(
        e -> {
          // on the game's page, where what the server answers shows
          openGame(game);
          gamePanel.declineInvitation(game, nations);
        });
    final JButton open = new JButton("Open");
    LookAndFeel.setPrimaryButtonStyle(open);
    open.addActionListener(e -> openGame(game));
    card.add(CrossplayUi.centeredVertically(newButtonRow(decline, open)), BorderLayout.EAST);
    return card;
  }

  private void rebuildLobby() {
    lobby.removeAll();
    final String player = session.getUsername();
    final Map<LobbySection, List<Game>> bySection = new EnumMap<>(LobbySection.class);
    lists.lobby().stream()
        .filter(game -> CrossplayCards.matches(game, lobbySearch.getText()))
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
    filters.setText(active == 0 ? "" : String.valueOf(active));
    if (bySection.isEmpty()) {
      final boolean filtered = active > 0 || !lobbySearch.getText().isBlank();
      lobby.addRow(
          CrossplayUi.newEmptyState(
              Glyph.GLOBE, filtered ? "No games match" : "No games right now. Start one with +."));
    }
    bySection.forEach(
        (section, sectionGames) -> {
          lobby.addRow(CrossplayUi.newHeading(section + " · " + sectionGames.size()));
          sectionGames.forEach(
              game -> {
                lobby.addRow(newLobbyCard(game, section));
                lobby.addGap(GAP);
              });
        });
    lobby.addGap(ROOM_FOR_BUTTON);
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
   * A game of the lobby: Join takes a free seat at once, a click on the card only looks at the
   * game. A running game is watched in the app; on the desktop it shows who plays.
   */
  private JComponent newLobbyCard(final Game game, final LobbySection section) {
    final String player = session.getUsername();
    final boolean mine = CrossplayCards.hasSeat(game, player);
    final Surface card = Surface.newCard(CrossplayUi.surface());
    card.withAction("Look at " + CrossplayCards.title(game), () -> openGame(game));
    card.add(newThumb(game), BorderLayout.WEST);
    final JLabel status =
        CrossplayUi.newText(
            section == LobbySection.WATCH
                ? CrossplayCards.watchStatus(game)
                : CrossplayCards.statusLine(game, player));
    if ("password".equals(game.visibility())) {
      status.setIcon(CrossplayUi.newIcon(Glyph.LOCK, 16));
    }
    card.add(
        newTexts(
            CrossplayUi.newTitle(CrossplayCards.title(game)),
            status,
            CrossplayUi.newQuietText(CrossplayCards.detailsWithPlayers(game)),
            null),
        BorderLayout.CENTER);
    if (section != LobbySection.WATCH) {
      final JButton action =
          new JButton(mine ? "Open" : section == LobbySection.OPEN ? "Join" : "View");
      if (section == LobbySection.OPEN && !mine) {
        LookAndFeel.setPrimaryButtonStyle(action);
        action.addActionListener(
            e -> {
              openGame(game);
              gamePanel.takeFreeSeat(game);
            });
      } else {
        action.addActionListener(e -> openGame(game));
      }
      card.add(CrossplayUi.centeredVertically(action), BorderLayout.EAST);
    }
    return card;
  }

  private void rebuildFriends() {
    friends.removeAll();
    if (!friendMessage.isEmpty()) {
      final JLabel message = CrossplayUi.newQuietText(friendMessage);
      message.setBorder(BorderFactory.createEmptyBorder(10, 6, 0, 6));
      friends.addRow(message);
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
    addFriendSection("Requests", requests);
    addFriendSection("Online", online);
    addFriendSection("Offline", offline);
    if (online.isEmpty() && offline.isEmpty()) {
      friends.addRow(CrossplayUi.newEmptyState(Glyph.PERSON, "No friends yet"));
    }
    if (!lists.blocked().isEmpty()) {
      friends.addRow(CrossplayUi.newHeading("Blocked · " + lists.blocked().size()));
      lists.blocked().forEach(name -> friends.addRow(newBlockedRow(name)));
    }
    friends.addGap(ROOM_FOR_BUTTON);
    friends.revalidate();
    friends.repaint();
  }

  private void addFriendSection(final String title, final List<Friend> section) {
    if (section.isEmpty()) {
      return;
    }
    friends.addRow(CrossplayUi.newHeading(title + " · " + section.size()));
    section.forEach(
        friend -> {
          friends.addRow(
              "accepted".equals(friend.status()) ? newFriendCard(friend) : newRequestCard(friend));
          friends.addGap(6);
        });
  }

  /** A friend: a click opens the private chat, the picture the profile, ⋮ the rest. */
  private JComponent newFriendCard(final Friend friend) {
    final String name = friend.username();
    final Surface card = Surface.newCard(CrossplayUi.surface());
    card.withAction("Chat with " + name, () -> openChat(friend));
    final Color dot =
        !friend.online()
            ? CrossplayIcons.OFFLINE
            : friend.activity() == null ? CrossplayIcons.ONLINE : CrossplayIcons.PLAYING;
    card.add(newAvatarButton(name, dot), BorderLayout.WEST);
    card.add(
        newNameAndStatus(name, CrossplayCards.friendStatus(friend, Instant.now())),
        BorderLayout.CENTER);
    final JPopupMenu menu = new JPopupMenu();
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
    final JButton more = CrossplayUi.newIconButton(Glyph.MORE, "More for " + name);
    more.addActionListener(e -> menu.show(more, 0, more.getHeight()));
    final JPanel end = newButtonRow();
    if (friend.unread() > 0) {
      end.add(
          CrossplayUi.centeredVertically(
              CrossplayUi.newPill(String.valueOf(friend.unread()), Tone.STRONG)));
    }
    end.add(CrossplayUi.newIconButton(Glyph.CHAT, "Chat with " + name, () -> openChat(friend)));
    end.add(more);
    card.add(CrossplayUi.centeredVertically(end), BorderLayout.EAST);
    return card;
  }

  /** A request: the other's to accept or decline, or the player's own to withdraw. */
  private JComponent newRequestCard(final Friend friend) {
    final String name = friend.username();
    final boolean incoming = "incoming".equals(friend.status());
    final Surface card = Surface.newCard(CrossplayUi.surface());
    card.add(newAvatarButton(name, null), BorderLayout.WEST);
    card.add(
        newNameAndStatus(name, CrossplayCards.friendStatus(friend, Instant.now())),
        BorderLayout.CENTER);
    final JPanel end = newButtonRow();
    if (incoming) {
      final JButton accept = new JButton("Accept");
      LookAndFeel.setPrimaryButtonStyle(accept);
      accept.addActionListener(
          e -> sendAboutFriends((api, token) -> api.acceptFriend(token, name), ""));
      end.add(CrossplayUi.centeredVertically(accept));
    }
    end.add(
        CrossplayUi.newIconButton(
            Glyph.CLOSE,
            incoming ? "Decline " + name : "Withdraw the request to " + name,
            () -> sendAboutFriends((api, token) -> api.removeFriend(token, name), "")));
    card.add(CrossplayUi.centeredVertically(end), BorderLayout.EAST);
    return card;
  }

  private JComponent newBlockedRow(final String name) {
    final JPanel row = new JPanel(new BorderLayout());
    row.setBorder(BorderFactory.createEmptyBorder(2, 6, 2, 0));
    row.add(CrossplayUi.newText(name), BorderLayout.CENTER);
    final JButton unblock = new JButton("Unblock");
    LookAndFeel.setBorderlessButtonStyle(unblock);
    unblock.addActionListener(
        e ->
            sendAboutFriends(
                (api, token) -> api.unblock(token, name), name + " is no longer blocked."));
    row.add(unblock, BorderLayout.EAST);
    return row;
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
                      rebuildFriends();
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

  /** A player's picture that opens the profile; a dot says whether the player is there. */
  private JButton newAvatarButton(final String name, final @Nullable Color dot) {
    final JButton button = new JButton(avatar(name, dot));
    LookAndFeel.setBorderlessButtonStyle(button);
    button.setToolTipText("Profile of " + name);
    button.getAccessibleContext().setAccessibleName("Profile of " + name);
    button.addActionListener(e -> profiles.showProfile(name));
    button.setMargin(new Insets(2, 2, 2, 2));
    return button;
  }

  private Icon avatar(final String name, final @Nullable Color dot) {
    return CrossplayIcons.avatar(name, icons.of(name).orElse(null), AVATAR_SIZE, dot);
  }

  private static JComponent newNameAndStatus(final String name, final String status) {
    return newTexts(CrossplayUi.newText(name), null, CrossplayUi.newQuietText(status), null);
  }

  /** Lines one below the other, in the middle of the card's height; nulls are left out. */
  private static JComponent newTexts(
      final JComponent first,
      final @Nullable JComponent second,
      final @Nullable JComponent third,
      final @Nullable JComponent fourth) {
    final JPanel texts = new JPanel(new GridLayout(0, 1, 0, 2));
    texts.setOpaque(false);
    Stream.of(first, second, third, fourth)
        .filter(Objects::nonNull)
        .filter(line -> !(line instanceof JLabel label) || !label.getText().isBlank())
        .forEach(texts::add);
    final JPanel holder = new JPanel();
    holder.setOpaque(false);
    holder.setLayout(new BoxLayout(holder, BoxLayout.Y_AXIS));
    holder.add(Box.createVerticalGlue());
    holder.add(texts);
    holder.add(Box.createVerticalGlue());
    return holder;
  }

  private static JPanel newButtonRow(final JComponent... buttons) {
    final JPanel row = new JPanel(new FlowLayout(FlowLayout.TRAILING, 6, 0));
    row.setOpaque(false);
    Stream.of(buttons).forEach(row::add);
    return row;
  }

  private JComponent newThumb(final Game game) {
    return CrossplayUi.centeredVertically(
        CrossplayUi.newMapPicture(previews, pictureUrl(game), THUMB_SIZE));
  }

  /** The preview of the game's map if it is installed here, else empty. */
  private String pictureUrl(final Game game) {
    return Stream.of(game.mapName(), game.gameName())
        .map(InstalledMapsListing::normalizeName)
        .map(pictureUrls::get)
        .filter(Objects::nonNull)
        .findFirst()
        .orElse("");
  }

  /** Icons of players became known: everything that shows a player is painted again. */
  private void iconsChanged() {
    ownProfile.setIcon(icons.avatar(session.getUsername(), OWN_AVATAR_SIZE));
    rebuildFriends();
    gamePanel.iconsChanged();
    lobbyChat.iconsChanged();
    privateChat.iconsChanged();
    playing.values().forEach(board -> board.chat().iconsChanged());
  }
}
