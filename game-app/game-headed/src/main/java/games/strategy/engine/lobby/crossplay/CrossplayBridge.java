package games.strategy.engine.lobby.crossplay;

import games.strategy.engine.data.GameData;
import games.strategy.engine.data.Territory;
import games.strategy.engine.data.Unit;
import games.strategy.engine.delegate.IDelegate;
import games.strategy.engine.framework.GameDataUtils;
import games.strategy.engine.framework.IGame;
import games.strategy.engine.message.IRemote;
import games.strategy.engine.player.PlayerBridge;
import games.strategy.triplea.delegate.data.PlaceableUnits;
import games.strategy.triplea.delegate.remote.IAbstractMoveDelegate;
import java.lang.reflect.Proxy;
import java.util.Collection;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.IntConsumer;
import java.util.function.Supplier;
import javax.annotation.Nullable;

/**
 * What the board's panels ask the engine, eg the moves made so far, which units can be placed
 * where, or to undo a move: the server's engine plays the game, so the answers come from its latest
 * save or from the server itself. The rest is never asked of a delegate by a panel.
 */
final class CrossplayBridge extends PlayerBridge {
  private final IGame game;
  private final Supplier<GameData> latest;
  private final IntConsumer undo;
  private final BiFunction<Collection<Unit>, Territory, PlaceableUnits> placeable;

  /**
   * @param latest The latest save of the game, whose delegates know eg the moves made.
   * @param undo Undoes the move or placement of an index, the answer to the open question.
   * @param placeable Asks the server which of the units can be placed in a territory.
   */
  CrossplayBridge(
      final IGame game,
      final Supplier<GameData> latest,
      final IntConsumer undo,
      final BiFunction<Collection<Unit>, Territory, PlaceableUnits> placeable) {
    super(game);
    this.game = game;
    this.latest = latest;
    this.undo = undo;
    this.placeable = placeable;
  }

  @Override
  public IRemote getRemoteDelegate() {
    final IDelegate delegate = game.getData().getSequence().getStep().getDelegate();
    final Class<? extends IRemote> type = delegate.getRemoteType();
    return type.cast(
        Proxy.newProxyInstance(
            type.getClassLoader(),
            new Class<?>[] {type},
            (proxy, method, args) ->
                switch (method.getName()) {
                  case "getMovesMade" -> movesMade(delegate.getName());
                  case "undoMove" -> {
                    undo.accept((Integer) args[0]);
                    yield null;
                  }
                  case "getPlaceableUnits" ->
                      placeable.apply(castUnits(args[0]), (Territory) args[1]);
                  // nobody posts turn summaries of these games
                  case "getHasPostedTurnSummary" -> false;
                  case "toString" -> "the server's " + delegate.getName();
                  case "hashCode" -> System.identityHashCode(proxy);
                  case "equals" -> proxy == args[0];
                  default ->
                      throw new UnsupportedOperationException(
                          method.getName() + " is not available in cross-platform games");
                }));
  }

  /** Edit mode is not offered in cross-platform games. */
  @Override
  public @Nullable IRemote getRemotePersistentDelegate(final String name) {
    return null;
  }

  /** The moves (or placements) of the phase so far, from the server's latest save. */
  private List<?> movesMade(final String delegateName) {
    final GameData save = latest.get();
    final IDelegate delegate = save.getDelegate(delegateName);
    if (!(delegate instanceof IAbstractMoveDelegate<?> moves)) {
      return List.of();
    }
    try (GameData.Unlocker ignored = save.acquireReadLock()) {
      // the panel draws them with the units of the shown game
      return GameDataUtils.translateIntoOtherGameData(moves.getMovesMade(), game.getData());
    }
  }

  @SuppressWarnings("unchecked")
  private static Collection<Unit> castUnits(final Object units) {
    return (Collection<Unit>) units;
  }
}
