package games.strategy.engine.lobby.crossplay;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import feign.FeignException;
import games.strategy.engine.data.GameData;
import games.strategy.engine.data.Territory;
import games.strategy.engine.data.Unit;
import games.strategy.engine.framework.ClientGame;
import games.strategy.engine.framework.LocalPlayers;
import games.strategy.engine.framework.SaveCatchUp;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Game;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Seat;
import games.strategy.engine.lobby.crossplay.CrossplaySaves.Save;
import games.strategy.engine.lobby.crossplay.CrossplaySocket.Listener;
import games.strategy.engine.player.Player;
import games.strategy.net.LocalNoOpMessenger;
import games.strategy.net.Messengers;
import games.strategy.net.websocket.ClientNetworkBridge;
import games.strategy.triplea.TripleAPlayer;
import games.strategy.triplea.delegate.data.PlaceableUnits;
import games.strategy.triplea.ui.TripleAFrame;
import games.strategy.triplea.ui.display.TripleADisplay;
import java.awt.Frame;
import java.awt.SecondaryLoop;
import java.awt.Toolkit;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;
import javax.annotation.Nullable;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;

/**
 * A game of the TripleA Mobile server, played on TripleA's own board: the server's engine plays it,
 * this computer shows it and answers the server's questions for the player's nations.
 *
 * <p>The board starts from the game's latest save. Every newer save (the server takes one before
 * each question) brings it up to date by replaying what the save adds to the game's history, as a
 * host keeps a network client up to date ({@link SaveCatchUp}); a save that does not continue the
 * board's game opens the board again. A question is answered with the board's own panels and
 * dialogs ({@link CrossplayAsks}); one the server answers itself, eg when the time is up, or that a
 * newer one replaces, is taken from the board. Battles show as the server's events say.
 */
@Slf4j
final class CrossplayTable {
  private static final long PLACEABLE_TIMEOUT_SECONDS = 10;

  private final CrossplaySession session;
  private final CrossplaySocket socket;
  private final String gameId;
  private final Set<String> nations;
  private final JComponent underBoard;
  private final Consumer<String> problem;
  private final Runnable closedTable;
  private final Listener listener = this::received;
  // what changes the board, in the order it came
  private final ExecutorService sync =
      Executors.newSingleThreadExecutor(
          runnable -> {
            final Thread thread = new Thread(runnable, "crossplay-board");
            thread.setDaemon(true);
            return thread;
          });

  private volatile @Nullable Board board;
  private volatile @Nullable Thread asking;
  private final CrossplayQuestions questions = new CrossplayQuestions();
  private volatile @Nullable CompletableFuture<JsonObject> placeableAnswer;
  private volatile boolean closed;

  /** What a running board consists of. */
  private record Board(
      ClientGame game,
      TripleAFrame frame,
      CrossplayAsks asks,
      CrossplayEvents events,
      long version,
      GameData latest) {
    Board newer(final long newerVersion, final GameData newerSave) {
      return new Board(game, frame, asks, events, newerVersion, newerSave);
    }
  }

  private CrossplayTable(
      final CrossplaySession session,
      final CrossplaySocket socket,
      final Game game,
      final JComponent underBoard,
      final Consumer<String> problem,
      final Runnable closedTable) {
    this.session = session;
    this.socket = socket;
    this.underBoard = underBoard;
    this.problem = problem;
    this.closedTable = closedTable;
    gameId = game.id();
    nations =
        game.seats().stream()
            .filter(seat -> session.getUsername().equalsIgnoreCase(seat.username()))
            .map(Seat::nation)
            .collect(Collectors.toSet());
  }

