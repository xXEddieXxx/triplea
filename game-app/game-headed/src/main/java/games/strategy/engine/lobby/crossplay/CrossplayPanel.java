package games.strategy.engine.lobby.crossplay;

import com.google.common.annotations.VisibleForTesting;
import games.strategy.engine.framework.lookandfeel.LookAndFeel;
import games.strategy.engine.framework.startup.launcher.ILauncher;
import games.strategy.engine.framework.startup.ui.MetaSetupPanel;
import games.strategy.engine.framework.startup.ui.SetupPanel;
import games.strategy.engine.framework.ui.BackBar;
import games.strategy.engine.lobby.client.ui.CardList;
import games.strategy.engine.lobby.crossplay.CrossplayBrowser.Lists;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.GridBagLayout;
import java.io.Serial;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import javax.annotation.Nullable;
import javax.swing.Action;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import lombok.extern.slf4j.Slf4j;
import org.triplea.swing.JButtonBuilder;
import org.triplea.swing.jpanel.GridBagConstraintsBuilder;
import org.triplea.swing.jpanel.GridBagConstraintsFill;

/**
 * Cross-platform play as a screen of the main window: the player signs in with the account of the
 * TripleA Mobile app on its server and sees what the app's Online screen shows ({@link
 * CrossplayBrowser}), read again every few seconds. A first step: the games run on the server, and
 * taking a seat and playing a turn is only possible in the app so far.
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
  private static final int REFRESH_MILLIS = 15_000;

  private final transient CrossplayClient client;
  private final CrossplayBrowser browser;
  private final CardLayout pages = new CardLayout();
  private final JPanel content = new JPanel(pages);
  private final JTextField username = new JTextField(22);
  private final JPasswordField password = new JPasswordField(22);
  private final JButton logIn = new JButtonBuilder("Log in").actionListener(this::logIn).build();
  private final JLabel signInMessage = new JLabel(" ");
  private final JLabel signedInAs = BackBar.newNote("");
  private final JButton logOut = new JButtonBuilder("Log out").actionListener(this::logOut).build();
  private final JLabel loadMessage = new JLabel(" ");
  private final Timer refreshTimer = new Timer(REFRESH_MILLIS, e -> refresh());
  private transient @Nullable CrossplaySession session;
  private boolean loading;
  // another screen replaced this one; a sign-in that returns now is ended at once
  private boolean closed;

  /**
   * @param leave Shows the main menu.
   */
  public CrossplayPanel(final Runnable leave) {
    this(
        CrossplayClient.newClient(URI.create(System.getProperty(SERVER_PROPERTY, DEFAULT_SERVER))),
        leave,
        CardList::installedMapPictures);
  }

  @VisibleForTesting
  CrossplayPanel(
      final CrossplayClient client,
      final Runnable leave,
      final Supplier<Map<String, String>> mapPictures) {
    this.client = client;
    // they show what the server answers: never read as HTML
    signInMessage.putClientProperty("html.disable", Boolean.TRUE);
    loadMessage.putClientProperty("html.disable", Boolean.TRUE);
    browser = new CrossplayBrowser(mapPictures);
    final JPanel online = new JPanel(new BorderLayout(0, 8));
    online.setBorder(BorderFactory.createEmptyBorder(12, 20, 12, 20));
    online.add(browser, BorderLayout.CENTER);
    loadMessage.setForeground(LookAndFeel.getSecondaryTextColor());
    online.add(loadMessage, BorderLayout.SOUTH);
    content.add(newSignInForm(), SIGN_IN);
    content.add(online, ONLINE);

    setLayout(new BorderLayout());
    // the bar reaches the window edges, as on every screen
    add(newBar(leave), BorderLayout.NORTH);
    add(content, BorderLayout.CENTER);
    showSignIn("");
  }

  /** The bar of every screen; on its right who is signed in and the way to sign out. */
  private JComponent newBar(final Runnable leave) {
    signedInAs.putClientProperty("html.disable", Boolean.TRUE);
    final JPanel actions = new JPanel(new GridBagLayout());
    actions.setOpaque(false);
    actions.add(signedInAs, new GridBagConstraintsBuilder(0, 0).build());
    actions.add(logOut, new GridBagConstraintsBuilder(1, 0).insets(0, 8, 0, 0).build());
    // the main menu replaces this screen, which signs out (cancel)
    return new BackBar(MetaSetupPanel.getMainMenuTitle(), TITLE, leave, actions);
  }

  /** As the mobile app asks: name and password; accounts are made in the app. */
  private JComponent newSignInForm() {
    username.addActionListener(e -> password.requestFocusInWindow());
    password.addActionListener(e -> logIn());
    LookAndFeel.setPrimaryButtonStyle(logIn);
    final List<JComponent> rows =
        List.of(
            LookAndFeel.newSectionLabel("TripleA Mobile account"),
            newNote(
                "<html><div style='width:300px'>See the lobby, your games and your friends of the"
                    + " TripleA Mobile server. Playing a turn from the desktop is not possible yet."
                    + "</div></html>"),
            new JLabel("Username"),
            username,
            new JLabel("Password"),
            password,
            signInMessage,
            logIn,
            newNote("No account yet? Create one in the TripleA Mobile app."));
    final JPanel form = new JPanel(new GridBagLayout());
    IntStream.range(0, rows.size())
        .forEach(
            row ->
                form.add(
                    rows.get(row),
                    new GridBagConstraintsBuilder(0, row)
                        .fill(GridBagConstraintsFill.HORIZONTAL)
                        // more room above a field's label than between the label and its field
                        .insets(rows.get(row) instanceof JLabel ? 14 : 4, 0, 0, 0)
                        .build()));
    // centered in the window
    final JPanel page = new JPanel(new GridBagLayout());
    page.add(form);
    return page;
  }

  private static JLabel newNote(final String text) {
    final JLabel note = new JLabel(text);
    note.setForeground(LookAndFeel.getSecondaryTextColor());
    return note;
  }

  private void logIn() {
    if (!logIn.isEnabled()) {
      // Enter in the password field while a sign-in runs: one sign-in at a time
      return;
    }
    final String name = username.getText().strip();
    final String secret = new String(password.getPassword());
    if (name.isEmpty() || secret.isEmpty()) {
      signInMessage.setText("Enter your username and your password.");
      return;
    }
    logIn.setEnabled(false);
    signInMessage.setText("Signing in...");
    CompletableFuture.supplyAsync(() -> CrossplaySession.login(client, name, secret))
        .whenComplete(
            (signedIn, error) ->
                SwingUtilities.invokeLater(
                    () -> {
                      logIn.setEnabled(true);
                      if (error != null) {
                        signInMessage.setText(CrossplaySession.describe(error));
                      } else if (closed) {
                        end(signedIn);
                      } else {
                        showOnline(signedIn);
                      }
                    }));
  }

  private void showOnline(final CrossplaySession signedIn) {
    session = signedIn;
    password.setText("");
    signedInAs.setText("Signed in as " + signedIn.getUsername());
    logOut.setVisible(true);
    loadMessage.setText("Loading...");
    // not the lists of the player signed in before
    browser.show(Lists.EMPTY, signedIn.getUsername());
    pages.show(content, ONLINE);
    refreshTimer.start();
    refresh();
  }

  /** Reads the lists again, in the background; one reading at a time. */
  private void refresh() {
    final CrossplaySession current = session;
    if (current == null || loading) {
      return;
    }
    loading = true;
    CompletableFuture.supplyAsync(
            () -> new Lists(current.games(), current.lobby(), current.friends()))
        .whenComplete(
            (lists, error) ->
                SwingUtilities.invokeLater(
                    () -> {
                      loading = false;
                      if (current != session) {
                        // signed out since; a player who signed in meanwhile waits for the lists
                        refresh();
                        return;
                      }
                      if (error == null) {
                        loadMessage.setText(" ");
                        browser.show(lists, current.getUsername());
                      } else if (CrossplaySession.isSignedOut(error)) {
                        signOut();
                        showSignIn("You were signed out. Log in again.");
                      } else {
                        // the lists read last stay
                        loadMessage.setText(CrossplaySession.describe(error) + " Trying again.");
                      }
                    }));
  }

  private void logOut() {
    signOut();
    showSignIn("");
  }

  private void signOut() {
    refreshTimer.stop();
    Optional.ofNullable(session).ifPresent(CrossplayPanel::end);
    session = null;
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
    signedInAs.setText("");
    logOut.setVisible(false);
    signInMessage.setText(message.isEmpty() ? " " : message);
    pages.show(content, SIGN_IN);
  }

  @Override
  public void addNotify() {
    super.addNotify();
    SwingUtilities.invokeLater(username::requestFocusInWindow);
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

  /** Another screen replaces this one, eg the main menu: signs out. */
  @Override
  public void cancel() {
    closed = true;
    signOut();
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
