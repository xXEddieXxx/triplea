package games.strategy.engine.lobby.client.login;

import com.google.common.annotations.VisibleForTesting;
import games.strategy.engine.framework.lookandfeel.LookAndFeel;
import games.strategy.engine.framework.startup.launcher.ILauncher;
import games.strategy.engine.framework.startup.ui.MetaSetupPanel;
import games.strategy.engine.framework.startup.ui.SetupPanel;
import games.strategy.engine.framework.ui.BackBar;
import games.strategy.triplea.settings.ClientSetting;
import java.awt.BorderLayout;
import java.awt.GridBagLayout;
import java.io.Serial;
import java.net.URI;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import javax.annotation.Nullable;
import javax.swing.Action;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.triplea.domain.data.ApiKey;
import org.triplea.domain.data.PlayerEmailValidation;
import org.triplea.domain.data.UserName;
import org.triplea.http.client.forgot.password.ForgotPasswordClient;
import org.triplea.http.client.forgot.password.ForgotPasswordRequest;
import org.triplea.http.client.lobby.LobbyConstants;
import org.triplea.http.client.lobby.login.LobbyLoginClient;
import org.triplea.http.client.lobby.login.LobbyLoginResponse;
import org.triplea.http.client.lobby.user.account.UserAccountClient;
import org.triplea.java.Sha512Hasher;
import org.triplea.swing.JButtonBuilder;
import org.triplea.swing.jpanel.GridBagConstraintsBuilder;
import org.triplea.swing.jpanel.GridBagConstraintsFill;

/**
 * Signing in to the lobby as a screen of the main window, laid out as the cross-platform sign-in:
 * below the {@link BackBar} back to the main menu one form at a time in a centered column, and one
 * request at a time, whose answer shows above the button. Log in with the account (the name and,
 * with "Remember password", the password kept from the last time), play as a guest with a name
 * only, create an account, or have a temporary password mailed; a log-in with a temporary password
 * asks for a new one before the lobby opens. Password fields are emptied with every change of the
 * form; the lobby gets their hash only.
 */
@Slf4j
public final class LobbyLogin extends SetupPanel {
  @Serial private static final long serialVersionUID = -5520961932046712337L;

  private static final String TITLE = "Lobby";
  private static final int COLUMN_WIDTH = 360;

  /** At least as long as the lobby asks, and as a new account's had to be so far. */
  private static final int NEW_PASSWORD_MIN_LENGTH = 5;

  private static final String UNREACHABLE =
      "The lobby cannot be reached. Check your connection or try again later.";

  private final transient LobbyLoginClient loginClient;
  private final transient ForgotPasswordClient forgotPasswordClient;
  private final transient Function<ApiKey, UserAccountClient> accounts;
  private final transient Consumer<LoginResult> signedIn;
  private final JLabel intro = newNote("");
  private final JLabel usernameLabel = new JLabel();
  private final JTextField username = new JTextField();
  private final JLabel emailLabel = new JLabel("E-mail");
  private final JTextField email = new JTextField();
  private final JLabel passwordLabel = new JLabel();
  private final JPasswordField password = new JPasswordField();
  private final JLabel passwordAgainLabel = new JLabel("Password again");
  private final JPasswordField passwordAgain = new JPasswordField();
  private final JCheckBox rememberPassword = new JCheckBox("Remember password");
  private final JLabel message = new JLabel(" ");
  private final JButton submit = new JButtonBuilder("Log in").actionListener(this::submit).build();
  private final JButton toGuest = newLink("Play as guest", () -> showForm(Form.GUEST));
  private final JButton toForgot = newLink("Forgot password?", () -> showForm(Form.FORGOT));
  private final JButton toRegister = newLink("Create an account", () -> showForm(Form.REGISTER));
  private final JButton toLogIn = newLink("Back to log in", () -> showLogIn(" "));
  // the temporary password still works for now: the lobby opens and the account menu changes it
  private final JButton later = newLink("Later", this::enterWithoutNewPassword);
  private Form form = Form.LOG_IN;
  // logged in with a temporary password, waiting for the new one
  private transient @Nullable LoginResult changingPassword;
  // another screen replaced this one: an answer that comes now opens no lobby
  private boolean closed;

