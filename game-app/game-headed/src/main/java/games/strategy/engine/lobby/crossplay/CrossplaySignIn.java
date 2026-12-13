package games.strategy.engine.lobby.crossplay;

import games.strategy.engine.framework.lookandfeel.LookAndFeel;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Login;
import games.strategy.engine.lobby.crossplay.CrossplayClient.PasswordReset;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Registration;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Username;
import java.awt.GridBagLayout;
import java.io.Serial;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import javax.annotation.Nullable;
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
import org.triplea.swing.JButtonBuilder;
import org.triplea.swing.jpanel.GridBagConstraintsBuilder;
import org.triplea.swing.jpanel.GridBagConstraintsFill;

/**
 * The sign-in of the cross-platform page, with the forms and the words of the TripleA Mobile app:
 * log in, create an account, set a new password with a mailed code (only on a server that sends
 * mail) and, for a player whose name the moderators reset, choose a new name before anything else.
 * One form at a time in a centered column, and one request at a time. Passwords are read from their
 * fields for the request only and the fields are emptied with every change of the form.
 */
final class CrossplaySignIn extends JPanel {
  @Serial private static final long serialVersionUID = 4821093355172064417L;

  private static final int COLUMN_WIDTH = 360;

  private final transient CrossplayClient client;
  private final transient Consumer<CrossplaySession> signedIn;
  private final transient Runnable ended;
  private final JLabel intro = newNote("");
  private final JLabel usernameLabel = new JLabel();
  private final JTextField username = new JTextField();
  private final JLabel codeLabel = new JLabel("6-digit code");
  private final JTextField code = new JTextField();
  private final JLabel passwordLabel = new JLabel();
  private final JPasswordField password = new JPasswordField();
  private final JLabel passwordAgainLabel = new JLabel("Password again");
  private final JPasswordField passwordAgain = new JPasswordField();
  private final JLabel emailLabel = new JLabel("E-mail (optional, for a password reset)");
  private final JTextField email = new JTextField();
  private final JCheckBox adult = new JCheckBox("I am 16 or older");
  private final JCheckBox acceptTerms = new JCheckBox("I accept the terms of use and the rules.");
  private final JLabel termsNote =
      newNote(
          wrapped(
              "The privacy policy says what we store. You can read all three in the TripleA"
                  + " Mobile app."));
  private final JLabel message = new JLabel(" ");
  private final JButton submit = new JButtonBuilder("Log in").actionListener(this::submit).build();
  private final JButton toForgot = newLink("Forgot password?", () -> showForm(Form.FORGOT));
  private final JButton toRegister = newLink("Create an account", () -> showForm(Form.REGISTER));
  private final JButton newCode = newLink("Send a new code", () -> showForm(Form.FORGOT));
  private final JButton toLogIn = newLink("Back to log in", () -> showLogIn(""));
  // not taking a new name
  private final JButton logOut = newLink("Log out", () -> showLogIn(""));
  private Form form = Form.LOG_IN;
  // whether the server sends mail: without it no e-mail address and no forgotten password
  private boolean mailOn;
  // signed in, but the server lets them do nothing before they took a new name
  private transient @Nullable CrossplaySession renaming;

  /** The forms, each with its words; a field without a label is not part of the form. */
  @AllArgsConstructor
  private enum Form {
    LOG_IN(
        "Log in with your account of the TripleA Mobile app, or create one here.",
        "Username",
        "Password",
        "Log in"),
    REGISTER(
        "New here? One account is for the desktop and for the TripleA Mobile app.",
        "Username",
        "Password (8+ characters)",
        "Register"),
    FORGOT(
        "We'll mail a 6-digit code. The code goes to the account's confirmed e-mail address."
            + " Without one, the password cannot be reset.",
        "Username or e-mail",
        "",
        "Send code"),
    RESET(
        "Check your mail · the code is valid 15 min.",
        "",
        "New password (8+ characters)",
        "Set password and log in"),
    RENAME("A moderator reset your name. Please choose a new one.", "New username", "", "Continue");

