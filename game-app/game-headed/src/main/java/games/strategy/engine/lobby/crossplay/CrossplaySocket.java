package games.strategy.engine.lobby.crossplay;

import com.google.common.annotations.VisibleForTesting;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import javax.annotation.Nullable;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;

/**
 * The live connection to the TripleA Mobile server ({@code /ws}, its {@code Messages.kt}): what
 * changes without the player asking, eg a chat message, a friend coming online or a game of the
 * lobby, and what the player sends at once, eg a chat message. The server ends a connection with
 * the access token it was opened with, after some minutes; it is opened again with a fresh one.
 *
 * <p>Every message is a JSON object with its kind as {@code type}, eg {@code chat_message}; the
 * listeners get it on the event thread. Two kinds are the client's own: {@link #CONNECTED} and
 * {@link #DISCONNECTED}.
 */
@Slf4j
final class CrossplaySocket {
  /** The connection is open (again): what was missed meanwhile is read with a request. */
  static final String CONNECTED = "connected";

  /** The connection closed; it is opened again unless the socket was closed. */
  static final String DISCONNECTED = "disconnected";

  /** The server does not talk to this version of the client, and closes the connection. */
  static final String UPDATE_REQUIRED = "update_required";

  /** The version of the messages this client speaks; the server's is in {@code Protocol.kt}. */
  private static final int PROTOCOL_VERSION = 6;

  /**
   * The engine version the server runs its games with. The server only talks to a client that names
   * it; chat and the lobby do not depend on the engine.
   */
  private static final String ENGINE_BASE_TAG = "2026-10.16.15815";

  private static final Duration AFTER_CLOSE = Duration.ofSeconds(1);
  private static final Duration AFTER_FAILURE = Duration.ofSeconds(15);
  private static final Gson GSON = new Gson();

  /** Gets every message of the server, on the event thread. */
  @FunctionalInterface
  interface Listener {
    /**
     * @param type The kind of the message, eg {@code chat_message}.
     * @param message The whole message; read it with {@link CrossplaySocket#decode}.
     */
    void received(String type, JsonObject message);
  }

  private final URI uri;
  private final CrossplaySession session;
  private final Duration afterClose;
  private final Duration afterFailure;
  private final List<Listener> listeners = new CopyOnWriteArrayList<>();
  // the open question by game id; a board forgets its answered one from its own thread
  private final Map<String, JsonObject> questions = new ConcurrentHashMap<>();
  // the latest save's version by game id; on the event thread
  private final Map<String, Long> versions = new HashMap<>();
  private final HttpClient http = HttpClient.newHttpClient();
  private volatile @Nullable WebSocket socket;
  private volatile boolean closed;
  private volatile long openedAt;
  // a WebSocket takes one message at a time
  private CompletableFuture<?> sending = CompletableFuture.completedFuture(null);

  /**
   * @param server The address of the server's REST API, eg {@code https://play.triplea-mobile.de}.
   */
  CrossplaySocket(final URI server, final CrossplaySession session) {
    this(server, session, AFTER_CLOSE, AFTER_FAILURE);
  }

  /**
   * @param afterClose How long after the server closed a connection the next one is opened.
   * @param afterFailure The same after a connection that failed, or that the server closed at once.
   */
  @VisibleForTesting
  CrossplaySocket(
      final URI server,
      final CrossplaySession session,
      final Duration afterClose,
      final Duration afterFailure) {
    uri = socketUri(server);
    this.session = session;
    this.afterClose = afterClose;
    this.afterFailure = afterFailure;
  }

  @VisibleForTesting
  static URI socketUri(final URI server) {
    final String address = server.toString().replaceFirst("^http", "ws");
    return URI.create(address + (address.endsWith("/") ? "" : "/") + "ws");
  }

  void addListener(final Listener listener) {
    listeners.add(listener);
  }

  void removeListener(final Listener listener) {
    listeners.remove(listener);
  }

  /**
   * The question of a game that is open for the player, if one came on this connection: the server
   * sends it once, also before the player opens the game's board. A newer save of the game means
   * that it was answered, eg on the phone, or replaced. On the event thread.
   */
  Optional<JsonObject> openQuestion(final String gameId) {
    return Optional.ofNullable(questions.get(gameId))
        .filter(
            question -> question.get("version").getAsLong() >= versions.getOrDefault(gameId, 0L));
  }

  /** The board answered the open question of a game: it is not asked again before the next one. */
  void answered(final String gameId, final long questionId) {
    // the server's next question may already be here
    questions.computeIfPresent(
        gameId, (game, question) -> question.get("id").getAsLong() == questionId ? null : question);
  }

  /** Remembers what the boards need of messages that came before they opened. */
  private void remember(final String type, final JsonObject message) {
    if (!message.has("gameId")
        || !message.has("version")
        || ("question".equals(type) && !message.has("id"))) {
      // a question or new save names both; other messages are of no concern to a board
      return;
    }
    switch (type) {
      case "question" -> questions.put(message.get("gameId").getAsString(), message);
      case "game_version" ->
          versions.merge(
              message.get("gameId").getAsString(), message.get("version").getAsLong(), Math::max);
      default -> {
        // of no concern to a board
      }
    }
  }

  /** Opens the connection in the background and keeps it open until {@link #close}. */
  void connect() {
    if (closed) {
      return;
    }
    http.newWebSocketBuilder()
        .header("Authorization", "Bearer " + session.accessToken())
        .buildAsync(uri, new Receiver())
        .exceptionally(
            error -> {
              log.info("No connection to the cross-platform server: {}", error.getMessage());
              connectLater(afterFailure);
              return null;
            });
  }