  /** The forms, each with its words; a field without a label is not part of the form. */
  @AllArgsConstructor
  private enum Form {
    LOG_IN(
        "Log in with your lobby account, or play as a guest without one.",
        "Username",
        "Password",
        "Log in"),
    GUEST(
        "Play without an account: choose the name the others see. A name that belongs to an"
            + " account needs its password.",
        "Name",
        "",
        "Play as guest"),
    REGISTER(
        "Your own account keeps your name for you; a forgotten password can be mailed to you.",
        "Username",
        "Password (" + NEW_PASSWORD_MIN_LENGTH + "+ characters)",
        "Create account"),
    FORGOT(
        "We'll mail a temporary password to the account's e-mail address. Log in with it and"
            + " choose a new one.",
        "Username",
        "",
        "Send temporary password"),
    NEW_PASSWORD(
        "You logged in with a temporary password. Choose a new one.",
        "",
        "New password (" + NEW_PASSWORD_MIN_LENGTH + "+ characters)",
        "Set password");

    private final String intro;
    private final String usernameLabel;
    private final String passwordLabel;
    private final String button;
  }

  /**
   * The sign-in of the lobby of the settings.
   *
   * @param signedIn Runs on the event thread with the player who signed in, eg to show the lobby.
   * @param leave Shows the main menu.
   */
  public LobbyLogin(final Consumer<LoginResult> signedIn, final Runnable leave) {
    this(ClientSetting.lobbyUri.getValueOrThrow(), signedIn, leave);
  }

  private LobbyLogin(final URI lobby, final Consumer<LoginResult> signedIn, final Runnable leave) {
    this(
        LobbyLoginClient.newClient(lobby),
        ForgotPasswordClient.newClient(lobby),
        apiKey -> UserAccountClient.newClient(lobby, apiKey),
        signedIn,
        leave);
  }

  @VisibleForTesting
  LobbyLogin(
      final LobbyLoginClient loginClient,
      final ForgotPasswordClient forgotPasswordClient,
      final Function<ApiKey, UserAccountClient> accounts,
      final Consumer<LoginResult> signedIn,
      final Runnable leave) {
    this.loginClient = loginClient;
    this.forgotPasswordClient = forgotPasswordClient;
    this.accounts = accounts;
    this.signedIn = signedIn;
    // it shows what the lobby answers: never read as HTML
    message.putClientProperty("html.disable", Boolean.TRUE);
    LookAndFeel.setPrimaryButtonStyle(submit);
    username.addActionListener(
        e -> {
          if (email.isVisible()) {
            email.requestFocusInWindow();
          } else if (password.isVisible()) {
            password.requestFocusInWindow();
          } else {
            submit();
          }
        });
    Stream.of(email, password, passwordAgain)
        .forEach(field -> field.addActionListener(e -> submit()));

    setLayout(new BorderLayout());
    add(new BackBar(MetaSetupPanel.getMainMenuTitle(), TITLE, leave), BorderLayout.NORTH);
    // centers the column in the window
    final JPanel centre = new JPanel(new GridBagLayout());
    centre.add(newColumn());
    add(centre, BorderLayout.CENTER);

    // the account of the last time; a guest starts as a guest again
    username.setText(ClientSetting.lobbyLoginName.getValue().map(String::valueOf).orElse(""));
    showForm(ClientSetting.loginAnonymously.getValue().orElse(false) ? Form.GUEST : Form.LOG_IN);
  }

  /** Every row of every form; a form shows its own. */
  private JComponent newColumn() {
    final List<JComponent> rows =
        List.of(
            LookAndFeel.newSectionLabel("TripleA lobby account"),
            intro,
            usernameLabel,
            username,
            emailLabel,
            email,
            passwordLabel,
            password,
            passwordAgainLabel,
            passwordAgain,
            rememberPassword,
            message,
            submit,
            toGuest,
            toForgot,
            toRegister,
            toLogIn,
            later);
    final JPanel column = new JPanel(new GridBagLayout());
    IntStream.range(0, rows.size())
        .forEach(
            row ->
                column.add(
                    rows.get(row),
                    new GridBagConstraintsBuilder(0, row)
                        .fill(GridBagConstraintsFill.HORIZONTAL)
                        // more room above a field's label than between the label and its field
                        .insets(rows.get(row) instanceof JLabel ? 14 : 4, 0, 0, 0)
                        .build()));
    // the same width for every form, whatever its rows ask for
    column.add(
        Box.createHorizontalStrut(COLUMN_WIDTH),
        new GridBagConstraintsBuilder(0, rows.size()).build());
    return column;
  }

  /** Back to the log-in form with this message above the button. */
  private void showLogIn(final String text) {
    showForm(Form.LOG_IN);
    message.setText(text);
  }

