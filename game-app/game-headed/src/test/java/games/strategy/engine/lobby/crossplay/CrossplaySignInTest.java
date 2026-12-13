package games.strategy.engine.lobby.crossplay;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.put;
import static com.github.tomakehurst.wiremock.client.WireMock.putRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.github.tomakehurst.wiremock.WireMockServer;
import java.awt.Component;
import java.awt.Container;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class CrossplaySignInTest {
  private static final String TOKENS =
      "{\"accessToken\":\"a1\",\"refreshToken\":\"r1\",\"username\":\"alice\"}";
  private static final String REGISTER = "/auth/register";
  private static final String ADULT = "I am 16 or older";
  private static final String TERMS = "I accept the terms of use and the rules.";
  private static final Duration TIMEOUT = Duration.ofSeconds(10);

  private final WireMockServer server = new WireMockServer(0);
  private final AtomicReference<CrossplaySession> signedIn = new AtomicReference<>();
  private final AtomicInteger ended = new AtomicInteger();
  private CrossplaySignIn form;

  @BeforeEach
  void givenServerThatSendsMailAndSignIn() throws Exception {
    server.start();
    server.stubFor(get(urlEqualTo("/server/features")).willReturn(okJson("{\"email\":true}")));
    SwingUtilities.invokeAndWait(
        () ->
            form =
                new CrossplaySignIn(
                    CrossplayClient.newClient(URI.create(server.baseUrl())),
                    signedIn::set,
                    ended::incrementAndGet));
  }

  @AfterEach
  void stopServer() {
    server.stop();
  }

  @DisplayName("A new account is signed in at once; the server is told the player is 16 or older")
  @Test
  void registrationSignsIn() throws Exception {
    server.stubFor(post(urlEqualTo(REGISTER)).willReturn(okJson(TOKENS)));
    givenRegistrationOf("alice", "secret-123");
    // the server sends mail, so the form asks for an address once it knows
    await().atMost(TIMEOUT).until(() -> textFields().size() == 2);
    SwingUtilities.invokeAndWait(() -> textFields().get(1).setText("alice@example.org"));

    whenChecking(ADULT, TERMS);
    whenClicking("Register");

    await().atMost(TIMEOUT).until(() -> signedIn.get() != null);
    assertThat(signedIn.get().getUsername())
        .as("the tokens of the registration are the sign-in")
        .isEqualTo("alice");
    server.verify(
        postRequestedFor(urlEqualTo(REGISTER))
            .withRequestBody(
                equalToJson(
                    "{\"username\":\"alice\",\"password\":\"secret-123\",\"ageConfirmed\":true,"
                        + "\"email\":\"alice@example.org\"}")));
    assertThat(componentsOf(form, JPasswordField.class))
        .as("the password does not stay in the form, in view or not")
        .allSatisfy(field -> assertThat(field.getPassword()).isEmpty());
  }

  @DisplayName("A registration the server refuses shows the server's words")
  @Test
  void refusedRegistrationShowsReason() throws Exception {
    server.stubFor(
        post(urlEqualTo(REGISTER))
            .willReturn(aResponse().withStatus(400).withBody("{\"error\":\"Username is taken\"}")));
    givenRegistrationOf("alice", "secret-123");

    whenChecking(ADULT, TERMS);
    whenClicking("Register");

    await()
        .atMost(TIMEOUT)
        .untilAsserted(
            () ->
                assertThat(labelTexts())
                    .as("only the server knows which names are taken")
                    .contains("Username is taken"));
    assertThat(signedIn.get()).as("no account, no sign-in").isNull();
    assertThat(button("Register").isEnabled()).as("the player may try another name").isTrue();
  }

  @DisplayName("A log-in the server refuses names both reasons: its own words do not arrive")
  @Test
  void refusedLogInShowsReason() throws Exception {
    server.stubFor(
        post(urlEqualTo("/auth/login"))
            .willReturn(
                aResponse().withStatus(401).withBody("{\"error\":\"This account is banned\"}")));
    SwingUtilities.invokeAndWait(
        () -> {
          textFields().get(0).setText("alice");
          passwordFields().get(0).setText("secret-123");
        });

    whenClicking("Log in");

    await()
        .atMost(TIMEOUT)
        .untilAsserted(
            () ->
                assertThat(labelTexts())
                    .as("elsewhere the same status means that the sign-in ended; not here")
                    .contains(CrossplaySession.WRONG_LOGIN));
    assertThat(signedIn.get()).as("nobody is signed in").isNull();
  }

  @DisplayName("Without the confirmation of the age nothing is sent to the server")
  @Test
  void registrationNeedsAgeConfirmation() throws Exception {
    server.stubFor(post(urlEqualTo(REGISTER)).willReturn(okJson(TOKENS)));
    givenRegistrationOf("alice", "secret-123");

    whenChecking(TERMS);
    whenClicking("Register");

    assertThat(labelTexts())
        .as("the server refuses an account without it, so the form asks first")
        .contains("You must be 16 or older to create an account.");
    assertThat(button("Register").isEnabled())
        .as("the button is disabled while a request runs: none was started")
        .isTrue();
    server.verify(0, postRequestedFor(urlEqualTo(REGISTER)));
  }

  @DisplayName("A sign-in left while it waits for its new name ends, and its kept token is no use")
  @Test
  void renameAbandoned() throws Exception {
    server.stubFor(
        post(urlEqualTo("/auth/login"))
            .willReturn(
                okJson(
                    "{\"accessToken\":\"a1\",\"refreshToken\":\"r1\",\"username\":\"player7\","
                        + "\"mustRename\":true}")));
    server.stubFor(post(urlEqualTo("/auth/logout")).willReturn(aResponse().withStatus(204)));
    SwingUtilities.invokeAndWait(
        () -> {
          textFields().get(0).setText("player7");
          passwordFields().get(0).setText("secret-123");
        });
    whenClicking("Log in");
    await().atMost(TIMEOUT).until(() -> hasButton("Continue"));

    SwingUtilities.invokeAndWait(() -> form.showLogIn(""));

    assertThat(ended).as("a kept sign-in of it is of no use any more").hasValue(1);
    await()
        .atMost(TIMEOUT)
        .untilAsserted(() -> server.verify(postRequestedFor(urlEqualTo("/auth/logout"))));
  }

  @DisplayName("A player whose name the moderators reset chooses a new one before entering")
  @Test
  void renameBeforeEntering() throws Exception {
    server.stubFor(
        post(urlEqualTo("/auth/login"))
            .willReturn(
                okJson(
                    "{\"accessToken\":\"a1\",\"refreshToken\":\"r1\",\"username\":\"player7\","
                        + "\"mustRename\":true}")));
    server.stubFor(put(urlEqualTo("/account/username")).willReturn(aResponse().withStatus(204)));
    SwingUtilities.invokeAndWait(
        () -> {
          textFields().get(0).setText("player7");
          passwordFields().get(0).setText("secret-123");
        });

    whenClicking("Log in");
    await().atMost(TIMEOUT).until(() -> hasButton("Continue"));
    assertThat(signedIn.get())
        .as("the server allows nothing but the rename, so the page is not shown yet")
        .isNull();
    SwingUtilities.invokeAndWait(() -> textFields().get(0).setText("alice"));
    whenClicking("Continue");

    await().atMost(TIMEOUT).until(() -> signedIn.get() != null);
    assertThat(signedIn.get().getUsername())
        .as("the session knows the player by the new name")
        .isEqualTo("alice");
    server.verify(
        putRequestedFor(urlEqualTo("/account/username"))
            .withHeader("Authorization", equalTo("Bearer a1"))
            .withRequestBody(equalToJson("{\"username\":\"alice\"}")));
  }

  @DisplayName("A forgotten password is set again with the mailed code, which signs in")
  @Test
  void forgottenPasswordIsResetWithCode() throws Exception {
    server.stubFor(post(urlEqualTo("/auth/forgot")).willReturn(aResponse().withStatus(204)));
    server.stubFor(post(urlEqualTo("/auth/reset")).willReturn(okJson(TOKENS)));
    // the link is there once the form knows that the server sends mail
    await().atMost(TIMEOUT).until(() -> hasButton("Forgot password?"));
    whenClicking("Forgot password?");
    SwingUtilities.invokeAndWait(() -> textFields().get(0).setText("alice"));
    whenClicking("Send code");
    await().atMost(TIMEOUT).until(() -> hasButton("Set password and log in"));

    SwingUtilities.invokeAndWait(
        () -> {
          textFields().get(0).setText("123456");
          passwordFields().get(0).setText("new-secret");
        });
    whenClicking("Set password and log in");

    await().atMost(TIMEOUT).until(() -> signedIn.get() != null);
    server.verify(
        postRequestedFor(urlEqualTo("/auth/forgot"))
            .withRequestBody(equalToJson("{\"login\":\"alice\"}")));
    server.verify(
        postRequestedFor(urlEqualTo("/auth/reset"))
            .withRequestBody(
                equalToJson(
                    "{\"login\":\"alice\",\"code\":\"123456\",\"newPassword\":\"new-secret\"}")));
  }

  /** The registration form with name and both passwords; the boxes are not checked. */
  private void givenRegistrationOf(final String name, final String password) throws Exception {
    SwingUtilities.invokeAndWait(
        () -> {
          button("Create an account").doClick();
          textFields().get(0).setText(name);
          passwordFields().forEach(field -> field.setText(password));
        });
  }

  private void whenChecking(final String... boxes) throws Exception {
    final List<String> texts = List.of(boxes);
    SwingUtilities.invokeAndWait(
        () ->
            shown(JCheckBox.class)
                .filter(box -> texts.contains(box.getText()))
                .forEach(box -> box.setSelected(true)));
  }

  private void whenClicking(final String buttonText) throws Exception {
    SwingUtilities.invokeAndWait(() -> button(buttonText).doClick());
  }

  private JButton button(final String text) {
    return shown(JButton.class)
        .filter(button -> text.equals(button.getText()))
        .findFirst()
        .orElseThrow();
  }

  private boolean hasButton(final String text) {
    return shown(JButton.class).anyMatch(button -> text.equals(button.getText()));
  }

  /** The fields of the form in view that are not for a password, from the top. */
  private List<JTextField> textFields() {
    return shown(JTextField.class).filter(field -> !(field instanceof JPasswordField)).toList();
  }

  private List<JPasswordField> passwordFields() {
    return shown(JPasswordField.class).toList();
  }

  private List<String> labelTexts() {
    return shown(JLabel.class).map(JLabel::getText).toList();
  }

  /** The components of the form in view; the others belong to the other forms. */
  private <T extends Component> Stream<T> shown(final Class<T> type) {
    return componentsOf(form, type).filter(Component::isVisible);
  }

  private static <T extends Component> Stream<T> componentsOf(
      final Container container, final Class<T> type) {
    return Stream.of(container.getComponents())
        .flatMap(
            component ->
                Stream.concat(
                    type.isInstance(component) ? Stream.of(type.cast(component)) : Stream.empty(),
                    component instanceof Container inner
                        ? componentsOf(inner, type)
                        : Stream.<T>empty()));
  }
}
