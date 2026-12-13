package games.strategy.engine.lobby.crossplay;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.github.tomakehurst.wiremock.WireMockServer;
import java.awt.Component;
import java.awt.Container;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPasswordField;
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class CrossplayPanelTest {
  private final WireMockServer server = new WireMockServer(0);
  private CrossplayPanel panel;

  @BeforeEach
  void givenServerAndPanel() throws Exception {
    server.start();
    server.stubFor(
        post(urlEqualTo("/auth/login"))
            .willReturn(
                okJson("{\"accessToken\":\"a1\",\"refreshToken\":\"r1\",\"username\":\"alice\"}")));
    server.stubFor(post(urlEqualTo("/auth/logout")).willReturn(aResponse().withStatus(204)));
    server.stubFor(get(urlEqualTo("/games")).willReturn(okJson("[]")));
    server.stubFor(get(urlEqualTo("/lobby")).willReturn(okJson("[]")));
    SwingUtilities.invokeAndWait(
        () ->
            panel =
                new CrossplayPanel(
                    CrossplayClient.newClient(URI.create(server.baseUrl())), () -> {}, Map::of));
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
                assertThat(tabTitles())
                    .as("bob's request counts on the tab, as in the mobile app")
                    .containsExactly("Games", "Lobby", "Friends  ·  1"));
    assertThat(labelTexts()).as("the bar says who is signed in").contains("Signed in as alice");
  }

  @DisplayName("Leaving the page ends the sign-in on the server")
  @Test
  void leavingSignsOut() throws Exception {
    server.stubFor(get(urlEqualTo("/friends")).willReturn(okJson("[]")));
    whenAliceLogsIn();
    await().atMost(Duration.ofSeconds(10)).until(() -> labelTexts().contains("Signed in as alice"));

    SwingUtilities.invokeAndWait(panel::cancel);

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () ->
                server.verify(
                    postRequestedFor(urlEqualTo("/auth/logout"))
                        .withRequestBody(equalToJson("{\"refreshToken\":\"r1\"}"))));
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
                    .contains("You were signed out. Log in again.")
                    .doesNotContain("Signed in as alice"));
  }

  private void whenAliceLogsIn() throws Exception {
    SwingUtilities.invokeAndWait(
        () -> {
          // the password field is a text field too; the name is the first one
          componentsOf(panel, JTextField.class).findFirst().orElseThrow().setText("alice");
          componentsOf(panel, JPasswordField.class).findFirst().orElseThrow().setText("secret");
          componentsOf(panel, JButton.class)
              .filter(button -> "Log in".equals(button.getText()))
              .findFirst()
              .orElseThrow()
              .doClick();
        });
  }

  private List<String> tabTitles() {
    final JTabbedPane tabs = componentsOf(panel, JTabbedPane.class).findFirst().orElseThrow();
    return List.of(tabs.getTitleAt(0), tabs.getTitleAt(1), tabs.getTitleAt(2));
  }

  private List<String> labelTexts() {
    return componentsOf(panel, JLabel.class).map(JLabel::getText).toList();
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