  /**
   * Every form starts with the name typed last; the log-in also with the password kept, if the
   * player keeps it, the others with no password.
   */
  private void showForm(final Form next) {
    form = next;
    Stream.of(email, password, passwordAgain).forEach(field -> field.setText(""));
    final boolean remembering = ClientSetting.rememberLoginPassword.getValue().orElse(false);
    rememberPassword.setSelected(remembering);
    if (form == Form.LOG_IN && remembering) {
      password.setText(ClientSetting.lobbySavedPassword.getValue().map(String::valueOf).orElse(""));
    }
    message.setText(" ");
    intro.setText(wrapped(form.intro));
    usernameLabel.setText(form.usernameLabel);
    passwordLabel.setText(form.passwordLabel);
    submit.setText(form.button);
    showIf(!form.usernameLabel.isEmpty(), usernameLabel, username);
    showIf(form == Form.REGISTER || form == Form.FORGOT, emailLabel, email);
    showIf(!form.passwordLabel.isEmpty(), passwordLabel, password);
    showIf(form == Form.REGISTER || form == Form.NEW_PASSWORD, passwordAgainLabel, passwordAgain);
    showIf(form == Form.LOG_IN || form == Form.NEW_PASSWORD, rememberPassword);
    showIf(form == Form.LOG_IN, toGuest, toForgot, toRegister);
    showIf(form == Form.GUEST || form == Form.REGISTER || form == Form.FORGOT, toLogIn);
    // a first visit starts as a guest, with no log-in to go back to
    toLogIn.setText(form == Form.GUEST ? "Log in with an account" : "Back to log in");
    showIf(form == Form.NEW_PASSWORD, later);
    (form == Form.NEW_PASSWORD ? password : username).requestFocusInWindow();
  }

  private static void showIf(final boolean shown, final JComponent... components) {
    Stream.of(components).forEach(component -> component.setVisible(shown));
  }

  /** The main button, or Enter in a field. */
  private void submit() {
    if (!submit.isEnabled()) {
      // Enter in a field while a request runs: one request at a time
      return;
    }
    switch (form) {
      case GUEST -> playAsGuest();
      case REGISTER -> register();
      case FORGOT -> sendTemporaryPassword();
      case NEW_PASSWORD -> setNewPassword();
      default -> logIn();
    }
  }

  private void logIn() {
    final String name = username.getText().strip();
    final char[] secret = password.getPassword();
    final Optional<String> invalid =
        UserName.validate(name)
            .or(() -> secret.length == 0 ? Optional.of("Enter your password.") : Optional.empty())
            .or(
                () ->
                    secret.length < LobbyConstants.PASSWORD_MIN_LENGTH
                        ? Optional.of(
                            "A password has at least "
                                + LobbyConstants.PASSWORD_MIN_LENGTH
                                + " characters.")
                        : Optional.empty());
    if (invalid.isPresent()) {
      message.setText(invalid.get());
      return;
    }
    final boolean remember = rememberPassword.isSelected();
    request(
        () -> loginClient.login(name, Sha512Hasher.hashPasswordWithSalt(new String(secret))),
        response -> {
          if (response.getFailReason() == null) {
            rememberPassword(remember, secret);
          }
          loggedIn(name, false, response);
        });
  }

  /** Keeps the password that worked for the next time, or forgets the kept one. */
  private static void rememberPassword(final boolean remember, final char[] secret) {
    ClientSetting.rememberLoginPassword.setValue(remember);
    if (remember) {
      ClientSetting.lobbySavedPassword.setValueAndFlush(secret);
    } else {
      ClientSetting.lobbySavedPassword.resetValue();
      ClientSetting.flush();
    }
    Arrays.fill(secret, '\0');
  }

  /** A guest logs in with a name and no password. */
  private void playAsGuest() {
    final String name = username.getText().strip();
    final Optional<String> invalid = UserName.validate(name);
    if (invalid.isPresent()) {
      message.setText(invalid.get());
      return;
    }
    request(() -> loginClient.login(name, ""), response -> loggedIn(name, true, response));
  }

  /**
   * Sends a request in the background; its answer comes back on the event thread, and what went
   * wrong shows above the button. No button works meanwhile.
   */
  private <T> void request(final Supplier<T> call, final Consumer<T> answered) {
    setButtonsEnabled(false);
    message.setText("One moment...");
    CompletableFuture.supplyAsync(call)
        .whenComplete(
            (answer, error) ->
                SwingUtilities.invokeLater(
                    () -> {
                      setButtonsEnabled(true);
                      if (error == null) {
                        message.setText(" ");
                        answered.accept(answer);
                      } else {
                        // said on the page: no error dialog on top
                        log.info("No answer from the lobby", error);
                        message.setText(UNREACHABLE);
                      }
                    }));
  }

  private void setButtonsEnabled(final boolean enabled) {
    Stream.of(submit, toGuest, toForgot, toRegister, toLogIn, later)
        .forEach(button -> button.setEnabled(enabled));
  }

