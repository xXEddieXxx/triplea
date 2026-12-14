package games.strategy.engine.lobby.client.ui;

import games.strategy.engine.chat.Chat;
import games.strategy.engine.chat.ChatMessageListener;
import games.strategy.engine.chat.ChatMessagePanel;
import games.strategy.engine.chat.ChatMessagePanel.ChatSoundProfile;
import games.strategy.engine.chat.ChatPlayerPanel;
import games.strategy.engine.framework.lookandfeel.LookAndFeel;
import games.strategy.engine.framework.startup.launcher.ILauncher;
import games.strategy.engine.framework.startup.ui.MetaSetupPanel;
import games.strategy.engine.framework.startup.ui.SetupPanel;
import games.strategy.engine.framework.ui.BackBar;
import games.strategy.engine.lobby.ui.ChatTabs;
import games.strategy.engine.lobby.ui.ChatTabs.Tab;
import games.strategy.engine.lobby.ui.OnlineUi;
import games.strategy.engine.lobby.ui.OnlineUi.Glyph;
import games.strategy.engine.lobby.ui.WarRoom;
import games.strategy.triplea.ui.menubar.LobbyMenu;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;
import javax.swing.Action;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import org.triplea.domain.data.UserName;
import org.triplea.http.client.web.socket.WebSocket;
import org.triplea.sound.ClipPlayer;
import org.triplea.swing.JButtonBuilder;

/**
 * The lobby, as a screen of the main window laid out as the cross-platform screen ({@link
 * WarRoom}): above it the {@link BackBar} of every screen with its link back to the main menu
 * (which leaves the lobby) and the title, the search, on its right Host game and the player's
 * letter and name, whose menu is the lobby menu. On the left the lobby chat, in the middle the
 * board as one page ({@link LobbyGamePanel}: the player's hosted games, the open games, the running
 * ones), on the right the players online. A narrow window keeps the board: the chat floats over it
 * from its tab at the left edge, the right column only counts the players. Hosting or joining
 * starts the game in a game window of its own, the lobby stays open. Leaving the lobby, or losing
 * the connection, goes back to the main menu.
 */
public class LobbyPanel extends SetupPanel {
  private static final long serialVersionUID = 6203719273940826121L;

  private static final String TITLE = "Lobby";

  private static final int AVATAR_SIZE = 28;

  private final transient LobbyModel lobbyModel;
  private final transient LobbySession session;
  private final ChatMessagePanel chatMessagePanel;
  private final LobbyGamePanel games;
  private final JTextField search = WarRoom.newSearch("Find a game or host", this::searched);