  /**
   * Opens a running game on TripleA's board, in the background; the question that is open for the
   * player is asked at once.
   *
   * @param underBoard A bar across the bottom of the board's window, eg the game's chat.
   * @param problem Gets what went wrong, on the event thread, eg a map that is not installed.
   * @param closedTable Runs on the event thread when the board is gone.
   */
  static CrossplayTable open(
      final CrossplaySession session,
      final CrossplaySocket socket,
      final Game game,
      final JComponent underBoard,
      final Consumer<String> problem,
      final Runnable closedTable) {
    final CrossplayTable table =
        new CrossplayTable(session, socket, game, underBoard, problem, closedTable);
    socket.addListener(table.listener);
    final JsonObject pending = socket.openQuestion(game.id()).orElse(null);
    table.sync.execute(
        () -> {
          table.start();
          if (pending != null) {
            table.question(pending);
          }
        });
    return table;
  }

  /** The board closes, eg the player signed out: the game goes on on the server. */
  void leave() {
    left();
  }

  /**
   * Brings an open board to the front, eg Play clicked again; one still loading comes on its own.
   */
  void toFront() {
    Optional.ofNullable(board)
        .ifPresent(
            shown ->
                SwingUtilities.invokeLater(
                    () -> {
                      // a minimized board opens again
                      shown
                          .frame()
                          .setExtendedState(shown.frame().getExtendedState() & ~Frame.ICONIFIED);
                      shown.frame().toFront();
                    }));
  }

  /** Off the event thread: the latest save, on a new board. */
  private void start() {
    try {
      final Save save = CrossplaySaves.latest(session, gameId);
      final GameData shown = CrossplaySaves.load(save.bytes());
      if (closed) {
        // the player left while the save came
        return;
      }
      final Set<Player> players = new HashSet<>();
      nations.forEach(nation -> players.add(new TripleAPlayer(nation, "Human", true)));
      final Messengers messengers = new Messengers(new LocalNoOpMessenger());
      final ClientGame game =
          new ClientGame(shown, players, Map.of(), messengers, ClientNetworkBridge.NO_OP_SENDER);
      final TripleAFrame frame =
          // a board opened again takes the bar from the one before
          TripleAFrame.create(game, new LocalPlayers(players), underBoard, this::left);
      final CrossplayBridge bridge =
          new CrossplayBridge(game, this::latest, this::undo, this::placeable);
      board =
          new Board(
              game,
              frame,
              new CrossplayAsks(frame, shown, bridge),
              new CrossplayEvents(frame, new TripleADisplay(frame)),
              save.version(),
              // a copy apart from the shown data: the bridge reads the delegates' state from it
              CrossplaySaves.load(save.bytes()));
      if (closed) {
        // the player left while the map loaded
        game.shutDown();
        SwingUtilities.invokeLater(frame::stopGame);
      }
    } catch (final RuntimeException e) {
      log.info("The board of game {} could not open", gameId, e);
      close();
      final String why =
          e.getMessage() != null && !(e instanceof FeignException)
              ? e.getMessage()
              : CrossplaySession.describe(e);
      SwingUtilities.invokeLater(() -> problem.accept(why));
    }
  }

  private GameData latest() {
    final Board current = board;
    if (current == null) {
      throw new IllegalStateException("The board is not open");
    }
    return current.latest();
  }

  /** What the server says about this game, on the event thread: handled in the order it came. */
  private void received(final String type, final JsonObject message) {
    // a message that was on its way when the board closed
    if (closed) {
      return;
    }
    // these two name the question, not the game
    if ("placeable_result".equals(type)) {
      final CompletableFuture<JsonObject> waiting = placeableAnswer;
      // another board may wait for one too: this one asked about its open question
      if (waiting != null && questions.isOpen(message.get("questionId").getAsLong())) {
        waiting.complete(message);
      }
      return;
    }
    if ("rejected".equals(type)) {
      if (questions.wasAnswered(message.get("questionId").getAsLong())) {
        // the server asks again, the next question follows
        later(() -> rejected(message.get("reason").getAsString()));
      }
      return;
    }
    if (!message.has("gameId") || !gameId.equals(message.get("gameId").getAsString())) {
      return;
    }
    switch (type) {
      case "game_version" -> later(() -> catchUp(message.get("version").getAsLong()));
      case "question" -> later(() -> question(message));
      case "game_event" -> later(() -> event(message.getAsJsonObject("event")));
      case "notice" -> later(() -> notice(message));
      default -> {
        // eg the banner of a defender's question: the question itself follows
      }
    }
  }

