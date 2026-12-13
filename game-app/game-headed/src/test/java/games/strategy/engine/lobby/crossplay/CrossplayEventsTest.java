package games.strategy.engine.lobby.crossplay;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import games.strategy.engine.data.GameData;
import games.strategy.engine.data.Territory;
import games.strategy.engine.data.Unit;
import games.strategy.engine.display.IDisplay;
import games.strategy.triplea.delegate.Die;
import games.strategy.triplea.delegate.Die.DieType;
import games.strategy.triplea.delegate.battle.IBattle.BattleType;
import games.strategy.triplea.xml.TestMapGameData;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** The server's events shown through TripleA's display, with the units of the shown game. */
final class CrossplayEventsTest {
  private static final String BATTLE = "3f2a1c9e-0000-4000-8000-000000000001";

  private final GameData data = TestMapGameData.REVISED.getGameData();
  private final IDisplay display = mock(IDisplay.class);

  @DisplayName("A battle starts on the display with the shown game's territory, nations and units")
  @Test
  void battleStarted() {
    final Territory germany = data.getMap().getTerritoryOrThrow("Germany");
    final Unit defender = germany.getUnits().iterator().next();
    final JsonObject event =
        JsonParser.parseString(
                """
                {"type":"battle_started","battleId":"%s","territory":"Germany",
                 "title":"Battle in Germany","attackingUnits":[],
                 "defendingUnits":["%s","%s"],"attacker":"Russians","defender":"Germans",
                 "battleType":"NORMAL"}"""
                    .formatted(BATTLE, defender.getId(), UUID.randomUUID()))
            .getAsJsonObject();

    CrossplayEvents.show(event, null, display, data);

    @SuppressWarnings("unchecked")
    final ArgumentCaptor<Collection<Unit>> defending = ArgumentCaptor.forClass(Collection.class);
    verify(display)
        .showBattle(
            eq(UUID.fromString(BATTLE)),
            eq(germany),
            eq("Battle in Germany"),
            anyList(),
            defending.capture(),
            anyList(),
            anyList(),
            anyList(),
            anyMap(),
            eq(data.getPlayerList().getPlayerId("Russians")),
            eq(data.getPlayerList().getPlayerId("Germans")),
            anyBoolean(),
            eq(BattleType.NORMAL),
            anyList());
    assertThat(defending.getValue())
        .as("the unit the shown game knows, the unknown one left out")
        .containsExactly(defender);
  }

  @DisplayName("Bombing dice reach the display as TripleA's dice")
  @Test
  void bombingResults() {
    final JsonObject event =
        JsonParser.parseString(
                """
                {"type":"bombing_results","battleId":"%s","cost":7,
                 "dice":[{"value":3,"rolledAt":4,"kind":"HIT"}]}"""
                    .formatted(BATTLE))
            .getAsJsonObject();

    CrossplayEvents.show(event, null, display, data);

    verify(display).bombingResults(UUID.fromString(BATTLE), List.of(new Die(3, 4, DieType.HIT)), 7);
  }

  @DisplayName("A move is not shown as an event: the next save brings it")
  @Test
  void movesComeWithTheSave() {
    final JsonObject event = JsonParser.parseString("{\"type\":\"units_moved\"}").getAsJsonObject();

    CrossplayEvents.show(event, null, display, data);

    verifyNoInteractions(display);
  }
}