    private final String intro;
    private final String usernameLabel;
    private final String passwordLabel;
    private final String button;
  }

  /**
   * @param signedIn Runs on the event thread with the session of a player who may use the server
   *     (no rename pending).
   * @param ended Runs when the form ends a sign-in that waited for its new name, eg its Log out: a
   *     kept sign-in of it is of no use any more.
   */
  CrossplaySignIn(
      final CrossplayClient client,
      final Consumer<CrossplaySession> signedIn,
      final Runnable ended) {
    // centers the column in the window
    super(new GridBagLayout());
    this.client = client;
    this.signedIn = signedIn;
    this.ended = ended;
    // it shows what the server answers: never read as HTML
    message.putClientProperty("html.disable", Boolean.TRUE);
    LookAndFeel.setPrimaryButtonStyle(submit);
    username.addActionListener(
        e -> {
          if (password.isVisible()) {
            password.requestFocusInWindow();
          } else {
            submit();
          }
        });
    Stream.of(code, password, passwordAgain, email)
        .forEach(field -> field.addActionListener(e -> submit()));
    add(newColumn());
    showForm(Form.LOG_IN);
    askWhetherServerSendsMail();
  }

  /** Every row of every form; a form shows its own. */
  private JComponent newColumn() {
    final List<JComponent> rows =
        List.of(
            LookAndFeel.newSectionLabel("TripleA Mobile account"),
            intro,
            usernameLabel,
            username,
            codeLabel,
            code,
            passwordLabel,
            password,
            passwordAgainLabel,
            passwordAgain,
            emailLabel,
            email,
            adult,
            acceptTerms,
            termsNote,
            message,
            submit,
            toForgot,
            toRegister,
            newCode,
            toLogIn,
            logOut);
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

  /** Once, in the background; an unreachable or older server: no e-mail features. */
  private void askWhetherServerSendsMail() {
    CompletableFuture.supplyAsync(() -> client.features().email())
        .exceptionally(error -> false)
        .thenAccept(
            sendsMail ->
                SwingUtilities.invokeLater(
                    () -> {
                      mailOn = sendsMail;
                      showFields();
                    }));
  }

  /**
   * Back to the log-in form with this message above the button ("" for none). A sign-in that still
   * waited for its new name ends, on the server too.
   */
  void showLogIn(final String text) {
    Optional.ofNullable(renaming)
        .ifPresent(
            session -> {
              session.stopKeeping();
              ended.run();
              // not waited for: the sign-in also ends on its own after some weeks
              CompletableFuture.runAsync(session::logout);
            });
    renaming = null;
    showForm(Form.LOG_IN);
    // a space keeps the row, so the button does not move when a message comes
    message.setText(text.isEmpty() ? " " : text);
  }

  /** Every form starts with the name typed last and nothing else, least of all a password. */
  private void showForm(final Form next) {
    form = next;
    Stream.of(code, password, passwordAgain, email).forEach(field -> field.setText(""));
    adult.setSelected(false);
    acceptTerms.setSelected(false);
    message.setText(" ");
    showFields();
    (form == Form.RESET ? code : username).requestFocusInWindow();
  }

  private void showFields() {
    intro.setText(wrapped(form.intro));
    usernameLabel.setText(form.usernameLabel);
    passwordLabel.setText(form.passwordLabel);
    submit.setText(form.button);
    final boolean registering = form == Form.REGISTER;
    showIf(!form.usernameLabel.isEmpty(), usernameLabel, username);
    showIf(form == Form.RESET, codeLabel, code, newCode);
    showIf(!form.passwordLabel.isEmpty(), passwordLabel, password);
    showIf(registering, passwordAgainLabel, passwordAgain, adult, acceptTerms, termsNote);
    showIf(registering && mailOn, emailLabel, email);
    showIf(form == Form.LOG_IN, toRegister);
    showIf(form == Form.LOG_IN && mailOn, toForgot);
    showIf(form != Form.LOG_IN && form != Form.RENAME, toLogIn);
    showIf(form == Form.RENAME, logOut);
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
      case REGISTER -> register();
      case FORGOT -> sendCode();
      case RESET -> resetPassword();
      case RENAME -> rename();
      default -> logIn();
    }
  }

