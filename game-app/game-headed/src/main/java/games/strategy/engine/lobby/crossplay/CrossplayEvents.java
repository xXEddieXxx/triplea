package games.strategy.engine.lobby.crossplay;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import games.strategy.engine.data.GameData;
import games.strategy.engine.data.GamePlayer;
import games.strategy.engine.data.Unit;
import games.strategy.engine.display.IDisplay;
import games.strategy.triplea.delegate.battle.IBattle.BattleType;
import games.strategy.triplea.ui.TripleAFrame;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.StreamSupport;
import javax.annotation.Nullable;
import lombok.experimental.UtilityClass;

/**
 * Shows what the server's engine shows every player of a game ({@code Event.kt}) on TripleA's
 * board: battles with their steps, dice and casualties, retreats, messages, the end of the game and
 * sounds. Moves and step changes are in the saves, which the board replays.
 */
@UtilityClass
class CrossplayEvents {
  static void show(
      final JsonObject event,
      final TripleAFrame frame,
      final IDisplay display,
      final GameData data) {
    switch (event.get("type").getAsString()) {
      case "message" -> frame.notifyMessageOffEdt(text(event, "text"), text(event, "title"));
      case "game_ended" -> frame.notifyMessageOffEdt(text(event, "message"), "Game over");
      case "battle_started" ->
          display.showBattle(
              battle(event),
              data.getMap().getTerritoryOrThrow(text(event, "territory")),
              text(event, "title"),
              units(event.getAsJsonArray("attackingUnits"), data),
              units(event.getAsJsonArray("defendingUnits"), data),
              List.of(),
              List.of(),
              List.of(),
              Map.of(),
              player(event, "attacker", data),
              player(event, "defender", data),
              false,
              BattleType.valueOf(text(event, "battleType")),
              List.of());
      case "battle_steps" -> display.listBattleSteps(battle(event), names(event, "steps"));
      case "battle_step" -> display.gotoBattleStep(battle(event), text(event, "step"));
      case "battle_ended" -> display.battleEnd(battle(event), text(event, "message"));
      case "dice_rolled" ->
          display.notifyDice(
              CrossplayAsks.diceRoll(event.getAsJsonObject("dice")), text(event, "step"));
      case "casualties" -> {
        final JsonElement dice = event.get("dice");
        display.casualtyNotification(
            battle(event),
            text(event, "step"),
            dice == null || dice.isJsonNull()
                ? null
                : CrossplayAsks.diceRoll(dice.getAsJsonObject()),
            player(event, "player", data),
            units(event.getAsJsonArray("killed"), data),
            units(event.getAsJsonArray("damaged"), data),
            Map.of());
      }
      case "units_died" ->
          display.deadUnitNotification(
              battle(event),
              player(event, "player", data),
              units(event.getAsJsonArray("dead"), data),
              Map.of());
      case "units_changed" ->
          display.changedUnitsNotification(
              battle(event),
              player(event, "player", data),
              units(event.getAsJsonArray("removed"), data),
              units(event.getAsJsonArray("added"), data),
              Map.of());
      case "bombing_results" ->
          display.bombingResults(
              battle(event),
              CrossplayAsks.dies(event.getAsJsonArray("dice")),
              event.get("cost").getAsInt());
      case "retreat" ->
          display.notifyRetreat(
              text(event, "shortMessage"),
              text(event, "message"),
              text(event, "step"),
              player(event, "player", data));
      case "units_retreated" ->
          display.notifyRetreat(battle(event), units(event.getAsJsonArray("units"), data));
      case "play_sound" ->
          frame
              .getUiContext()
              .getClipPlayer()
              .play(text(event, "clip"), player(event, "player", data));
      default -> {
        // a move, a new step: the next save shows them on the board
      }
    }
  }

  private static UUID battle(final JsonObject event) {
    return UUID.fromString(text(event, "battleId"));
  }

  private static String text(final JsonObject object, final String name) {
    final JsonElement value = object.get(name);
    return value == null || value.isJsonNull() ? "" : value.getAsString();
  }

  private static List<String> names(final JsonObject object, final String name) {
    return StreamSupport.stream(object.getAsJsonArray(name).spliterator(), false)
        .map(JsonElement::getAsString)
        .toList();
  }

  private static @Nullable GamePlayer player(
      final JsonObject event, final String name, final GameData data) {
    final String player = text(event, name);
    return player.isEmpty() ? null : data.getPlayerList().getPlayerId(player);
  }

  /** The units of the shown game; those it does not know are left out, they are only shown. */
  private static List<Unit> units(final JsonArray ids, final GameData data) {
    return StreamSupport.stream(ids.spliterator(), false)
        .map(id -> data.getUnits().get(UUID.fromString(id.getAsString())))
        .filter(Objects::nonNull)
        .toList();
  }
}
