package games.strategy.engine.lobby.crossplay;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

import com.github.tomakehurst.wiremock.WireMockServer;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Report;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Tokens;
import games.strategy.engine.lobby.crossplay.CrossplayReport.Form;
import java.awt.Component;
import java.awt.Container;
import java.net.URI;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import javax.swing.JRadioButton;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class CrossplayReportTest {
  private final WireMockServer server = new WireMockServer(0);
  private CrossplaySession session;
  private Form form;

  @BeforeEach
  void givenServerAndAlice() {
    server.start();
    server.stubFor(post(urlEqualTo("/reports")).willReturn(aResponse().withStatus(204)));
    session =
        CrossplaySession.newSession(
            CrossplayClient.newClient(URI.create(server.baseUrl())),
            new Tokens("a1", "r1", "alice", false, null));
  }

  @AfterEach
  void stopServer() {
    server.stop();
  }

  @DisplayName("A report sends the chosen category, the reason and the id of the message")
  @Test
  void reportOfMessage() throws Exception {
    givenFormFor(Report.builder().username("bob").target("message").chatMessageId(7L).build());
    SwingUtilities.invokeAndWait(
        () -> {
          button("Spam").doClick();
          componentsOf(form.panel, JTextArea.class).findFirst().orElseThrow().setText(" ads ");
        });

    CrossplayReport.send(session, filledIn()).get(10, TimeUnit.SECONDS);

    server.verify(
        postRequestedFor(urlEqualTo("/reports"))
            .withHeader("Authorization", equalTo("Bearer a1"))
            .withRequestBody(
                equalToJson(
                    "{\"username\":\"bob\",\"reason\":\"ads\",\"chatMessageId\":7,"
                        + "\"category\":\"spam\",\"target\":\"message\"}")));
  }

  @DisplayName("A report of a name starts as one about the name and can be about the status")
  @Test
  void reportOfNameOrStatus() throws Exception {
    givenFormFor(Report.builder().username("bob").target("name").build());

    assertThat(filledIn())
        .as("as the app preselects it; no message and no game")
        .isEqualTo(new Report("bob", "", null, "name", "name", null));

    SwingUtilities.invokeAndWait(() -> button("Status").doClick());

    assertThat(filledIn().target()).as("the player said it is the status").isEqualTo("status");
  }

  @DisplayName("A report of a message starts as harassment and does not ask name or status")
  @Test
  void reportOfMessageStartsAsHarassment() throws Exception {
    givenFormFor(Report.builder().username("bob").target("message").chatMessageId(7L).build());

    assertThat(filledIn().category()).as("the app's first choice").isEqualTo("harassment");
    assertThat(componentsOf(form.panel, JRadioButton.class).map(JRadioButton::getText))
        .as("name or status is a question of a report of a player")
        .doesNotContain("Name", "Status");
  }

  private void givenFormFor(final Report prefilled) throws Exception {
    SwingUtilities.invokeAndWait(() -> form = new Form(prefilled));
  }

  private Report filledIn() throws Exception {
    final AtomicReference<Report> report = new AtomicReference<>();
    SwingUtilities.invokeAndWait(() -> report.set(form.report()));
    return report.get();
  }

  private JRadioButton button(final String label) {
    return componentsOf(form.panel, JRadioButton.class)
        .filter(button -> label.equals(button.getText()))
        .findFirst()
        .orElseThrow();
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
