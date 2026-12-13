package games.strategy.engine.lobby.crossplay;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import games.strategy.engine.data.GameData;
import games.strategy.engine.data.Territory;
import games.strategy.engine.data.Unit;
import games.strategy.engine.framework.ClientGame;
import games.strategy.net.LocalNoOpMessenger;
import games.strategy.net.Messengers;
import games.strategy.net.websocket.ClientNetworkBridge;
import games.strategy.triplea.delegate.data.PlaceableUnits;
import games.strategy.triplea.delegate.remote.IAbstractMoveDelegate;
import games.strategy.triplea.delegate.remote.IAbstractPlaceDelegate;
import games.strategy.triplea.xml.TestMapGameData;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** What the board's panels ask the engine goes to the server's save or to the server. */
final class CrossplayBridgeTest {
  private final GameData shown = TestMapGameData.REVISED.getGameData();
  private final List<Integer> undone = new ArrayList<>();
  private final List<Territory> placeableAsked = new ArrayList<>();
  private final PlaceableUnits placeable = new PlaceableUnits("Not here");
  private final List<Collection<Unit>> unitsAsked = new ArrayList<>();
  private final CrossplayBridge bridge =
      new CrossplayBridge(
          new ClientGame(
              shown,
              Set.of(),
              Map.of(),
              new Messengers(new LocalNoOpMessenger()),
              ClientNetworkBridge.NO_OP_SENDER),
          TestMapGameData.REVISED::getGameData,
          undone::add,
          this::placeable);

  @DisplayName("Moving, the panel's undo is the answer undo and its moves come from the save")
  @Test
  void movePhase() {
    givenStepOf(IAbstractMoveDelegate.class);
    final IAbstractMoveDelegate<?> delegate = (IAbstractMoveDelegate<?>) bridge.getRemoteDelegate();

    delegate.undoMove(2);

    assertThat(undone).as("the move undone goes to the server by its index").containsExactly(2);
    assertThat(delegate.getMovesMade()).as("the latest save has made no move this phase").isEmpty();
    assertThatThrownBy(delegate::end)
        .as("the server's engine runs the phases, the board never does")
        .isInstanceOf(UnsupportedOperationException.class);
  }

  @DisplayName("Placing, the units placeable in a territory are asked of the server")
  @Test
  void placePhase() {
    givenStepOf(IAbstractPlaceDelegate.class);
    final Territory germany = shown.getMap().getTerritoryOrThrow("Germany");

    final PlaceableUnits answer =
        ((IAbstractPlaceDelegate) bridge.getRemoteDelegate()).getPlaceableUnits(List.of(), germany);

    assertThat(answer).as("the server's answer").isSameAs(placeable);
    assertThat(placeableAsked).as("asked for Germany").containsExactly(germany);
    assertThat(unitsAsked).as("for the units the panel holds").containsExactly(List.of());
  }

  private void givenStepOf(final Class<?> remoteType) {
    while (shown.getSequence().getStep().getDelegate().getRemoteType() == null
        || !remoteType.isAssignableFrom(
            shown.getSequence().getStep().getDelegate().getRemoteType())) {
      shown.getSequence().next();
    }
  }

  private PlaceableUnits placeable(final Collection<Unit> units, final Territory territory) {
    unitsAsked.add(units);
    placeableAsked.add(territory);
    return placeable;
  }
}
