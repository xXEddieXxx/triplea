package games.strategy.engine.lobby.crossplay;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.tuple;

import com.github.tomakehurst.wiremock.WireMockServer;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Game;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Seat;
import java.net.URI;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class CrossplaySessionTest {
  private static final String FIRST_TOKENS =
      "{\"accessToken\":\"a1\",\"refreshToken\":\"r1\",\"expiresInSeconds\":900,"
          + "\"username\":\"alice\"}";
  private static final String NEXT_TOKENS =
      "{\"accessToken\":\"a2\",\"refreshToken\":\"r2\",\"expiresInSeconds\":900,"
          + "\"username\":\"alice\"}";
  private static final String AUTHORIZATION = "Authorization";

  private final WireMockServer server = new WireMockServer(0);
  private CrossplayClient client;

  @BeforeEach
  void givenServer() {
    server.start();
    client = CrossplayClient.newClient(URI.create(server.baseUrl()));
    server.stubFor(
        post(urlEqualTo("/auth/login"))
            .withRequestBody(equalToJson("{\"username\":\"alice\",\"password\":\"secret\"}"))
            .willReturn(okJson(FIRST_TOKENS)));
  }

  @AfterEach
  void stopServer() {
    server.stop();
  }

  @DisplayName("The lists are asked for with the access token of the sign-in")
  @Test
  void signsInAndReadsWithToken() {
    server.stubFor(
        get(urlEqualTo("/friends"))
            .withHeader(AUTHORIZATION, equalTo("Bearer a1"))
            .willReturn(
                okJson("[{\"username\":\"bob\",\"status\":\"accepted\",\"online\":true}]")));

    final CrossplaySession session = CrossplaySession.login(client, "alice", "secret");

    assertThat(session.getUsername()).as("the name the server knows").isEqualTo("alice");
    assertThat(session.friends())
        .as("values the server leaves out have their default")
        .extracting("username", "online", "unread", "lastSeen")
        .containsExactly(tuple("bob", true, 0, null));
  }

  @DisplayName("When the access token expired, new tokens are fetched and the request sent again")
  @Test
  void refreshesExpiredToken() {
    server.stubFor(
        get(urlEqualTo("/lobby"))
            .withHeader(AUTHORIZATION, equalTo("Bearer a1"))
            .willReturn(aResponse().withStatus(401)));
    server.stubFor(
        post(urlEqualTo("/auth/refresh"))
            .withRequestBody(equalToJson("{\"refreshToken\":\"r1\"}"))
            .willReturn(okJson(NEXT_TOKENS)));
    server.stubFor(
        get(urlEqualTo("/lobby"))
            .withHeader(AUTHORIZATION, equalTo("Bearer a2"))
            .willReturn(
                okJson(
                    "[{\"id\":\"g1\",\"mapName\":\"big_world\",\"gameName\":\"Big World\","
                        + "\"status\":\"lobby\",\"version\":0,\"round\":0,\"step\":null,"
                        + "\"currentPlayer\":null,\"seats\":[{\"nation\":\"Russians\","
                        + "\"kind\":\"OPEN\"}]}]")));
    final CrossplaySession session = CrossplaySession.login(client, "alice", "secret");

    final List<Game> lobby = session.lobby();

    assertThat(lobby)
        .as("the access token lasts minutes only, the player stays signed in for weeks")
        .containsExactly(
            new Game(
                "g1",
                "big_world",
                "Big World",
                "lobby",
                List.of(new Seat("Russians", "OPEN", null, false, false, null, false)),
                0,
                null,
                null,
                null,
                null,
                false,
                null,
                null));
  }

  @DisplayName("When the server no longer knows the sign-in, the player is signed out")
  @Test
  void signedOutWhenRefreshIsRefused() {
    server.stubFor(get(urlEqualTo("/games")).willReturn(aResponse().withStatus(401)));
    server.stubFor(post(urlEqualTo("/auth/refresh")).willReturn(aResponse().withStatus(401)));
    final CrossplaySession session = CrossplaySession.login(client, "alice", "secret");

    final Throwable error = catchThrowable(session::games);

    assertThat(CrossplaySession.isSignedOut(error))
        .as("a refresh token is used up, eg by a sign-in elsewhere, or too old")
        .isTrue();
  }

  @DisplayName("Signing out tells the server which sign-in is over")
  @Test
  void logout() {
    server.stubFor(post(urlEqualTo("/auth/logout")).willReturn(aResponse().withStatus(204)));
    final CrossplaySession session = CrossplaySession.login(client, "alice", "secret");

    session.logout();

    server.verify(
        postRequestedFor(urlEqualTo("/auth/logout"))
            .withRequestBody(equalToJson("{\"refreshToken\":\"r1\"}")));
  }

  @DisplayName("A refused sign-in is explained in the server's words, or else in our own")
  @Test
  void describesErrors() {
    server.stubFor(
        post(urlEqualTo("/auth/login"))
            .withRequestBody(equalToJson("{\"username\":\"bob\",\"password\":\"x\"}"))
            .willReturn(
                aResponse().withStatus(400).withBody("{\"error\":\"Username not allowed\"}")));
    server.stubFor(
        post(urlEqualTo("/auth/login"))
            .withRequestBody(equalToJson("{\"username\":\"alice\",\"password\":\"wrong\"}"))
            .willReturn(aResponse().withStatus(401)));

    final Throwable refused = catchThrowable(() -> CrossplaySession.login(client, "bob", "x"));
    final Throwable wrong = catchThrowable(() -> CrossplaySession.login(client, "alice", "wrong"));

    assertThat(List.of(CrossplaySession.describe(refused), CrossplaySession.describe(wrong)))
        .as("the server says nothing about a wrong password, so that is told in our words")
        .containsExactly("Username not allowed", "Wrong username or password.");
    assertThat(CrossplaySession.describe(new IllegalStateException("no network")))
        .as("anything else is a problem of the connection for the player")
        .isEqualTo("The server cannot be reached.");
  }
}
