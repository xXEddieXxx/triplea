package games.strategy.engine.lobby.client.login;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import games.strategy.triplea.settings.ClientSetting;
import java.awt.Component;
import java.awt.Container;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import javax.swing.AbstractButton;
import javax.swing.JLabel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.sonatype.goodies.prefs.memory.MemoryPreferences;
import org.triplea.http.client.forgot.password.ForgotPasswordClient;
import org.triplea.http.client.forgot.password.ForgotPasswordResponse;
import org.triplea.http.client.lobby.login.CreateAccountResponse;
import org.triplea.http.client.lobby.login.LobbyLoginClient;
import org.triplea.http.client.lobby.login.LobbyLoginResponse;
import org.triplea.http.client.lobby.user.account.UserAccountClient;
import org.triplea.java.Sha512Hasher;

final class LobbyLoginTest {
  private static final Duration TIMEOUT = Duration.ofSeconds(10);
  private static final LobbyLoginResponse WELCOME =
      LobbyLoginResponse.builder().apiKey("key").lobbyMessage("Welcome").build();

  private final LobbyLoginClient loginClient = mock(LobbyLoginClient.class);
  private final ForgotPasswordClient forgotPasswordClient = mock(ForgotPasswordClient.class);
  private final UserAccountClient accountClient = mock(UserAccountClient.class);
  private final AtomicReference<LoginResult> signedIn = new AtomicReference<>();
  private LobbyLogin page;

  @BeforeEach
  void givenPlayerWithAccount() {
    ClientSetting.setPreferences(new MemoryPreferences());
    // a first visit starts as a guest
    ClientSetting.loginAnonymously.setValue(false);
  }

  @AfterEach
  void resetSettings() {
    ClientSetting.resetPreferences();
  }

  @DisplayName("A log-in with a temporary password asks for a new one on the page, then enters")
  @Test
  void temporaryPasswordAsksForNewOne() throws Exception {
    when(loginClient.login("anna", Sha512Hasher.hashPasswordWithSalt("temp-1")))
        .thenReturn(
            LobbyLoginResponse.builder().apiKey("key").passwordChangeRequired(true).build());
    givenPage();

    whenTyping("anna", "temp-1");
    whenClicking("Log in");
    await().atMost(TIMEOUT).until(() -> onEventThread(() -> buttonShown("Set password")));
    onEventThread(
        () -> {
          passwordFields().forEach(field -> field.setText("better-2"));
          return true;
        });
    whenClicking("Set password");

    await().atMost(TIMEOUT).until(() -> signedIn.get() != null);
    verify(accountClient).changePassword(Sha512Hasher.hashPasswordWithSalt("better-2"));
    assertThat(signedIn.get().getUsername().getValue())
        .as("the lobby opens once the new password is set, no dialog in between")
        .isEqualTo("anna");
  }

  @DisplayName("A guest plays with a name only and is told apart from an account")
  @Test
  void guestPlaysWithNameOnly() throws Exception {
    when(loginClient.login("Guest42", "")).thenReturn(WELCOME);
    givenPage();

    // the link of the log-in form; the guest form's main button has the same words
    whenClicking("Play as guest");
    onEventThread(
        () -> {
          textFields().getFirst().setText("Guest42");
          return true;
        });
    whenClicking("Play as guest");

    await().atMost(TIMEOUT).until(() -> signedIn.get() != null);
    assertThat(List.of(signedIn.get().isAnonymousLogin(), passwordFields().isEmpty()))
        .as("no password field on the guest form, the lobby is told it is a guest")
        .containsExactly(true, true);
    assertThat(ClientSetting.loginAnonymously.getValue())
        .as("the next visit starts as a guest again")
        .contains(true);
  }

  @DisplayName("A first visit starts as a guest, with the way to log in with an account")
  @Test
  void firstVisitStartsAsGuest() throws Exception {
    ClientSetting.setPreferences(new MemoryPreferences());
    givenPage();

    assertThat(onEventThread(() -> List.of(buttonShown("Play as guest"), passwordFields().size())))
        .as("as the old dialog had Login Without An Account ticked at first")
        .containsExactly(true, 0);
    assertThat(onEventThread(() -> buttonShown("Log in with an account"))).isTrue();
  }

