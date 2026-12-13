package games.strategy.engine.lobby.crossplay;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import games.strategy.engine.data.GameData;
import games.strategy.engine.data.GamePlayer;
import games.strategy.engine.data.MoveDescription;
import games.strategy.engine.data.ProductionRule;
import games.strategy.engine.data.Route;
import games.strategy.engine.data.Territory;
import games.strategy.engine.data.Unit;
import games.strategy.triplea.delegate.DiceRoll;
import games.strategy.triplea.delegate.battle.IBattle.BattleType;
import games.strategy.triplea.xml.TestMapGameData;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.triplea.java.collections.IntegerMap;

/**
 * The questions of the server as TripleA's own objects, and the choices on the board as the
 * server's replies; the board's dialogs themselves need a window.
 */
final class CrossplayAsksTest {
  private GameData data;
  private GamePlayer germans;
  private Territory germany;

  @BeforeEach
  void givenGameOfTheGermans() {
    data = TestMapGameData.REVISED.getGameData();
    germans = data.getPlayerList().getPlayerId("Germans");
    germany = data.getMap().getTerritoryOrThrow("Germany");
  }

  @DisplayName("A purchase goes back as the rules bought, by name")
  @Test
  void purchase() {
    final ProductionRule rule = germans.getProductionFrontier().getRules().get(0);
    final IntegerMap<ProductionRule> bought = new IntegerMap<>();
    bought.put(rule, 3);

    final JsonObject reply = CrossplayAsks.purchase(bought);

    assertThat(reply.get("type").getAsString()).as("the server's kind").isEqualTo("purchase");
    assertThat(reply.getAsJsonObject("rules").get(rule.getName()).getAsInt())
        .as("the rule by its name")
        .isEqualTo(3);
  }

  @DisplayName("A move goes back with its units by id and its route by territory names")
  @Test
  void move() {
    final List<Unit> units = germany.getUnits().stream().limit(2).toList();
    final Territory next = data.getMap().getNeighbors(germany).iterator().next();

    final JsonObject move =
        CrossplayAsks.move(new MoveDescription(units, new Route(germany, next)))
            .getAsJsonObject("move");

    assertThat(move.getAsJsonArray("units").asList())
        .as("the units by id")
        .extracting(JsonElement::getAsString)
        .containsExactlyElementsOf(units.stream().map(unit -> unit.getId().toString()).toList());
    assertThat(move.getAsJsonArray("route").asList())
        .as("start to end")
        .extracting(JsonElement::getAsString)
        .containsExactly("Germany", next.getName());
  }

  @DisplayName("The battles the server lists reach the battle panel by type")
  @Test
  void battles() {
    assertThat(
            CrossplayAsks.battles(
                    JsonParser.parseString("{\"NORMAL\":[\"Germany\"]}").getAsJsonObject(), data)
                .getBattlesMap()
                .get(BattleType.NORMAL))
        .as("by the territory's name")
        .containsExactly(germany);
  }

  @DisplayName("Dice of the server are read as TripleA's dice")
  @Test
  void dice() {
    final DiceRoll dice =
        CrossplayAsks.diceRoll(
            JsonParser.parseString(
                    "{\"dice\":[{\"value\":2,\"rolledAt\":3,\"kind\":\"HIT\"},"
                        + "{\"value\":5,\"rolledAt\":3,\"kind\":\"MISS\"}],"
                        + "\"hits\":1,\"expectedHits\":1.0,\"player\":\"Germans\"}")
                .getAsJsonObject());

    assertThat(dice.getHits()).as("one die hit").isEqualTo(1);
    assertThat(dice.getRolls()).as("both dice").hasSize(2);
    assertThat(dice.getPlayerName()).as("who rolled").isEqualTo("Germans");
  }
}
