package games.strategy.engine.lobby.crossplay;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.github.tomakehurst.wiremock.WireMockServer;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Tokens;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class CrossplayPlayerIconsTest {
  private static final String UNKNOWN = "unknown";

  private final WireMockServer server = new WireMockServer(0);
  private final AtomicInteger changes = new AtomicInteger();
  private CrossplayPlayerIcons icons;

  @BeforeEach
  void givenIconsOfAServer() {
    server.start();
    server.stubFor(
        get(urlPathEqualTo("/players/icons")).willReturn(okJson("{\"bob\":\"flag:Germans\"}")));
    icons =
        new CrossplayPlayerIcons(
            CrossplaySession.newSession(
                CrossplayClient.newClient(URI.create(server.baseUrl())),
                new Tokens("a1", "r1", "alice", false, null)),
            changes::incrementAndGet);
  }

  @AfterEach
  void stopServer() {
    server.stop();
  }

  @DisplayName("An icon that is not known is asked for once and known afterwards")
  @Test
  void asksForMissingIcons() throws Exception {
    final List<String> before = new ArrayList<>();
    SwingUtilities.invokeAndWait(
        () -> {
          before.add(icons.of("bob").orElse(UNKNOWN));
          before.add(icons.of("bob").orElse(UNKNOWN));
        });

    await().atMost(Duration.ofSeconds(10)).until(() -> changes.get() == 1);
    final List<String> after = new ArrayList<>();
    SwingUtilities.invokeAndWait(() -> after.add(icons.of("Bob").orElse(UNKNOWN)));

    assertThat(List.of(before, after))
        .as("unknown until the answer is there; names are the same whatever their case")
        .containsExactly(List.of(UNKNOWN, UNKNOWN), List.of("flag:Germans"));
    server.verify(
        1,
        getRequestedFor(urlPathEqualTo("/players/icons")).withQueryParam("names", equalTo("bob")));
  }

  @DisplayName("A name the server does not know is not asked for again")
  @Test
  void unknownNameGetsDefault() throws Exception {
    SwingUtilities.invokeAndWait(() -> icons.of("deleted user"));
    await().atMost(Duration.ofSeconds(10)).until(() -> changes.get() == 1);

    final List<String> after = new ArrayList<>();
    SwingUtilities.invokeAndWait(() -> after.add(icons.of("deleted user").orElse(UNKNOWN)));

    assertThat(after)
        .as("else every repaint of a chat with a deleted account would ask the server")
        .containsExactly(CrossplayIcons.DEFAULT);
    server.verify(1, getRequestedFor(urlPathEqualTo("/players/icons")));
  }

  @DisplayName("Many names are asked for in requests of at most 50, as many as the server answers")
  @Test
  void manyNamesInSeveralRequests() throws Exception {
    // the first name is asked for at once, the 51 others wait for its answer
    SwingUtilities.invokeAndWait(
        () -> IntStream.range(0, 52).forEach(number -> icons.of("player" + number)));

    await().atMost(Duration.ofSeconds(10)).until(() -> changes.get() == 3);

    assertThat(server.findAll(getRequestedFor(urlPathEqualTo("/players/icons"))))
        .as("a name beyond the 50th would get no answer and keep its letter for good")
        .extracting(request -> request.queryParameter("names").firstValue().split(",").length)
        .containsExactlyInAnyOrder(1, 50, 1);
  }

  @DisplayName("An icon a player changed is painted again where the old one shows")
  @Test
  void changedIconIsShownAgain() throws Exception {
    SwingUtilities.invokeAndWait(
        () -> {
          icons.learn("carol", "unit:fighter");
          icons.learn("carol", "unit:fighter");
          icons.learn("Carol", "flag:Japanese");
        });

    assertThat(changes)
        .as("once, for the new icon: eg the player's own picture in the bar after picking one")
        .hasValue(1);
  }

  @DisplayName("An icon the server sent along is known without asking")
  @Test
  void learnedIcon() throws Exception {
    final List<String> known = new ArrayList<>();
    SwingUtilities.invokeAndWait(
        () -> {
          icons.learn("carol", "unit:fighter");
          known.add(icons.of("carol").orElse(UNKNOWN));
        });

    assertThat(known)
        .as("eg the icon of a friend in the list of friends")
        .containsExactly("unit:fighter");
    server.verify(0, getRequestedFor(urlPathEqualTo("/players/icons")));
  }
}