  private void later(final Runnable work) {
    try {
      sync.execute(work);
    } catch (final RejectedExecutionException e) {
      // the board closed meanwhile, eg it could not open
      log.debug("Board of game {} closed", gameId, e);
    }
  }

  private void rejected(final String reason) {
    final Board current = board;
    if (current != null) {
      current.frame().notifyErrorOffEdt(reason);
    }
  }

  /**
   * Brings the board up to the server's save of a version, if it is behind it. A newer save means
   * the open question was answered, by the board, on another device, by a standing order or when
   * its time ran out: the board stops waiting for it (the server saves before its next question).
   */
  private void catchUp(final long version) {
    final Board current = board;
    if (current == null || closed || version <= current.version()) {
      return;
    }
    cancelQuestion();
    try {
      final Save save = CrossplaySaves.latest(session, gameId);
      if (save.version() <= current.version()) {
        return;
      }
      final GameData newer = CrossplaySaves.load(save.bytes());
      if (SaveCatchUp.catchUp(current.game(), newer)) {
        board = current.newer(save.version(), newer);
      } else {
        // eg an undo the history does not continue: the board starts again from the save
        reopen();
      }
    } catch (final RuntimeException e) {
      // the replay may have stopped halfway: the board starts again from the save
      log.info("Game {} could not be brought up to save {}", gameId, version, e);
      reopen();
    }
  }

  private void reopen() {
    final Board old = board;
    board = null;
    cancelQuestion();
    if (old != null) {
      old.game().shutDown();
      SwingUtilities.invokeLater(old.frame()::stopGame);
    }
    start();
  }

  /** A question for one of the player's nations: the board answers it, in the background. */
  private void question(final JsonObject question) {
    if (!nations.contains(question.get("seat").getAsString())) {
      return;
    }
    final long version = question.get("version").getAsLong();
    catchUp(version);
    final Board current = board;
    if (current == null || closed || !CrossplayQuestions.isCurrent(version, current.version())) {
      return;
    }
    cancelQuestion();
    current
        .events()
        .showBattleAsked(
            question.getAsJsonObject("ask"), current.latest(), current.game().getData());
    final long id = question.get("id").getAsLong();
    questions.open(id);
    final Thread thread =
        new Thread(
            () -> {
              try {
                final JsonObject reply = current.asks().answer(question.getAsJsonObject("ask"));
                if (!Thread.currentThread().isInterrupted()) {
                  answer(id, reply);
                }
              } catch (final RuntimeException e) {
                if (!Thread.currentThread().isInterrupted()) {
                  log.error("The question {} of game {} could not be answered", id, gameId, e);
                }
              }
            },
            "crossplay-question");
    thread.setDaemon(true);
    asking = thread;
    thread.start();
  }

  private void answer(final long questionId, final JsonObject reply) {
    if (!questions.answer(questionId)) {
      // replaced or answered elsewhere meanwhile
      return;
    }
    final JsonObject answer = new JsonObject();
    answer.addProperty("type", "answer");
    answer.addProperty("questionId", questionId);
    answer.add("reply", reply);
    if (socket.send(answer)) {
      socket.answered(gameId, questionId);
    } else {
      // the server asks the open question again when the connection is back
      log.info("No connection: the answer to question {} of game {} waits", questionId, gameId);
      final Board current = board;
      if (current != null) {
        current
            .frame()
            .notifyErrorOffEdt(
                "No connection to the server: the move was not sent. The question comes again"
                    + " when the cross-platform page is connected.");
      }
    }
  }

