package games.strategy.engine.lobby.crossplay;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.mock;

import com.github.tomakehurst.wiremock.WireMockServer;
import games.strategy.engine.lobby.crossplay.CrossplayClient.ChatMessage;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Tokens;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class CrossplaySocketTest {
  private static final Duration SOON = Duration.ofMillis(200);
  private static final String AUTHORIZATION = "Authorization";

  private final WireMockServer rest = new WireMockServer(0);
  private final CrossplaySocket socket =
      new CrossplaySocket(
          URI.create("http://localhost:1"),
          CrossplaySession.newSession(
              mock(CrossplayClient.class), new Tokens("a1", "r1", "alice", false, null)));
  private TestServer server;
  private CrossplaySocket connected;

  @AfterEach
  void closeEverything() throws IOException {
    Optional.ofNullable(connected).ifPresent(CrossplaySocket::close);
    if (server != null) {
      server.close();
    }
    rest.stop();
  }

  @DisplayName("The socket is at /ws of the server, encrypted when the server's address is")
  @Test
  void socketAddress() {
    assertThat(
            List.of(
                CrossplaySocket.socketUri(URI.create("https://play.triplea-mobile.de")),
                CrossplaySocket.socketUri(URI.create("http://localhost:8085/"))))
        .as("http becomes ws, https becomes wss")
        .containsExactly(
            URI.create("wss://play.triplea-mobile.de/ws"), URI.create("ws://localhost:8085/ws"));
  }

  @DisplayName("A message of the server reaches the listeners with its kind, readable as a record")
  @Test
  void messageReachesListeners() {
    final List<Object> received = new ArrayList<>();
    socket.addListener(
        (type, message) -> {
          received.add(type);
          received.add(CrossplaySocket.decode(message, ChatMessage.class));
        });

    socket.received(
        "{\"type\":\"chat_message\",\"id\":7,\"channel\":\"lobby\",\"username\":\"bob\","
            + "\"text\":\"hi\",\"sentAt\":1700000000000}");

    assertThat(received)
        .as("the kind tells a chat message from eg a presence")
        .containsExactly(
            "chat_message", new ChatMessage(7, "lobby", "bob", "hi", 1_700_000_000_000L));
  }

  @DisplayName("A message that is not readable is dropped, the next one still arrives")
  @Test
  void unreadableMessageIsDropped() {
    final List<String> kinds = new ArrayList<>();
    socket.addListener((type, message) -> kinds.add(type));

    socket.received("not json");
    socket.received("[1, 2]");
    socket.received("{\"noType\":true}");
    socket.received("{\"type\":{}}");
    socket.received("{\"type\":\"presence\",\"username\":\"bob\",\"online\":true}");

    assertThat(kinds)
        .as("a broken message must not end the live updates")
        .containsExactly("presence");
  }

  @DisplayName("The open question of a game stays for its board until a newer save of the game")
  @Test
  void openQuestionUntilNewerSave() {
    socket.received("{\"type\":\"game_version\",\"gameId\":\"g1\",\"version\":4}");
    socket.received(
        "{\"type\":\"question\",\"id\":7,\"gameId\":\"g1\",\"seat\":\"Germans\",\"version\":4,"
            + "\"ask\":{\"type\":\"end_turn\",\"player\":\"Germans\"}}");

    assertThat(socket.openQuestion("g1").map(question -> question.get("id").getAsLong()))
        .as("asked before the board opened: the board asks it")
        .contains(7L);
    assertThat(socket.openQuestion("g2")).as("no question in another game").isEmpty();

    socket.received("{\"type\":\"game_version\",\"gameId\":\"g1\",\"version\":5}");

    assertThat(socket.openQuestion("g1"))
        .as("answered meanwhile, eg on the phone: the server saved again")
        .isEmpty();
  }

  @DisplayName("A question the board answered is not asked again; a broken one is not kept")
  @Test
  void answeredQuestionIsForgotten() {
    socket.received(
        "{\"type\":\"question\",\"id\":7,\"gameId\":\"g1\",\"seat\":\"Germans\",\"version\":4,"
            + "\"ask\":{\"type\":\"end_turn\",\"player\":\"Germans\"}}");

    socket.answered("g1", 7);
    socket.received("{\"type\":\"question\",\"id\":8,\"gameId\":\"g2\"}");
    socket.received(
        "{\"type\":\"question\",\"id\":9,\"gameId\":\"g3\",\"seat\":\"Germans\",\"version\":4,"
            + "\"ask\":{\"type\":\"end_turn\",\"player\":\"Germans\"}}");
    socket.answered("g3", 7);

    assertThat(socket.openQuestion("g1"))
        .as("answered on the board before the server saved again")
        .isEmpty();
    assertThat(socket.openQuestion("g3"))
        .as("the answer to an earlier question does not drop the next one")
        .isPresent();
    assertThat(socket.openQuestion("g2")).as("a question without its version").isEmpty();
  }

  @DisplayName("Without a connection a chat message is not sent")
  @Test
  void notConnected() {
    assertThat(socket.sendChat("lobby", "hi"))
        .as("the chat says so and keeps the text; nothing is sent later behind the player's back")
        .isFalse();
  }

  @DisplayName("A connection names the player's token and the client's version to the server")
  @Test
  void connectSaysHello() throws Exception {
    server = TestServer.newStayingOpen();
    final List<String> kinds = new CopyOnWriteArrayList<>();
    connected = newSocket(SOON);
    connected.addListener((type, message) -> kinds.add(type));

    connected.connect();

    await().atMost(Duration.ofSeconds(10)).until(() -> !server.hellos.isEmpty());
    assertThat(server.authorizations).as("the token of the sign-in").containsExactly("Bearer a1");
    assertThat(server.hellos.get(0))
        .as("the server closes the connection of a client that does not say this first")
        .contains("\"type\":\"hello\"", "\"protocolVersion\":6", "\"engineBaseTag\":\"");
    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () ->
                assertThat(kinds)
                    .as("the listeners learn that live updates work")
                    .containsExactly(CrossplaySocket.CONNECTED));
  }

  @DisplayName("A ping asks the server for a sign of life; without a connection nothing happens")
  @Test
  void pingReachesTheServer() throws Exception {
    server = TestServer.newStayingOpen();
    connected = newSocket(SOON);
    connected.ping();
    connected.connect();
    await().atMost(Duration.ofSeconds(10)).until(() -> !server.hellos.isEmpty());

    connected.ping();

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () ->
                assertThat(server.later)
                    .as("a connection that died without a word only notices it by sending")
                    .containsExactly(TestServer.PING));
  }

  @DisplayName("After the server closed the connection, the next one is opened with a fresh token")
  @Test
  void reconnectsWithFreshToken() throws Exception {
    server = TestServer.newClosingAfter();
    connected = newSocket(SOON);
    givenTokenThatExpired();

    connected.connect();

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () ->
                assertThat(server.authorizations)
                    .as("the server ends a connection with its token, after some minutes")
                    .startsWith("Bearer a1", "Bearer a2"));
  }

  @DisplayName("A closed socket does not connect again")
  @Test
  void closeEndsTheConnection() throws Exception {
    server = TestServer.newStayingOpen();
    connected = newSocket(SOON);
    connected.connect();
    await().atMost(Duration.ofSeconds(10)).until(() -> !server.hellos.isEmpty());

    connected.close();

    await()
        .during(SOON.multipliedBy(4))
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () ->
                assertThat(server.authorizations)
                    .as("leaving the page or logging out ends the live connection for good")
                    .hasSize(1));
  }

  @DisplayName("A server that does not talk to this version is not asked again")
  @Test
  void updateRequiredEndsTheConnection() throws Exception {
    server = TestServer.newClosingAfter("{\"type\":\"update_required\",\"minProtocolVersion\":7}");
    final List<String> kinds = new CopyOnWriteArrayList<>();
    connected = newSocket(SOON);
    connected.addListener((type, message) -> kinds.add(type));

    connected.connect();

    await()
        .atMost(Duration.ofSeconds(10))
        .until(() -> kinds.contains(CrossplaySocket.UPDATE_REQUIRED));
    await()
        .during(SOON.multipliedBy(4))
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () ->
                assertThat(server.authorizations)
                    .as("it would answer the same every time; the page says what is missing")
                    .hasSize(1));
  }

  /** A socket of alice to the test server, with the REST API beside it for fresh tokens. */
  private CrossplaySocket newSocket(final Duration untilNextConnection) {
    rest.start();
    rest.stubFor(get(urlEqualTo("/account")).willReturn(okJson("{\"username\":\"alice\"}")));
    return new CrossplaySocket(
        URI.create("http://localhost:" + server.port()),
        CrossplaySession.newSession(
            CrossplayClient.newClient(URI.create(rest.baseUrl())),
            new Tokens("a1", "r1", "alice", false, null)),
        untilNextConnection,
        untilNextConnection);
  }

  private void givenTokenThatExpired() {
    rest.stubFor(
        get(urlEqualTo("/account"))
            .withHeader(AUTHORIZATION, equalTo("Bearer a1"))
            .atPriority(1)
            .willReturn(aResponse().withStatus(401)));
    rest.stubFor(
        post(urlEqualTo("/auth/refresh"))
            .willReturn(
                okJson("{\"accessToken\":\"a2\",\"refreshToken\":\"r2\",\"username\":\"alice\"}")));
  }

  /**
   * A WebSocket server of a few lines: the handshake, the client's first message, then its own
   * messages, and either the close or waiting for the client's.
   */
  private static final class TestServer implements AutoCloseable {
    static final int PING = 9;
    private static final int TEXT = 1;
    private static final int CLOSE = 8;

    final List<String> authorizations = new CopyOnWriteArrayList<>();
    final List<String> hellos = new CopyOnWriteArrayList<>();

    /** The kinds of the frames after the hello. */
    final List<Integer> later = new CopyOnWriteArrayList<>();

    private final ServerSocket listening = new ServerSocket(0);
    private final List<String> messages;
    private final boolean closing;

    private TestServer(final List<String> messages, final boolean closing) throws IOException {
      this.messages = messages;
      this.closing = closing;
      final Thread serving = new Thread(this::serve, "test websocket server");
      serving.setDaemon(true);
      serving.start();
    }

    /** Keeps every connection until the client closes it. */
    static TestServer newStayingOpen() throws IOException {
      return new TestServer(List.of(), false);
    }

    /** Sends these messages to every connection and closes it. */
    static TestServer newClosingAfter(final String... messages) throws IOException {
      return new TestServer(List.of(messages), true);
    }

    int port() {
      return listening.getLocalPort();
    }

    private void serve() {
      while (!listening.isClosed()) {
        try (Socket connection = listening.accept()) {
          serve(connection.getInputStream(), connection.getOutputStream());
        } catch (final IOException expected) {
          // the test is over, or the client went away
        }
      }
    }

    private void serve(final InputStream in, final OutputStream out) throws IOException {
      String key = "";
      for (String line = readLine(in); !line.isEmpty(); line = readLine(in)) {
        final String value = line.substring(line.indexOf(':') + 1).strip();
        final String name = line.toLowerCase(Locale.ROOT);
        if (name.startsWith("sec-websocket-key:")) {
          key = value;
        } else if (name.startsWith("authorization:")) {
          authorizations.add(value);
        }
      }
      out.write(
          ("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n"
                  + "Sec-WebSocket-Accept: "
                  + accept(key)
                  + "\r\n\r\n")
              .getBytes(StandardCharsets.US_ASCII));
      out.flush();
      readFrame(in).ifPresent(hello -> hellos.add(hello.text()));
      for (final String message : messages) {
        writeFrame(out, TEXT, message.getBytes(StandardCharsets.UTF_8));
      }
      if (closing) {
        // 1000: a normal closure
        writeFrame(out, CLOSE, new byte[] {0x03, (byte) 0xE8});
      }
      // until the client closes too
      Optional<Frame> frame = readFrame(in);
      while (frame.isPresent() && frame.get().opcode() != CLOSE) {
        later.add(frame.get().opcode());
        frame = readFrame(in);
      }
    }

    private static String readLine(final InputStream in) throws IOException {
      final StringBuilder line = new StringBuilder();
      for (int next = in.read(); next != '\n' && next != -1; next = in.read()) {
        if (next != '\r') {
          line.append((char) next);
        }
      }
      return line.toString();
    }

    private static String accept(final String key) {
      try {
        return Base64.getEncoder()
            .encodeToString(
                MessageDigest.getInstance("SHA-1")
                    .digest(
                        (key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11")
                            .getBytes(StandardCharsets.US_ASCII)));
      } catch (final NoSuchAlgorithmException e) {
        throw new IllegalStateException(e);
      }
    }

    /** A frame of the client: masked, and in these tests shorter than 126 bytes. */
    private static Optional<Frame> readFrame(final InputStream in) throws IOException {
      final int first = in.read();
      final int second = in.read();
      if (second < 0) {
        return Optional.empty();
      }
      final byte[] mask = in.readNBytes(4);
      final byte[] payload = in.readNBytes(second & 0x7F);
      for (int i = 0; i < payload.length; i++) {
        payload[i] ^= mask[i % 4];
      }
      return Optional.of(new Frame(first & 0x0F, new String(payload, StandardCharsets.UTF_8)));
    }

    private static void writeFrame(final OutputStream out, final int opcode, final byte[] payload)
        throws IOException {
      // 0x80: the whole message in this frame
      out.write(0x80 | opcode);
      out.write(payload.length);
      out.write(payload);
      out.flush();
    }

    @Override
    public void close() throws IOException {
      listening.close();
    }

    private record Frame(int opcode, String text) {}
  }
}