  /**
   * The lobby's answer to a log-in: why it refused, or the player, who goes to the lobby or first
   * chooses a new password.
   */
  private void loggedIn(final String name, final boolean guest, final LobbyLoginResponse response) {
    if (response.getFailReason() != null) {
      message.setText(response.getFailReason());
      return;
    }
    ClientSetting.lobbyLoginName.setValue(name.toCharArray());
    ClientSetting.loginAnonymously.setValueAndFlush(guest);
    final LoginResult result =
        LoginResult.builder()
            .anonymousLogin(guest)
            .username(UserName.of(name))
            .apiKey(ApiKey.of(response.getApiKey()))
            .moderator(response.isModerator())
            .passwordChangeRequired(response.isPasswordChangeRequired())
            .loginMessage(response.getLobbyMessage())
            .build();
    if (result.isPasswordChangeRequired()) {
      changingPassword = result;
      showForm(Form.NEW_PASSWORD);
    } else {
      enter(result);
    }
  }

  private void enter(final LoginResult result) {
    changingPassword = null;
    if (!closed) {
      signedIn.accept(result);
    }
  }

  private void enterWithoutNewPassword() {
    Optional.ofNullable(changingPassword).ifPresent(this::enter);
  }

  private void register() {
    final String name = username.getText().strip();
    final String address = email.getText().strip();
    final char[] secret = password.getPassword();
    final Optional<String> invalid =
        UserName.validate(name)
            .or(
                () ->
                    PlayerEmailValidation.isValid(address)
                        ? Optional.empty()
                        : Optional.of("Enter a valid e-mail address."))
            .or(() -> newPasswordProblem(secret));
    if (invalid.isPresent()) {
      message.setText(invalid.get());
      return;
    }
    final String hash = Sha512Hasher.hashPasswordWithSalt(new String(secret));
    request(
        () -> loginClient.createAccount(name, address, hash),
        created -> {
          if (created.isSuccess()) {
            request(
                () -> loginClient.login(name, hash), response -> loggedIn(name, false, response));
          } else {
            message.setText(created.getErrorMessage());
          }
        });
  }

  /** Why the new password in both fields is not one, if it is not. */
  private Optional<String> newPasswordProblem(final char[] secret) {
    if (!Arrays.equals(secret, passwordAgain.getPassword())) {
      return Optional.of("The two passwords are not the same.");
    }
    return secret.length < NEW_PASSWORD_MIN_LENGTH
        ? Optional.of("A password has at least " + NEW_PASSWORD_MIN_LENGTH + " characters.")
        : Optional.empty();
  }

  /** The lobby says itself whether it sent the mail: its answer shows on the log-in form. */
  private void sendTemporaryPassword() {
    final String name = username.getText().strip();
    final String address = email.getText().strip();
    final Optional<String> invalid =
        UserName.validate(name)
            .or(
                () ->
                    PlayerEmailValidation.isValid(address)
                        ? Optional.empty()
                        : Optional.of("Enter the account's e-mail address."));
    if (invalid.isPresent()) {
      message.setText(invalid.get());
      return;
    }
    request(
        () ->
            forgotPasswordClient
                .sendForgotPasswordRequest(
                    ForgotPasswordRequest.builder().username(name).email(address).build())
                .getResponseMessage(),
        this::showLogIn);
  }

  private void setNewPassword() {
    final char[] secret = password.getPassword();
    final Optional<String> invalid = newPasswordProblem(secret);
    final LoginResult result = changingPassword;
    if (invalid.isPresent() || result == null) {
      invalid.ifPresent(message::setText);
      return;
    }
    final boolean remember = rememberPassword.isSelected();
    request(
        () -> {
          accounts
              .apply(result.getApiKey())
              .changePassword(Sha512Hasher.hashPasswordWithSalt(new String(secret)));
          return result;
        },
        changed -> {
          rememberPassword(remember, secret);
          enter(changed);
        });
  }

  @Override
  public void addNotify() {
    super.addNotify();
    SwingUtilities.invokeLater(
        () ->
            (form == Form.LOG_IN && !username.getText().isEmpty() ? password : username)
                .requestFocusInWindow());
  }

  /** A link between the forms: a quiet button. */
  private static JButton newLink(final String text, final Runnable action) {
    final JButton link = new JButtonBuilder(text).actionListener(action).build();
    LookAndFeel.setBorderlessButtonStyle(link);
    return link;
  }

  private static JLabel newNote(final String text) {
    final JLabel note = new JLabel(text);
    note.setForeground(LookAndFeel.getSecondaryTextColor());
    return note;
  }

  /** Our own words only, never the lobby's: wrapped as HTML inside the column. */
  private static String wrapped(final String text) {
    return "<html><div style='width:260px'>" + text + "</div></html>";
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

  /** Another screen replaced this one: a sign-in still running opens no lobby. */
  @Override
  public void cancel() {
    closed = true;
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
