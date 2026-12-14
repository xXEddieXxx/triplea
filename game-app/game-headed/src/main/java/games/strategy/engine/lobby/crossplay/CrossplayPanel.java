package games.strategy.engine.lobby.crossplay;

import com.google.common.annotations.VisibleForTesting;
import com.google.gson.JsonObject;
import games.strategy.engine.framework.lookandfeel.LookAndFeel;
import games.strategy.engine.framework.startup.launcher.ILauncher;
import games.strategy.engine.framework.startup.ui.MetaSetupPanel;
import games.strategy.engine.framework.startup.ui.SetupPanel;
import games.strategy.engine.framework.ui.BackBar;
import games.strategy.engine.lobby.crossplay.CrossplayBrowser.Lists;
import games.strategy.engine.lobby.ui.GameBoard;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.FlowLayout;
import java.io.Serial;
import java.net.URI;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import javax.swing.Action;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import lombok.extern.slf4j.Slf4j;

/**
 * Cross-platform play as a screen of the main window: the player signs in with the account of the
 * TripleA Mobile app on its server, or creates one ({@link CrossplaySignIn}), and then has what the
 * app's Online screens offer ({@link CrossplayBrowser}): the games, the lobby, friends, chat,
 * profiles. The lists are read again every few seconds and at once when the server says over the
 * socket ({@link CrossplaySocket}) that something changed. The games run on the server; playing a
 * turn is only possible in the app so far.
 */
@Slf4j
public final class CrossplayPanel extends SetupPanel {
  /** A system property with the address of another server than the public one, eg for tests. */
  private static final String SERVER_PROPERTY = "triplea.crossplay.uri";

  @Serial private static final long serialVersionUID = -6037291185440712683L;

  private static final String DEFAULT_SERVER = "https://play.triplea-mobile.de";
  private static final String TITLE = "Cross-platform";
  private static final String SIGN_IN = "signIn";
  private static final String ONLINE = "online";
  private static final String RESUMING = "resuming";
  private static final int REFRESH_MILLIS = 15_000;
  private static final int REFRESH_SOON_MILLIS = 1500;

  /**
   * Above the lists while nothing else is to say. The server counts a player with an open socket as
   * online: it sends the phone no notification and gives less time for decisions out of turn.
   */
  private static final String ONLINE_NOTE =
      "While this page is open you count as online: your phone gets no \"Your turn\" messages.";

  /**
   * What the socket sends when a list this screen shows changed on the server. What a broken
   * connection missed, the next regular reading brings.
   */
  private static final List<String> LIST_CHANGES =
      List.of("lobby_update", "friends_changed", "presence", "game_version");

  private final transient URI server;
  private final transient CrossplayClient client;
  private final transient Supplier<Map<String, String>> mapPictures;
  private final transient CrossplayMemory memory;
  private final transient Consumer<Path> viewSave;
  private final CrossplaySignIn signIn;
  private final CardLayout pages = new CardLayout();
  private final JPanel content = new JPanel(pages);
  private final JPanel online = new JPanel(new BorderLayout(0, 8));
  private final JPanel barActions = new JPanel(new FlowLayout(FlowLayout.TRAILING, 8, 0));
  private final JPanel barMiddle = new JPanel(new BorderLayout());
  private final JLabel loadMessage = new JLabel(" ");
  private final Timer refreshTimer = new Timer(REFRESH_MILLIS, e -> refreshRegularly());
  private final Timer refreshSoon = new Timer(REFRESH_SOON_MILLIS, e -> refresh());
  private transient @Nullable CrossplaySession session;
  private transient @Nullable CrossplaySocket socket;
  private @Nullable CrossplayBrowser browser;
  // above the lists while nothing is being read and nothing failed
  private String idleMessage = ONLINE_NOTE;
  private boolean loading;
  // something changed while the lists were being read: they are read once more
  private boolean readAgain;
  // the last lists read were not shown, as something changed meanwhile
  private boolean skippedLast;
  // another screen replaced this one; a sign-in that returns now is ended at once
  private boolean closed;

  /**
   * @param leave Shows the main menu.
   * @param viewSave Opens a save file on the game's board to look at, eg a game of the server.
   */
  public CrossplayPanel(final Runnable leave, final Consumer<Path> viewSave) {
    this(URI.create(System.getProperty(SERVER_PROPERTY, DEFAULT_SERVER)), leave, viewSave);
  }

  private CrossplayPanel(final URI server, final Runnable leave, final Consumer<Path> viewSave) {
    this(
        server,
        leave,
        GameBoard::installedMapPictures,
        CrossplayMemory.newClientSettings(server),
        viewSave);
  }

