package games.strategy.engine.framework;

import static games.strategy.triplea.delegate.GameDataTestUtil.germans;
import static games.strategy.triplea.delegate.GameDataTestUtil.infantry;
import static games.strategy.triplea.delegate.GameDataTestUtil.territory;
import static org.assertj.core.api.Assertions.assertThat;

import games.strategy.engine.data.Change;
import games.strategy.engine.data.GameData;
import games.strategy.engine.data.GameStep;
import games.strategy.engine.data.Unit;
import games.strategy.engine.data.changefactory.ChangeFactory;
import games.strategy.engine.history.EventChild;
import games.strategy.engine.history.HistoryNode;
import games.strategy.engine.history.HistoryWriter;
import games.strategy.net.LocalNoOpMessenger;
import games.strategy.net.Messengers;
import games.strategy.net.websocket.ClientNetworkBridge;
import games.strategy.triplea.settings.ClientSetting;
import games.strategy.triplea.xml.TestMapGameData;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.sonatype.goodies.prefs.memory.MemoryPreferences;

final class SaveCatchUpTest {
  private final GameData base = TestMapGameData.REVISED.getGameData();

  @BeforeEach
  void givenGameAtFirstStep() {
    // translating new units reads a client setting
    ClientSetting.setPreferences(new MemoryPreferences());
    startStep(base);
  }

  @AfterEach
  void resetClientSettingPreferences() {
    ClientSetting.resetPreferences();
  }

  @DisplayName("A newer save brings the shown game to its units, history and step")
  @Test
  void catchesUpWithNewerSave() {
    final GameData shown = save(base);
    final ClientGame game = newClientGame(shown);
    final GameData played = save(base);
    played.getSequence().next();
    startStep(played);
    final HistoryWriter writer = played.getHistory().getHistoryWriter();
    writer.startEvent("Germans place 2 infantry");
    final List<Unit> placed = infantry(played).create(2, germans(played));
    final Change placement = ChangeFactory.addUnits(territory("Germany", played), placed);
    played.performChange(placement);
    writer.addChange(placement);
    writer.addChildToEvent(new EventChild("2 infantry in Germany", null));
    final int shownGermanyUnits = territory("Germany", shown).getUnitCollection().size();

    final boolean caughtUp = SaveCatchUp.catchUp(game, save(played));

    assertThat(caughtUp).as("the newer save continues the shown history").isTrue();
    assertThat(game.getData()).as("the shown data object is kept").isSameAs(shown);
    assertThat(territory("Germany", shown).getUnitCollection())
        .as("the placed infantry arrive in the shown Germany, as units of the shown data")
        .hasSize(shownGermanyUnits + 2)
        .allMatch(unit -> unit.getData() == shown);
    final HistoryNode lastNode = shown.getHistory().getLastNode();
    assertThat(lastNode.getTitle()).as("the event's child").isEqualTo("2 infantry in Germany");
    assertThat(((HistoryNode) lastNode.getParent()).getTitle())
        .as("the new event")
        .isEqualTo("Germans place 2 infantry");
    assertThat(shown.getSequence().getStep().getName())
        .as("the shown sequence is on the newer step")
        .isEqualTo(played.getSequence().getStep().getName());
    assertThat(shown.getHistory().getNodesAndChangesInSaveOrder())
        .as("the shown history is now the start of the save after it")
        .hasSameSizeAs(save(played).getHistory().getNodesAndChangesInSaveOrder());
  }

  @DisplayName(
      "A battle saved midway catches up with its later rounds, though saves order them anew")
  @Test
  void catchesUpWithinAnEvent() {
    // a battle: an event whose changes come between its children
    final HistoryWriter baseWriter = base.getHistory().getHistoryWriter();
    baseWriter.startEvent("Battle in Germany");
    baseWriter.addChildToEvent(new EventChild("Germans roll dice", null));
    addInfantry(base, 1);
    final GameData shown = save(base);
    final ClientGame game = newClientGame(shown);
    // a save writes the change after the event's children; the next round adds one before it
    final GameData later = save(base);
    later.getHistory().getHistoryWriter().addChildToEvent(new EventChild("Round 2", null));
    addInfantry(later, 2);
    final int shownGermanyUnits = territory("Germany", shown).getUnitCollection().size();

    final boolean caughtUp = SaveCatchUp.catchUp(game, save(later));

    assertThat(caughtUp).as("the later round continues the same battle").isTrue();
    assertThat(territory("Germany", shown).getUnitCollection())
        .as("only the new change is replayed, the first one is not done twice")
        .hasSize(shownGermanyUnits + 2);
    assertThat(shown.getHistory().getLastNode().getTitle())
        .as("the new child of the battle")
        .isEqualTo("Round 2");
  }

  @DisplayName("A save whose history does not continue the shown one changes nothing")
  @Test
  void refusesSaveOfOtherHistory() {
    final GameData shown = save(base);
    shown.getHistory().getHistoryWriter().startEvent("Only shown");
    final ClientGame game = newClientGame(shown);
    final GameData other = save(base);
    final HistoryWriter writer = other.getHistory().getHistoryWriter();
    writer.startEvent("Only in the other game");
    final Change placement =
        ChangeFactory.addUnits(
            territory("Germany", other), infantry(other).create(1, germans(other)));
    other.performChange(placement);
    writer.addChange(placement);
    final int shownGermanyUnits = territory("Germany", shown).getUnitCollection().size();
    final GameStep shownStep = shown.getSequence().getStep();

    final boolean caughtUp = SaveCatchUp.catchUp(game, save(other));

    assertThat(caughtUp).as("the other history does not continue the shown one").isFalse();
    assertThat(territory("Germany", shown).getUnitCollection())
        .as("no units arrive")
        .hasSize(shownGermanyUnits);
    assertThat(shown.getHistory().getLastNode().getTitle())
        .as("the shown history is unchanged")
        .isEqualTo("Only shown");
    assertThat(shown.getSequence().getStep()).as("the step is unchanged").isSameAs(shownStep);
  }

  private static void startStep(final GameData data) {
    final GameStep step = data.getSequence().getStep();
    data.getHistory()
        .getHistoryWriter()
        .startNextStep(
            step.getName(),
            step.getDelegate().getName(),
            step.getPlayerId(),
            step.getDisplayName());
  }

  private static void addInfantry(final GameData data, final int count) {
    final Change placement =
        ChangeFactory.addUnits(
            territory("Germany", data), infantry(data).create(count, germans(data)));
    data.performChange(placement);
    data.getHistory().getHistoryWriter().addChange(placement);
  }

  private static GameData save(final GameData data) {
    return GameDataUtils.cloneGameData(data, GameDataManager.Options.forSaveGame()).orElseThrow();
  }

  private static ClientGame newClientGame(final GameData data) {
    return new ClientGame(
        data,
        Set.of(),
        Map.of(),
        new Messengers(new LocalNoOpMessenger()),
        ClientNetworkBridge.NO_OP_SENDER);
  }
}