  @DisplayName("A refused log-in says why above the button and stays on the page")
  @Test
  void refusedLogInSaysWhy() throws Exception {
    when(loginClient.login(anyString(), anyString()))
        .thenReturn(LobbyLoginResponse.builder().failReason("Invalid username/password").build());
    givenPage();

    whenTyping("anna", "wrong-1");
    whenClicking("Log in");

    await()
        .atMost(TIMEOUT)
        .until(() -> onEventThread(() -> labels().contains("Invalid username/password")));
    assertThat(signedIn.get()).as("no lobby without an account").isNull();
  }

  @DisplayName("A new account is created and signed in at once, its password remembered")
  @Test
  void registrationSignsIn() throws Exception {
    final String hash = Sha512Hasher.hashPasswordWithSalt("secret-1");
    when(loginClient.createAccount("anna", "anna@example.org", hash))
        .thenReturn(CreateAccountResponse.SUCCESS_RESPONSE);
    when(loginClient.login("anna", hash)).thenReturn(WELCOME);
    givenPage();

    whenClicking("Create an account");
    onEventThread(
        () -> {
          textFields().get(0).setText("anna");
          textFields().get(1).setText("anna@example.org");
          passwordFields().forEach(field -> field.setText("secret-1"));
          return true;
        });
    whenClicking("Create account");

    await().atMost(TIMEOUT).until(() -> signedIn.get() != null);
    assertThat(signedIn.get().isAnonymousLogin()).as("an account, not a guest").isFalse();
  }

  @DisplayName("A forgotten password is mailed; the lobby's answer shows on the log-in form")
  @Test
  void forgottenPasswordShowsAnswer() throws Exception {
    when(forgotPasswordClient.sendForgotPasswordRequest(any()))
        .thenReturn(ForgotPasswordResponse.builder().responseMessage("Mail sent").build());
    givenPage();

    whenClicking("Forgot password?");
    onEventThread(
        () -> {
          textFields().get(0).setText("anna");
          textFields().get(1).setText("anna@example.org");
          return true;
        });
    whenClicking("Send temporary password");

    await().atMost(TIMEOUT).until(() -> onEventThread(() -> labels().contains("Mail sent")));
    assertThat(onEventThread(() -> buttonShown("Log in")))
        .as("back on the log-in form, to log in with the mailed password")
        .isTrue();
  }

  private void givenPage() throws Exception {
    SwingUtilities.invokeAndWait(
        () ->
            page =
                new LobbyLogin(
                    loginClient,
                    forgotPasswordClient,
                    apiKey -> accountClient,
                    signedIn::set,
                    () -> {}));
  }

  private void whenTyping(final String name, final String password) throws Exception {
    onEventThread(
        () -> {
          textFields().getFirst().setText(name);
          passwordFields().getFirst().setText(password);
          return true;
        });
  }

  private void whenClicking(final String text) throws Exception {
    onEventThread(
        () -> {
          shown(page, AbstractButton.class)
              .filter(button -> text.equals(button.getText()))
              .findFirst()
              .orElseThrow()
              .doClick();
          return true;
        });
  }

  private boolean buttonShown(final String text) {
    return shown(page, AbstractButton.class).anyMatch(button -> text.equals(button.getText()));
  }

  private List<JTextField> textFields() {
    return shown(page, JTextField.class)
        .filter(field -> !(field instanceof JPasswordField))
        .toList();
  }

  private List<JPasswordField> passwordFields() {
    return shown(page, JPasswordField.class).toList();
  }

  private List<String> labels() {
    return shown(page, JLabel.class).map(JLabel::getText).toList();
  }

  /** The components of a kind that the page shows, top to bottom. */
  private static <T> Stream<T> shown(final Container container, final Class<T> kind) {
    return Stream.of(container.getComponents())
        .filter(Component::isVisible)
        .flatMap(
            component ->
                Stream.concat(
                    kind.isInstance(component) ? Stream.of(kind.cast(component)) : Stream.empty(),
                    component instanceof Container inner ? shown(inner, kind) : Stream.empty()));
  }

  private static <T> T onEventThread(final Callable<T> call) throws Exception {
    final AtomicReference<T> result = new AtomicReference<>();
    final AtomicReference<Exception> failure = new AtomicReference<>();
    SwingUtilities.invokeAndWait(
        () -> {
          try {
            result.set(call.call());
          } catch (final Exception e) {
            failure.set(e);
          }
        });
    if (failure.get() != null) {
      throw failure.get();
    }
    return result.get();
  }
}
