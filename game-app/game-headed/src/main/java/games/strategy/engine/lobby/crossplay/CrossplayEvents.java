package games.strategy.engine.lobby.crossplay;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import games.strategy.engine.data.GameData;
import games.strategy.engine.data.GamePlayer;
import games.strategy.engine.data.Unit;
import games.strategy.engine.display.IDisplay;
import games.strategy.triplea.delegate.battle.IBattle;
import games.strategy.triplea.delegate.battle.IBattle.BattleType;
import games.strategy.triplea.delegate.battle.MustFightBattle;
import games.strategy.triplea.ui.TripleAFrame;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;
import javax.annotation.Nullable;

/**
 * Shows what the server's engine shows every player of a game ({@code Event.kt}) on TripleA's
 * board: battles with their steps, dice and casualties, retreats, messages, the end of the game and
 * sounds. Moves and step changes are in the saves, which the board replays.
 *
 * <p>The events of a battle reach the display only after the start of that battle: the server drops
 * the oldest events of a long stretch without questions, and a board opened during a battle never
 * saw it start. The display shows one battle and does not tell battles apart, so the steps of
 * another one would land in the battle shown.
 */
final class CrossplayEvents {
  // the battle events of these name no battle: they belong to the one going on
  private static final Set<String> OF_THE_BATTLE_GOING_ON = Set.of("dice_rolled", "retreat");

  private final TripleAFrame frame;
  private final IDisplay display;
  // only the board's thread, which handles the events one at a time, reads and sets it
  private @Nullable UUID shownBattle;

  CrossplayEvents(final TripleAFrame frame, final IDisplay display) {
    this.frame = frame;
    this.display = display;
  }

  /** Shows an event with the units of the shown game; the events come in the server's order. */
  void show(final JsonObject event, final GameData data) {
    final String type = event.get("type").getAsString();
    if ("battle_started".equals(type)) {
      shownBattle = battle(event);
    } else if (!isOfShownBattle(type, event)) {
      return;
    }
    if ("battle_ended".equals(type)) {
      shownBattle = null;
    }
    switch (type) {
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

  private boolean isOfShownBattle(final String type, final JsonObject event) {
    if (event.has("battleId")) {
      return battle(event).equals(shownBattle);
    }
    return !OF_THE_BATTLE_GOING_ON.contains(type) || shownBattle != null;
  }

  /**
   * Shows the battle that a question for casualties or a retreat is about, if the display does not
   * show it, eg on a board opened during the battle: the battle window asks these questions. The
   * battle comes from the server's save of the question, as the engine shows a battle it resumes
   * from a save ({@code MustFightBattle.fight}).
   *
   * @param save The server's save taken before the question, which has the battle going on.
   * @param data The shown game.
   */
  void showBattleAsked(final JsonObject ask, final GameData save, final GameData data) {
    final String type = ask.get("type").getAsString();
    // casualties without a territory are those of AA fire during a move: no battle
    final boolean inBattle =
        "retreat".equals(type) || ("casualties".equals(type) && !text(ask, "territory").isEmpty());
    if (!inBattle || battle(ask).equals(shownBattle)) {
      return;
    }
    final IBattle battle;
    try (GameData.Unlocker ignored = save.acquireReadLock()) {
      battle = save.getBattleDelegate().getBattleTracker().getPendingBattle(battle(ask));
    }
    if (battle == null) {
      // not going on in the save: the battle panel reports the battle it waited for in vain
      return;
    }
    shownBattle = battle.getBattleId();
    display.showBattle(
        battle.getBattleId(),
        data.getMap().getTerritoryOrThrow(battle.getTerritory().getName()),
        "Battle in " + battle.getTerritory().getName(),
        units(battle.getAttackingUnits(), data),
        units(battle.getDefendingUnits(), data),
        List.of(),
        List.of(),
        List.of(),
        Map.of(),
        data.getPlayerList().getPlayerId(battle.getAttacker().getName()),
        data.getPlayerList().getPlayerId(battle.getDefender().getName()),
        false,
        battle.getBattleType(),
        List.of());
    if (battle instanceof MustFightBattle fight && fight.getStepStrings() != null) {
      display.listBattleSteps(battle.getBattleId(), fight.getStepStrings());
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

  /**
   * The units of the shown game; those it does not know are left out, they are only shown. A list
   * that can be changed, as the engine hands the display: some of its calls change the lists.
   */
  private static List<Unit> units(final JsonArray ids, final GameData data) {
    return StreamSupport.stream(ids.spliterator(), false)
        .map(id -> data.getUnits().get(UUID.fromString(id.getAsString())))
        .filter(Objects::nonNull)
        .collect(Collectors.toCollection(ArrayList::new));
  }

  /** The units of the shown game that are those of a save. */
  private static List<Unit> units(final Collection<Unit> saved, final GameData data) {
    return saved.stream()
        .map(unit -> data.getUnits().get(unit.getId()))
        .filter(Objects::nonNull)
        .collect(Collectors.toCollection(ArrayList::new));
  }
}