  @VisibleForTesting
  CrossplayPanel(
      final URI server,
      final Runnable leave,
      final Supplier<Map<String, String>> mapPictures,
      final CrossplayMemory memory,
      final Consumer<Path> viewSave) {
    this.server = server;
    client = CrossplayClient.newClient(server);
    this.mapPictures = mapPictures;
    this.memory = memory;
    this.viewSave = viewSave;
    signIn = new CrossplaySignIn(client, this::showOnline, memory::forgetRefreshToken);
    refreshSoon.setRepeats(false);
    // it shows what the server answers: never read as HTML
    loadMessage.putClientProperty("html.disable", Boolean.TRUE);
    loadMessage.setForeground(LookAndFeel.getSecondaryTextColor());
    loadMessage.setHorizontalAlignment(JLabel.CENTER);
    LookAndFeel.setSmallStyle(loadMessage);
    // above the lists, in sight whatever the page shows
    loadMessage.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));
    online.add(loadMessage, BorderLayout.NORTH);
    content.add(signIn, SIGN_IN);
    content.add(online, ONLINE);
    content.add(new JLabel("Signing in…", JLabel.CENTER), RESUMING);
    barActions.setOpaque(false);
    barMiddle.setOpaque(false);

    setLayout(new BorderLayout());
    // the bar reaches the window edges, as on every screen; the main menu replaces this screen,
    // which keeps the sign-in (cancel)
    final BackBar bar = new BackBar(MetaSetupPanel.getMainMenuTitle(), TITLE, leave, barActions);
    // between the title and the actions: the switch of the areas and the search, once signed in
    bar.add(barMiddle, BorderLayout.CENTER);
    add(bar, BorderLayout.NORTH);
    add(content, BorderLayout.CENTER);
    memory.refreshToken().ifPresentOrElse(this::resume, () -> showSignIn(""));
  }

  /** The player signed in before and did not log out: no form to fill in again. */
  private void resume(final String refreshToken) {
    // no form meanwhile: nothing typed into it can be lost, and no second sign-in can start
    pages.show(content, RESUMING);
    CompletableFuture.supplyAsync(() -> CrossplaySession.resume(client, refreshToken))
        .whenComplete(
            (resumed, error) ->
                SwingUtilities.invokeLater(
                    () -> {
                      if (error == null) {
                        // the kept token is used up: the new one is kept at once
                        resumed.keepSignedIn(memory::keepRefreshToken);
                        // the player left meanwhile: kept for the next visit, not held by a form
                        if (!closed) {
                          // through the form: a moderator may have ordered a new name meanwhile,
                          // which it asks for; else it goes on to the lists
                          pages.show(content, SIGN_IN);
                          signIn.enter(resumed);
                        }
                        return;
                      }
                      if (CrossplaySession.isSignedOut(error)
                          && memory.refreshToken().filter(refreshToken::equals).isPresent()) {
                        // the server ended it, eg after weeks or a new password on the phone;
                        // a newer token, eg of another visit, stays
                        memory.forgetRefreshToken();
                      }
                      // a sign-in shown meanwhile stays shown
                      if (!closed && session == null) {
                        showSignIn(
                            CrossplaySession.isSignedOut(error)
                                ? ""
                                // kept: the server may be back next time
                                : CrossplaySession.describe(error));
                      }
                    }));
  }

  private void showOnline(final CrossplaySession signedIn) {
    if (session != null) {
      // one more sign-in while one is shown, eg the kept one while the player typed a password
      end(signedIn);
      return;
    }
    signedIn.keepSignedIn(memory::keepRefreshToken);
    if (closed) {
      // a sign-in that came back after the player left: it is kept for the next visit
      return;
    }
    session = signedIn;
    final CrossplaySocket opened = new CrossplaySocket(server, signedIn);
    socket = opened;
    opened.addListener(this::received);
    final CrossplayBrowser shown =
        new CrossplayBrowser(
            signedIn, opened, mapPictures, memory, this::refresh, this::logOut, viewSave);
    browser = shown;
    online.add(shown, BorderLayout.CENTER);
    barActions.add(shown.newAccountActions());
    barActions.revalidate();
    barMiddle.add(shown.newBarMiddle());
    barMiddle.revalidate();
    loadMessage.setText("Loading...");
    pages.show(content, ONLINE);
    opened.connect();
    refreshTimer.start();
    refresh();
  }

  /** The server says over the socket that something changed, or that it will not talk to us. */
  @VisibleForTesting
  void received(final String type, final JsonObject message) {
    // a private message changes the unread count of a friend; the lobby's chat changes no list
    final boolean privateMessage =
        "chat_message".equals(type)
            && message.has("channel")
            && message.get("channel").getAsString().startsWith("dm:");
    if (LIST_CHANGES.contains(type) || privateMessage) {
      // a running game changes many times a second while an AI moves: one reading for all of it
      if (!refreshSoon.isRunning()) {
        refreshSoon.start();
      }
    } else if (CrossplaySocket.UPDATE_REQUIRED.equals(type)) {
      // stays until the player leaves: the socket does not connect again
      idleMessage =
          "The server needs a newer TripleA for chat and live updates; the lists still work.";
      loadMessage.setText(idleMessage);
    }
  }

  /** Every few seconds: also the moment to find out whether the socket is still alive. */
  private void refreshRegularly() {
    Optional.ofNullable(socket).ifPresent(CrossplaySocket::ping);
    refresh();
  }

  /** Reads the lists again, in the background; one reading at a time. */
  @VisibleForTesting
  void refresh() {
    final CrossplaySession current = session;
    if (current == null) {
      return;
    }
    if (loading) {
      readAgain = true;
      return;
    }
    loading = true;
    CompletableFuture.supplyAsync(
            () ->
                new Lists(
                    current.games(),
                    current.lobby(),
                    current.friends(),
                    current.call(CrossplayClient::activePlayers),
                    current.call(CrossplayClient::blocks)))
        .whenComplete(
            (lists, error) -> SwingUtilities.invokeLater(() -> listsRead(current, lists, error)));
  }

  private void listsRead(
      final CrossplaySession reader, final @Nullable Lists lists, final @Nullable Throwable error) {
    loading = false;
    final boolean again = readAgain;
    readAgain = false;
    if (reader != session) {
      // signed out since; a player who signed in meanwhile waits for the lists
      refresh();
    } else if (error == null) {
      loadMessage.setText(idleMessage);
      // read before a change, eg a seat the player just took: shown, the seat would be free again;
      // but only once in a row, or changes that never stop would never let the lists show
      if (again && !skippedLast) {
        skippedLast = true;
        refresh();
      } else {
        skippedLast = false;
        Optional.ofNullable(browser).ifPresent(shown -> shown.show(lists));
        if (again) {
          refresh();
        }
      }
    } else if (CrossplaySession.isSignedOut(error)) {
      reader.stopKeeping();
      memory.forgetRefreshToken();
      leaveSession();
      showSignIn(CrossplaySession.SIGNED_OUT);
    } else {
      // the lists read last stay
      loadMessage.setText(CrossplaySession.describe(error) + " Trying again.");
      if (again) {
        refresh();
      }
    }
  }

  /**
   * The player's own doing: Log out, or a window of the browser, eg the account's deletion. The
   * sign-in ends on the server and is forgotten here.
   */
  @VisibleForTesting
  void logOut() {
    // a trade still under way must not keep the sign-in again
    Optional.ofNullable(session).ifPresent(CrossplaySession::stopKeeping);
    memory.forgetRefreshToken();
    Optional.ofNullable(session).ifPresent(CrossplayPanel::end);
    leaveSession();
    showSignIn("");
  }

  /** Stops showing the signed-in player; the sign-in itself stays, eg for the next visit. */
  private void leaveSession() {
    refreshTimer.stop();
    refreshSoon.stop();
    idleMessage = ONLINE_NOTE;
    skippedLast = false;
    Optional.ofNullable(socket).ifPresent(CrossplaySocket::close);
    socket = null;
    session = null;
    Optional.ofNullable(browser)
        .ifPresent(
            shown -> {
              shown.close();
              online.remove(shown);
            });
    browser = null;
    barActions.removeAll();
    barActions.revalidate();
    barActions.repaint();
    barMiddle.removeAll();
    barMiddle.revalidate();
    barMiddle.repaint();
  }

  /** Tells the server that the sign-in is over; it also ends on its own after some weeks. */
  private static void end(final CrossplaySession ended) {
    CompletableFuture.runAsync(ended::logout)
        .exceptionally(
            error -> {
              log.info("Could not sign out of the cross-platform server", error);
              return null;
            });
  }

  private void showSignIn(final String message) {
    signIn.showLogIn(message);
    pages.show(content, SIGN_IN);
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

  /** Another screen replaces this one, eg the main menu: the player stays signed in. */
  @Override
  public void cancel() {
    closed = true;
    leaveSession();
    // also ends a sign-in that the form still holds, waiting for a new name
    signIn.showLogIn("");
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