  /**
   * Shows the lobby of the model; {@code leaveLobby} is called once the lobby is left or the
   * connection lost, eg to show the main menu.
   */
  public LobbyPanel(final LobbyModel lobbyModel, final JFrame frame, final Runnable leaveLobby) {
    this.lobbyModel = lobbyModel;
    final var loginResult = lobbyModel.getLoginResult();
    final var connection = lobbyModel.getConnection();
    final var gameListingModel = lobbyModel.getGameListingModel();

    // Disconnect & Exit of the overlay leaves the lobby
    final ReconnectOverlay reconnectOverlay = new ReconnectOverlay(frame, this::leave);
    session =
        new LobbySession(
            () -> {
              reconnectOverlay.dismiss();
              lobbyModel.shutdown();
            },
            leaveLobby);
    connection.addConnectionClosedListener(() -> SwingUtilities.invokeLater(session::leave));
    connection.addReconnectionListener(
        new WebSocket.ReconnectionHandler() {
          @Override
          public void onReconnecting(final int attempt) {
            reconnectOverlay.show(attempt);
          }

          @Override
          public void onReconnected() {
            gameListingModel.refresh();
            reconnectOverlay.dismiss();
          }
        });

    final Chat chat = lobbyModel.getChat();
    chatMessagePanel = new ChatMessagePanel(chat, ChatSoundProfile.LOBBY, new ClipPlayer());
    // the lobby writes line breaks of its welcome as "\n"
    Optional.ofNullable(loginResult.getLoginMessage())
        .map(message -> message.replace("\\n", "\n"))
        .ifPresent(chatMessagePanel::addServerMessage);
    // the messages without a frame, as the cross-platform chat and the app show them
    scrollPanesOf(chatMessagePanel).forEach(OnlineUi::styleScroll);
    final ChatTabs chats = new ChatTabs();
    final Tab lobbyTab =
        chats.newCountingTab("Lobby", chatMessagePanel, chatMessagePanel::requestFocusInWindow);
    lobbyTab.channelOpened();
    countNewMessages(chat, lobbyTab);

    final ChatPlayerPanel players = new ChatPlayerPanel(chat);
    players.addActionFactory(
        clickedChatter ->
            LobbyPlayerActions.buildFor(frame, loginResult, clickedChatter, connection));
    players.setParticipantRenderer(new OnlinePlayerRenderer(chat));
    scrollPanesOf(players)
        .forEach(
            scroll -> {
              OnlineUi.styleScroll(scroll);
              // the rows as wide as the column, a long status cut short
              scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
              if (scroll.getViewport().getView() instanceof JList<?> list) {
                list.setFixedCellWidth(1);
              }
            });
    final JLabel onlineHeading = OnlineUi.newHeading("Online");
    // a narrow window only counts them
    final JLabel onlineCount = OnlineUi.newQuietText("");
    onlineCount.setIcon(OnlineUi.newIcon(Glyph.PERSON, 18));
    onlineCount.setHorizontalTextPosition(SwingConstants.CENTER);
    onlineCount.setVerticalTextPosition(SwingConstants.BOTTOM);
    chat.addChatListener(
        participants ->
            SwingUtilities.invokeLater(
                () -> {
                  // in the capitals of every heading
                  onlineHeading.setText(
                      ("Online · " + participants.size()).toUpperCase(Locale.ROOT));
                  onlineCount.setText(String.valueOf(participants.size()));
                  onlineCount.setToolTipText(participants.size() + " players online");
                }));
    final JPanel online = new JPanel(new BorderLayout());
    online.add(onlineHeading, BorderLayout.NORTH);
    online.add(players, BorderLayout.CENTER);
    final JPanel compactOnline = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 12));
    compactOnline.add(onlineCount);

    games =
        new LobbyGamePanel(
            frame,
            loginResult,
            new LobbyGameTableModel(loginResult.isModerator(), gameListingModel),
            gameListingModel);

    setLayout(new BorderLayout());
    // the bar reaches the window edges, as on every screen
    add(newBar(frame), BorderLayout.NORTH);
    add(new WarRoom(chats, games.board(), online, compactOnline), BorderLayout.CENTER);
  }

  private void searched() {
    games.search(search.getText());
  }

  /** The scroll panes of game-core's chat panels, to give them the look of the online screens. */
  private static Stream<JScrollPane> scrollPanesOf(final JComponent panel) {
    return Stream.of(panel.getComponents())
        .filter(JScrollPane.class::isInstance)
        .map(JScrollPane.class::cast);
  }

  /** Counts the messages of the others on the chat's tab while the player does not see them. */
  private static void countNewMessages(final Chat chat, final Tab lobbyTab) {
    chat.addChatListener(
        new ChatMessageListener() {
          @Override
          public void messageReceived(final UserName fromPlayer, final String chatMessage) {
            if (!fromPlayer.equals(chat.getLocalUserName())) {
              SwingUtilities.invokeLater(lobbyTab::messageArrived);
            }
          }

          @Override
          public void eventReceived(final String eventText) {
            // not a message to read
          }

          @Override
          public void slapped(final UserName from) {
            SwingUtilities.invokeLater(lobbyTab::messageArrived);
          }

          @Override
          public void playerJoined(final String message) {
            // not a message to read
          }

          @Override
          public void playerLeft(final String message) {
            // not a message to read
          }
        });
  }

  /**
   * The bar of every screen: the link back to the main menu and the title on the left, the areas
   * and the search after them, on the right Host game and the player's letter with the lobby menu.
   */
  private JComponent newBar(final JFrame frame) {
    final var loginResult = lobbyModel.getLoginResult();
    final JButton host =
        new JButtonBuilder("Host game")
            .toolTip("Hosts a game in a window of its own; players in the lobby can join it.")
            .actionListener(games::hostGame)
            .build();
    host.setIcon(OnlineUi.newIcon(Glyph.PLUS, 18));
    LookAndFeel.setPrimaryButtonStyle(host);

    final String signedInAs =
        "Signed in as "
            + loginResult.getUsername()
            + (loginResult.isAnonymousLogin() ? "  ·  guest" : "")
            + (loginResult.isModerator() ? "  ·  moderator" : "");
    final JPopupMenu lobbyMenu =
        LobbyMenu.newPopupMenu(frame, loginResult, lobbyModel.getConnection());
    final String name = loginResult.getUsername().getValue();
    final JButton account =
        WarRoom.newAccountButton(
            OnlineUi.newLetterAvatar(name, AVATAR_SIZE), name, signedInAs, lobbyMenu);

    final JPanel actions = new JPanel(new FlowLayout(FlowLayout.TRAILING, 8, 0));
    actions.setOpaque(false);
    Stream.of(host, account).forEach(actions::add);
    WarRoom.shortenWhenNarrow(this, account);
    // leaving ends the connection and shows the main menu, as the Leave lobby button did
    final BackBar bar =
        new BackBar(MetaSetupPanel.getMainMenuTitle(), TITLE, session::leave, actions);
    bar.add(WarRoom.newBarMiddle(search), BorderLayout.CENTER);
    return bar;
  }

  @Override
  public void addNotify() {
    super.addNotify();
    SwingUtilities.invokeLater(chatMessagePanel::requestFocusInWindow);
  }

  private void leave() {
    session.leave();
  }

  @Override
  public boolean isFullWindow() {
    return true;
  }

  @Override
  public boolean canGameStart() {
    return false;
  }

  @Override
  public List<Action> getUserActions() {
    return List.of();
  }

  @Override
  public boolean isCancelButtonVisible() {
    return false;
  }

  @Override
  public String getScreenTitle() {
    return TITLE;
  }

  /** Another screen replaces the lobby, eg after a game ended: disconnects. */
  @Override
  public void cancel() {
    session.disconnect();
  }

  @Override
  public Optional<ILauncher> getLauncher() {
    throw new UnsupportedOperationException();
  }

  @Override
  public void postStartGame() {
    // nothing to do
  }
}