  /** The board's open question is over, eg replaced: what the player was doing is taken back. */
  private void cancelQuestion() {
    questions.cancel();
    final Thread thread = asking;
    asking = null;
    if (thread != null) {
      thread.interrupt();
    }
  }

  /** A move or placement of the phase is taken back: the answer to the open question. */
  private void undo(final int index) {
    final long id = questions.openId();
    final JsonObject reply = new JsonObject();
    reply.addProperty("type", "undo");
    reply.addProperty("index", index);
    answer(id, reply);
    cancelQuestion();
  }

  /** Which of the units the server lets the player place in a territory now. */
  private PlaceableUnits placeable(final Collection<Unit> units, final Territory territory) {
    final long id = questions.openId();
    if (!questions.isOpen(id)) {
      return new PlaceableUnits("No placement is open");
    }
    final CompletableFuture<JsonObject> result = new CompletableFuture<>();
    placeableAnswer = result;
    final JsonObject query = new JsonObject();
    query.addProperty("type", "placeable_query");
    query.addProperty("questionId", id);
    query.addProperty("territory", territory.getName());
    final JsonArray ids = new JsonArray();
    units.forEach(unit -> ids.add(unit.getId().toString()));
    query.add("units", ids);
    if (!socket.send(query)) {
      return new PlaceableUnits("No connection to the server");
    }
    if (SwingUtilities.isEventDispatchThread()) {
      // the place panel asks on the event thread, which also brings the server's answer: it goes
      // on handling events until the answer is there
      final SecondaryLoop waiting =
          Toolkit.getDefaultToolkit().getSystemEventQueue().createSecondaryLoop();
      result.whenComplete((answer, error) -> waiting.exit());
      CompletableFuture.delayedExecutor(PLACEABLE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
          .execute(waiting::exit);
      if (!result.isDone()) {
        waiting.enter();
      }
    }
    try {
      // on the event thread the waiting is over: the answer is there or did not come in time
      final JsonObject answer =
          SwingUtilities.isEventDispatchThread()
              ? result.get(1, TimeUnit.MILLISECONDS)
              : result.get(PLACEABLE_TIMEOUT_SECONDS, TimeUnit.SECONDS);
      if (answer.has("error") && !answer.get("error").isJsonNull()) {
        return new PlaceableUnits(answer.get("error").getAsString());
      }
      final GameData shown = territory.getData();
      final List<Unit> placeable =
          StreamSupport.stream(answer.getAsJsonArray("units").spliterator(), false)
              .map(unitId -> shown.getUnits().get(UUID.fromString(unitId.getAsString())))
              .filter(Objects::nonNull)
              .toList();
      return new PlaceableUnits(placeable, answer.get("maxUnits").getAsInt());
    } catch (final InterruptedException e) {
      Thread.currentThread().interrupt();
      return new PlaceableUnits("The server did not answer");
    } catch (final ExecutionException | TimeoutException e) {
      return new PlaceableUnits("The server did not answer");
    } finally {
      placeableAnswer = null;
    }
  }

  private void notice(final JsonObject message) {
    final Board current = board;
    if (current != null && nations.contains(message.get("seat").getAsString())) {
      current.asks().notice(message.getAsJsonObject("note"));
    }
  }

  private void event(final JsonObject event) {
    final Board current = board;
    if (current != null) {
      current.events().show(event, current.game().getData());
    }
  }

  /**
   * The player left the board (Leave game): the game window closes, which a network client's
   * display would do. The game goes on on the server.
   */
  private void left() {
    final Board current = board;
    close();
    if (current != null) {
      SwingUtilities.invokeLater(current.frame()::stopGame);
    }
  }

  private synchronized void close() {
    // left and failed both close: the browser hears of it once
    if (closed) {
      return;
    }
    closed = true;
    cancelQuestion();
    socket.removeListener(listener);
    SwingUtilities.invokeLater(closedTable);
    sync.shutdown();
  }
}