  private void logIn() {
    final String name = username.getText().strip();
    final String secret = new String(password.getPassword());
    if (name.isEmpty() || secret.isEmpty()) {
      message.setText("Enter your username and your password.");
      return;
    }
    request(() -> CrossplaySession.login(client, name, secret), this::enter);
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
                        // nobody is signed in yet, except for a rename
                        message.setText(
                            renaming == null
                                ? CrossplaySession.describeLogin(error)
                                : CrossplaySession.describe(error));
                      }
                    }));
  }

  private void setButtonsEnabled(final boolean enabled) {
    Stream.of(submit, toForgot, toRegister, newCode, toLogIn, logOut)
        .forEach(button -> button.setEnabled(enabled));
  }

  /**
   * A player who signed in goes online, or first chooses the new name a moderator ordered; also for
   * a sign-in kept from an earlier visit.
   */
  void enter(final CrossplaySession session) {
    if (session.mustRename()) {
      renaming = session;
      username.setText("");
      showForm(Form.RENAME);
    } else {
      finish(session);
    }
  }

  private void finish(final CrossplaySession session) {
    renaming = null;
    // ready for the next sign-in, without the password of this one
    showLogIn("");
    signedIn.accept(session);
  }

  private void register() {
    final String name = username.getText().strip();
    final String secret = new String(password.getPassword());
    if (name.isEmpty() || secret.isEmpty()) {
      message.setText("Enter a username and a password.");
    } else if (!secret.equals(new String(passwordAgain.getPassword()))) {
      message.setText("The two passwords are not the same.");
    } else if (!adult.isSelected()) {
      // nothing is sent: the server would refuse it
      message.setText("You must be 16 or older to create an account.");
    } else if (!acceptTerms.isSelected()) {
      message.setText("Accept the terms of use and the rules to create an account.");
    } else {
      final String address = email.getText().strip();
      // the server mails a code to the address; the account works without confirming it
      final Registration registration =
          new Registration(name, secret, true, mailOn && !address.isEmpty() ? address : null);
      request(
          () -> CrossplaySession.newSession(client, client.register(registration)), this::enter);
    }
  }

  /** The server answers the same whether the account exists and has an address. */
  private void sendCode() {
    final String login = username.getText().strip();
    if (login.isEmpty()) {
      message.setText("Enter your username or your e-mail address.");
      return;
    }
    request(
        () -> {
          client.forgotPassword(new Login(login));
          return true;
        },
        sent -> showForm(Form.RESET));
  }

  private void resetPassword() {
    // still the one the code was asked for: its field is not part of this form
    final String login = username.getText().strip();
    final String mailedCode = code.getText().strip();
    final String secret = new String(password.getPassword());
    if (mailedCode.isEmpty() || secret.isEmpty()) {
      message.setText("Enter the code from the mail and a new password.");
      return;
    }
    request(
        () ->
            CrossplaySession.newSession(
                client, client.resetPassword(new PasswordReset(login, mailedCode, secret))),
        this::enter);
  }

  private void rename() {
    final String name = username.getText().strip();
    if (name.isEmpty()) {
      message.setText("Enter a new username.");
      return;
    }
    Optional.ofNullable(renaming)
        .ifPresent(
            session ->
                request(
                    () -> {
                      session.run((api, token) -> api.rename(token, new Username(name)));
                      return name;
                    },
                    newName -> {
                      session.renamed(newName);
                      finish(session);
                    }));
  }

  @Override
  public void addNotify() {
    super.addNotify();
    SwingUtilities.invokeLater(username::requestFocusInWindow);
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

  /** Our own words only, never the server's: wrapped as HTML inside the column. */
  private static String wrapped(final String text) {
    return "<html><div style='width:260px'>" + text + "</div></html>";
  }
}
