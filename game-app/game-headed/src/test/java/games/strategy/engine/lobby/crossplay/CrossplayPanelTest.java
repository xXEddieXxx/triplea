package games.strategy.engine.lobby.crossplay;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import com.google.gson.JsonObject;
import games.strategy.engine.lobby.ui.OnlineUi.Column;
import java.awt.Component;
import java.awt.Container;
import java.awt.event.ContainerAdapter;
import java.awt.event.ContainerEvent;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class CrossplayPanelTest {
  private static final int SLOW_READ_MILLIS = 1500;

  private final WireMockServer server = new WireMockServer(0);
  private final TestMemory memory = TestMemory.newEmpty();
  private CrossplayPanel panel;

  @BeforeEach
  void givenServerAndPanel() throws Exception {
    server.start();
    server.stubFor(get(urlEqualTo("/server/features")).willReturn(okJson("{\"email\":false}")));
    server.stubFor(
        post(urlEqualTo("/auth/login"))
            .willReturn(
                okJson("{\"accessToken\":\"a1\",\"refreshToken\":\"r1\",\"username\":\"alice\"}")));
    server.stubFor(post(urlEqualTo("/auth/logout")).willReturn(aResponse().withStatus(204)));
    server.stubFor(get(urlEqualTo("/games")).willReturn(okJson("[]")));
    server.stubFor(get(urlEqualTo("/lobby")).willReturn(okJson("[]")));
    server.stubFor(get(urlEqualTo("/friends")).willReturn(okJson("[]")));
    server.stubFor(
        get(urlEqualTo("/players/active"))
            .willReturn(
                okJson("{\"total\":2,\"players\":[{\"username\":\"bob\",\"online\":true}]}")));
    server.stubFor(get(urlPathEqualTo("/players/icons")).willReturn(okJson("{}")));
    server.stubFor(get(urlPathMatching("/chat/.*")).willReturn(okJson("[]")));
    server.stubFor(get(urlEqualTo("/blocks")).willReturn(okJson("[]")));
    SwingUtilities.invokeAndWait(
        () ->
            panel =
                new CrossplayPanel(
                    URI.create(server.baseUrl()), () -> {}, Map::of, memory, save -> {}));
  }

  @AfterEach
  void leaveAndStopServer() throws Exception {
    SwingUtilities.invokeAndWait(panel::cancel);
    server.stop();
  }

  @DisplayName("After the sign-in the page shows who is signed in and the server's lists")
  @Test
  void signInShowsLists() throws Exception {
    server.stubFor(
        get(urlEqualTo("/friends"))
            .willReturn(
                okJson("[{\"username\":\"bob\",\"status\":\"incoming\",\"online\":false}]")));

    whenAliceLogsIn();

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () ->
                assertThat(labelTexts())
                    .as("bob's request on top of the right column; two players were active")
                    .contains("REQUESTS · 1", "RECENTLY ACTIVE · 2"));
    assertThat(buttonTips())
        .as("the bar shows the player's picture and name, whose menu is the account")
        .contains("alice");
    assertThat(buttonTexts()).as("the bar's ways to a game").contains("Join by code", "New game");
    assertThat(labelTexts())
        .as("the server sends the phone no notification while the page is open")
        .anyMatch(text -> text.startsWith("While this page is open you count as online"));
  }

  @DisplayName("What the socket says changed is read at once; that the server refuses stays said")
  @Test
  void socketChangesAreRead() throws Exception {
    whenAliceLogsIn();
    await().atMost(Duration.ofSeconds(10)).until(this::listsShown);
    server.stubFor(
        get(urlEqualTo("/friends"))
            .willReturn(
                okJson("[{\"username\":\"bob\",\"status\":\"incoming\",\"online\":false}]")));

    SwingUtilities.invokeAndWait(
        () -> {
          panel.received(CrossplaySocket.UPDATE_REQUIRED, new JsonObject());
          panel.received("friends_changed", new JsonObject());
        });

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () ->
                assertThat(labelTexts())
                    .as("not only with the regular reading every 15 seconds")
                    .contains("REQUESTS · 1"));
    assertThat(labelTexts())
        .as("a reading that works must not take the notice away: the chat stays off")
        .contains(
            "The server needs a newer TripleA for chat and live updates; the lists still work.");
  }

  @DisplayName("Lists read before a change are not shown, but never twice in a row")
  @Test
  void overtakenListsAreSkippedOnce() throws Exception {
    // the sign-in reads none, then each reading one request more, each taking a while
    givenFriendsInTurn("[]", requests(1), requests(2), requests(3));
    whenAliceLogsIn();
    await().atMost(Duration.ofSeconds(10)).until(this::listsShown);
    final List<String> shown = new CopyOnWriteArrayList<>();
    // the right column is built anew for each reading shown: its heading of the requests tells
    SwingUtilities.invokeAndWait(
        () ->
            componentsOf(panel, Column.class)
                .forEach(
                    column ->
                        column.addContainerListener(
                            new ContainerAdapter() {
                              @Override
                              public void componentAdded(final ContainerEvent e) {
                                if (e.getChild() instanceof JLabel label
                                    && label.getText().startsWith("REQUESTS")) {
                                  shown.add(label.getText());
                                }
                              }
                            })));

    // a change while the first reading runs, another while the second runs
    SwingUtilities.invokeAndWait(
        () -> {
          panel.refresh();
          panel.refresh();
        });
    // the second reading has begun: the first one is over
    await()
        .atMost(Duration.ofSeconds(10))
        .until(() -> "reading 3".equals(server.getAllScenarios().getScenarios().get(0).getState()));
    SwingUtilities.invokeAndWait(panel::refresh);

    await()
        .atMost(Duration.ofSeconds(15))
        .untilAsserted(() -> assertThat(shown).contains("REQUESTS · 3"));
    assertThat(shown)
        .as("the first reading was overtaken and not shown; the second is shown all the same")
        .doesNotContain("REQUESTS · 1")
        .containsSubsequence("REQUESTS · 2", "REQUESTS · 3");
  }

  /** Each reading of the friends gets the next answer, all but the first slowly. */
  private void givenFriendsInTurn(final String... answers) {
    for (int i = 0; i < answers.length; i++) {
      server.stubFor(
          get(urlEqualTo("/friends"))
              .inScenario("friends")
              .whenScenarioStateIs(i == 0 ? Scenario.STARTED : "reading " + i)
              .willSetStateTo("reading " + (i + 1))
              .willReturn(okJson(answers[i]).withFixedDelay(i == 0 ? 0 : SLOW_READ_MILLIS)));
    }
  }

  private static String requests(final int count) {
    return IntStream.range(0, count)
        .mapToObj(i -> "{\"username\":\"p" + i + "\",\"status\":\"incoming\",\"online\":false}")
        .collect(Collectors.joining(",", "[", "]"));
  }

  @DisplayName("Leaving the page keeps the player signed in for the next visit")
  @Test
  void leavingKeepsTheSignIn() throws Exception {
    whenAliceLogsIn();
    await().atMost(Duration.ofSeconds(10)).until(() -> buttonTips().contains("alice"));

    SwingUtilities.invokeAndWait(panel::cancel);

    assertThat(memory.refreshToken()).as("kept for the next visit").contains("r1");
    assertThat(buttonTips()).as("the bar no longer offers the account").doesNotContain("alice");
    server.verify(0, postRequestedFor(urlEqualTo("/auth/logout")));
  }

  @DisplayName("Log out ends the sign-in on the server and forgets it here")
  @Test
  void logOutForgetsTheSignIn() throws Exception {
    whenAliceLogsIn();
    await().atMost(Duration.ofSeconds(10)).until(() -> buttonTips().contains("alice"));

    SwingUtilities.invokeAndWait(panel::logOut);

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () ->
                server.verify(
                    postRequestedFor(urlEqualTo("/auth/logout"))
                        .withRequestBody(equalToJson("{\"refreshToken\":\"r1\"}"))));
    assertThat(memory.refreshToken()).as("the next visit asks to log in").isEmpty();
  }

  @DisplayName("A failed resume does not undo a sign-in that is shown")
  @Test
  void slowResumeKeepsALogInByHand() throws Exception {
    server.stubFor(
        post(urlEqualTo("/auth/refresh"))
            .willReturn(aResponse().withStatus(401).withFixedDelay(SLOW_READ_MILLIS)));
    final TestMemory kept = TestMemory.newSignedIn("old");
    SwingUtilities.invokeAndWait(
        () -> {
          panel.cancel();
          panel =
              new CrossplayPanel(URI.create(server.baseUrl()), () -> {}, Map::of, kept, save -> {});
        });

    whenAliceLogsIn();
    await().atMost(Duration.ofSeconds(10)).until(this::listsShown);
    // the resume fails after the log-in
    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> server.verify(postRequestedFor(urlEqualTo("/auth/refresh"))));
    Thread.sleep(500);
    SwingUtilities.invokeAndWait(() -> {});

    assertThat(kept.refreshToken()).as("the log-in's token, not forgotten").contains("r1");
    assertThat(componentsOf(panel, CrossplaySignIn.class).findFirst().orElseThrow().isVisible())
        .as("the lists stay shown, not the form over them")
        .isFalse();
  }

  @DisplayName("A kept sign-in that must choose a new name shows the rename form first")
  @Test
  void keptSignInMustRename() throws Exception {
    server.stubFor(
        post(urlEqualTo("/auth/refresh"))
            .willReturn(
                okJson(
                    "{\"accessToken\":\"a2\",\"refreshToken\":\"r2\",\"username\":\"player-7\","
                        + "\"mustRename\":true}")));

    SwingUtilities.invokeAndWait(
        () -> {
          panel.cancel();
          panel =
              new CrossplayPanel(
                  URI.create(server.baseUrl()),
                  () -> {},
                  Map::of,
                  TestMemory.newSignedIn("k"),
                  save -> {});
        });

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () ->
                assertThat(labelTexts())
                    .as("the moderators' order comes first, as after a log-in")
                    .anyMatch(text -> text.contains("A moderator reset your name.")));
    assertThat(componentsOf(panel, CrossplaySignIn.class).findFirst().orElseThrow().isVisible())
        .as("the rename form is shown, not \"Signing in…\" for good")
        .isTrue();
    assertThat(listsShown()).as("no lists before the new name").isFalse();
  }

  @DisplayName("A kept sign-in is resumed without the form, and its new token kept")
  @Test
  void keptSignInNeedsNoForm() throws Exception {
    server.stubFor(
        post(urlEqualTo("/auth/refresh"))
            .withRequestBody(equalToJson("{\"refreshToken\":\"kept\"}"))
            .willReturn(
                okJson("{\"accessToken\":\"a2\",\"refreshToken\":\"r2\",\"username\":\"alice\"}")));
    final TestMemory signedIn = TestMemory.newSignedIn("kept");

    SwingUtilities.invokeAndWait(
        () -> {
          panel.cancel();
          panel =
              new CrossplayPanel(
                  URI.create(server.baseUrl()), () -> {}, Map::of, signedIn, save -> {});
        });

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () ->
                assertThat(listsShown())
                    .as("the lists, without a name or a password typed")
                    .isTrue());
    assertThat(signedIn.refreshToken())
        .as("a refresh token is used up by the trade: the new one is kept")
        .contains("r2");
  }

  @DisplayName("When the server ended the sign-in, the page asks to log in again")
  @Test
  void endedSignInShowsLogin() throws Exception {
    server.stubFor(get(urlEqualTo("/games")).willReturn(aResponse().withStatus(401)));
    server.stubFor(post(urlEqualTo("/auth/refresh")).willReturn(aResponse().withStatus(401)));

    whenAliceLogsIn();

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () ->
                assertThat(labelTexts())
                    .as("not an error that repeats every few seconds")
                    .contains("You were signed out. Log in again."));
    assertThat(buttonTips()).as("nobody is signed in").doesNotContain("alice");
    assertThat(memory.refreshToken()).as("a sign-in the server ended is no use").isEmpty();
  }

  private void whenAliceLogsIn() throws Exception {
    SwingUtilities.invokeAndWait(
        () -> {
          // a password field is a text field too; the name is the first field that is none
          componentsOf(panel, JTextField.class)
              .filter(field -> !(field instanceof JPasswordField))
              .findFirst()
              .orElseThrow()
              .setText("alice");
          componentsOf(panel, JPasswordField.class).findFirst().orElseThrow().setText("secret");
          componentsOf(panel, JButton.class)
              .filter(button -> "Log in".equals(button.getText()))
              .findFirst()
              .orElseThrow()
              .doClick();
        });
  }

  /** The lists are on the screen: the right column names the friends; none before the sign-in. */
  private boolean listsShown() {
    return labelTexts().stream().anyMatch(text -> text.startsWith("FRIENDS ·"));
  }

  private List<String> labelTexts() {
    return componentsOf(panel, JLabel.class).map(JLabel::getText).toList();
  }

  private List<String> buttonTexts() {
    return componentsOf(panel, JButton.class).map(JButton::getText).toList();
  }

  /** The buttons of the bar are pictures: their tool tips say what they are. */
  private List<String> buttonTips() {
    return componentsOf(panel, JButton.class).map(JButton::getToolTipText).toList();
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