  private void connectLater(final Duration delay) {
    if (closed) {
      return;
    }
    CompletableFuture.runAsync(
            () -> {
              // closed meanwhile, eg the player left: a request would trade in the kept sign-in
              if (closed) {
                return;
              }
              // any request that goes through leaves a fresh token behind
              session.call(CrossplayClient::account);
              connect();
            },
            CompletableFuture.delayedExecutor(delay.toMillis(), TimeUnit.MILLISECONDS))
        .exceptionally(
            error -> {
              // signed out: the screen asks the player to sign in again, which opens a new socket
              if (!CrossplaySession.isSignedOut(error)) {
                connectLater(afterFailure);
              }
              return null;
            });
  }

  /**
   * Sends a chat message; the server answers with it as a {@code chat_message}, or with a {@code
   * chat_error}.
   *
   * @param channel {@code lobby}, {@code game:<game id>} or the private channel of a friend.
   * @return false if there is no connection right now; the message is not sent later.
   */
  boolean sendChat(final String channel, final String text) {
    final JsonObject message = new JsonObject();
    message.addProperty("type", "chat_send");
    message.addProperty("channel", channel);
    message.addProperty("text", text);
    return send(message);
  }

  /**
   * Sends a message of the game protocol, eg an {@code answer}.
   *
   * @return false if there is no connection right now; the message is not sent later.
   */
  synchronized boolean send(final JsonObject message) {
    final WebSocket open = socket;
    if (open == null || open.isOutputClosed()) {
      return false;
    }
    sending =
        sending
            .handle((sent, error) -> open)
            .thenCompose(webSocket -> webSocket.sendText(GSON.toJson(message), true));
    return true;
  }

  /**
   * Asks the server for a sign of life. A connection that died without a word, eg after a change of
   * network, only notices it when something sent stays unanswered, and is opened again then.
   */
  void ping() {
    final WebSocket open = socket;
    if (open != null && !open.isOutputClosed()) {
      // a ping still on its way is refused: the next one is soon enough
      open.sendPing(ByteBuffer.allocate(0)).exceptionally(error -> null);
    }
  }

  /** Ends the connection for good. */
  void close() {
    closed = true;
    final WebSocket open = socket;
    if (open != null) {
      open.sendClose(WebSocket.NORMAL_CLOSURE, "").exceptionally(error -> null);
    }
  }

  private void publish(final String type) {
    final JsonObject message = new JsonObject();
    message.addProperty("type", type);
    SwingUtilities.invokeLater(() -> received(message.toString()));
  }

  /** Tells the listeners a message of the server; one that is not readable is dropped. */
  @VisibleForTesting
  void received(final String text) {
    final JsonObject message;
    final String type;
    try {
      message = JsonParser.parseString(text).getAsJsonObject();
      type = message.get("type").getAsString();
    } catch (final JsonParseException
        | IllegalStateException
        | UnsupportedOperationException
        | NullPointerException unreadable) {
      log.info("Dropped a message of the cross-platform server: {}", unreadable.getMessage());
      return;
    }
    if (UPDATE_REQUIRED.equals(type)) {
      // the server closes the connection of a version it does not talk to: not opened again
      closed = true;
    }
    remember(type, message);
    listeners.forEach(
        listener -> {
          // a message missing a field the listener reads must not keep it from the others
          try {
            listener.received(type, message);
          } catch (final RuntimeException e) {
            log.info("A {} message of the cross-platform server could not be read", type, e);
          }
        });
  }

  /** Reads a message as a record of its components, eg a {@code chat_message}. */
  static <T> T decode(final JsonObject message, final Class<T> type) {
    return GSON.fromJson(message, type);
  }

  private final class Receiver implements WebSocket.Listener {
    private final StringBuilder parts = new StringBuilder();

    @Override
    public void onOpen(final WebSocket webSocket) {
      if (closed) {
        webSocket.abort();
        return;
      }
      // known before any message or close of this connection arrives
      openedAt = System.nanoTime();
      socket = webSocket;
      final JsonObject hello = new JsonObject();
      hello.addProperty("type", "hello");
      hello.addProperty("protocolVersion", PROTOCOL_VERSION);
      hello.addProperty("engineBaseTag", ENGINE_BASE_TAG);
      send(hello);
      publish(CONNECTED);
      webSocket.request(1);
    }

    @Override
    public CompletionStage<?> onText(
        final WebSocket webSocket, final CharSequence data, final boolean last) {
      parts.append(data);
      if (last) {
        final String text = parts.toString();
        parts.setLength(0);
        SwingUtilities.invokeLater(() -> received(text));
      }
      webSocket.request(1);
      return null;
    }

    @Override
    public CompletionStage<?> onClose(
        final WebSocket webSocket, final int statusCode, final String reason) {
      ended(webSocket, afterClose);
      return null;
    }

    @Override
    public void onError(final WebSocket webSocket, final Throwable error) {
      log.info("The connection to the cross-platform server broke: {}", error.getMessage());
      ended(webSocket, afterFailure);
    }

    private void ended(final WebSocket webSocket, final Duration untilNext) {
      if (socket == webSocket) {
        socket = null;
        publish(DISCONNECTED);
        // a server that closes every new connection at once is not asked every second
        final boolean closedAtOnce = System.nanoTime() - openedAt < afterFailure.toNanos();
        connectLater(closedAtOnce ? afterFailure : untilNext);
      }
    }
  }
}
