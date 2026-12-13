package games.strategy.engine.lobby.crossplay;

import com.google.common.annotations.VisibleForTesting;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import games.strategy.engine.data.GameData;
import games.strategy.engine.data.GamePlayer;
import games.strategy.engine.data.MoveDescription;
import games.strategy.engine.data.ProductionRule;
import games.strategy.engine.data.RepairRule;
import games.strategy.engine.data.Resource;
import games.strategy.engine.data.Territory;
import games.strategy.engine.data.Unit;
import games.strategy.engine.player.PlayerBridge;
import games.strategy.triplea.attachments.PoliticalActionAttachment;
import games.strategy.triplea.attachments.UserActionAttachment;
import games.strategy.triplea.delegate.DiceRoll;
import games.strategy.triplea.delegate.Die;
import games.strategy.triplea.delegate.Die.DieType;
import games.strategy.triplea.delegate.battle.IBattle.BattleType;
import games.strategy.triplea.delegate.data.BattleListing;
import games.strategy.triplea.delegate.data.CasualtyDetails;
import games.strategy.triplea.delegate.data.CasualtyList;
import games.strategy.triplea.delegate.data.FightBattleDetails;
import games.strategy.triplea.delegate.data.TechResults;
import games.strategy.triplea.delegate.data.TechRoll;
import games.strategy.triplea.delegate.remote.IPoliticsDelegate;
import games.strategy.triplea.delegate.remote.IUserActionDelegate;
import games.strategy.triplea.ui.PlaceData;
import games.strategy.triplea.ui.TripleAFrame;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;
import javax.annotation.Nullable;
import javax.swing.JOptionPane;
import lombok.extern.slf4j.Slf4j;
import org.triplea.java.Interruptibles;
import org.triplea.java.collections.IntegerMap;
import org.triplea.swing.SwingAction;
import org.triplea.util.Tuple;

/**
 * Answers a question of the TripleA Mobile server's engine ({@code Ask.kt}) the way the desktop
 * answers its own engine: each question is the call of TripleAFrame that {@code TripleAPlayer}
 * would make, and what the player chose goes back as the server's {@code Reply}. Players and
 * territories travel by name, units by id. Blocks until the player has answered; never on the event
 * thread.
 */
@Slf4j
final class CrossplayAsks {
  private final TripleAFrame frame;
  private final GameData data;
  private final PlayerBridge bridge;

  /**
   * @param data The game the board shows, which the question's names are looked up in.
   * @param bridge Reaches the server for what the panels ask of the engine, eg undo.
   */
  CrossplayAsks(final TripleAFrame frame, final GameData data, final PlayerBridge bridge) {
    this.frame = frame;
    this.data = data;
    this.bridge = bridge;
  }

  /** The reply to an {@code ask}, eg {@code {"type":"done"}}. */
  JsonObject answer(final JsonObject ask) {
    return switch (ask.get("type").getAsString()) {
      case "purchase" -> purchase(ask);
      case "repair" -> repair(ask);
      case "tech" -> tech(ask);
      case "move" ->
          Optional.ofNullable(
                  frame.getMoveOffEdt(
                      player(ask, "player"),
                      bridge,
                      ask.get("nonCombat").getAsBoolean(),
                      ask.get("step").getAsString()))
              .map(CrossplayAsks::move)
              .orElseGet(CrossplayAsks::done);
      case "air_cant_land" ->
          yesNo(
              frame.getOkToLetAirDieOffEdt(
                  player(ask, "player"),
                  territories(ask.getAsJsonArray("territories")),
                  ask.get("movePhase").getAsBoolean()));
      case "units_cant_fight" ->
          yesNo(frame.getOkToLetUnitsDieOffEdt(territories(ask.getAsJsonArray("territories"))));
      case "battle" -> battle(ask);
      case "place" ->
          Optional.ofNullable(
                  frame.waitForPlaceOffEdt(
                      player(ask, "player"), ask.get("bid").getAsBoolean(), bridge))
              .map(CrossplayAsks::place)
              .orElseGet(CrossplayAsks::done);
      case "end_turn" -> {
        frame.waitForEndTurnOffEdt(player(ask, "player"), bridge);
        yield done();
      }
      case "politics" -> politics(ask);
      case "user_action" -> userAction(ask);
      case "confirm" ->
          yesNo(frame.getOkOffEdt(ask.get("question").getAsString(), text(ask, "title")));
      case "accept_action" ->
          yesNo(
              frame.acceptActionOffEdt(
                  player(ask, "from"),
                  ask.get("question").getAsString(),
                  ask.get("politics").getAsBoolean()));
      case "select_units" -> selectUnits(ask);
      case "casualties" -> casualties(ask);
      case "select_territory" -> selectTerritory(ask);
      case "retreat" ->
          frame
              .getBattlePanel()
              .getRetreat(
                  UUID.fromString(ask.get("battleId").getAsString()),
                  ask.get("message").getAsString(),
                  territories(ask.getAsJsonArray("possible")),
                  ask.get("submerge").getAsBoolean())
              .map(CrossplayAsks::territoryChoice)
              .orElseGet(CrossplayAsks::done);
      case "scramble" -> scramble(ask);
      case "kamikaze" -> kamikaze(ask);
      case "pick_territory_and_units" -> pick(ask);
      // the server answers it itself; kept by the protocol for older apps
      default -> {
        log.warn("A question of the server this TripleA does not know: {}", ask);
        yield done();
      }
    };
  }

  private JsonObject purchase(final JsonObject ask) {
    final IntegerMap<ProductionRule> bought =
        frame.getProduction(
            player(ask, "player"),
            ask.get("bid").getAsBoolean(),
            ask.get("keepCurrentPurchase").getAsBoolean());
    return bought == null ? done() : purchase(bought);
  }

  @VisibleForTesting
  static JsonObject purchase(final IntegerMap<ProductionRule> bought) {
    final JsonObject reply = reply("purchase");
    reply.add("rules", amounts(bought, ProductionRule::getName));
    return reply;
  }

  private JsonObject repair(final JsonObject ask) {
    final Map<Unit, IntegerMap<RepairRule>> repairs =
        frame.getRepair(
            player(ask, "player"),
            ask.get("bid").getAsBoolean(),
            players(ask.getAsJsonArray("allowedPlayers")));
    if (repairs == null) {
      return done();
    }
    final JsonObject units = new JsonObject();
    repairs.forEach(
        (unit, rules) -> units.add(unit.getId().toString(), amounts(rules, RepairRule::getName)));
    final JsonObject reply = reply("repair");
    reply.add("units", units);
    return reply;
  }

  /** A roll for a category of the player's technologies, for chosen advances or for nothing. */
  private JsonObject tech(final JsonObject ask) {
    final GamePlayer player = player(ask, "player");
    final TechRoll roll = frame.getTechRolls(player);
    if (roll == null) {
      return done();
    }
    final String name = roll.getTech() == null ? "" : roll.getTech().getName();
    final boolean category =
        !name.isEmpty()
            && player.getTechnologyFrontierList().getFrontiers().stream()
                .anyMatch(frontier -> frontier.getName().equals(name));
    final JsonObject reply = reply("tech");
    reply.addProperty("category", category ? name : null);
    final JsonArray advances = new JsonArray();
    if (!category && roll.getTech() != null) {
      roll.getTech().getTechs().forEach(advance -> advances.add(advance.getName()));
    }
    reply.add("advances", advances);
    reply.addProperty("rolls", roll.getRolls());
    reply.addProperty("newTokens", roll.getNewTokens());
    reply.add(
        "whoPays",
        roll.getWhoPaysHowMuch() == null
            ? new JsonObject()
            : amounts(roll.getWhoPaysHowMuch(), GamePlayer::getName));
    return reply;
  }

  @VisibleForTesting
  static JsonObject move(final MoveDescription move) {
    final JsonObject dto = new JsonObject();
    dto.add("units", ids(move.getUnits()));
    final JsonArray route = new JsonArray();
    move.getRoute().getAllTerritories().forEach(territory -> route.add(territory.getName()));
    dto.add("route", route);
    final JsonObject seaTransports = new JsonObject();
    move.getUnitsToSeaTransports()
        .forEach(
            (unit, transport) ->
                seaTransports.addProperty(unit.getId().toString(), transport.getId().toString()));
    dto.add("seaTransports", seaTransports);
    final JsonObject airTransports = new JsonObject();
    move.getAirTransportsDependents()
        .forEach((transport, units) -> airTransports.add(transport.getId().toString(), ids(units)));
    dto.add("airTransportDependents", airTransports);
    final JsonObject reply = reply("move");
    reply.add("move", dto);
    return reply;
  }

  /** The engine only asks while a battle is left: there is no "done" here. */
  private JsonObject battle(final JsonObject ask) {
    final FightBattleDetails chosen =
        frame.getBattleOffEdt(player(ask, "player"), battles(ask.getAsJsonObject("battles"), data));
    if (chosen == null) {
      return done();
    }
    final JsonObject reply = reply("battle");
    reply.addProperty("territory", chosen.getWhere().getName());
    reply.addProperty("bombingRaid", chosen.isBombingRaid());
    reply.addProperty("battleType", chosen.getBattleType().name());
    return reply;
  }

  /** The battles left, by type, as the battle panel lists them. */
  @VisibleForTesting
  static BattleListing battles(final JsonObject byType, final GameData data) {
    final BattleListing listing = new BattleListing(Set.of());
    byType
        .entrySet()
        .forEach(
            entry -> {
              final Set<Territory> where = new HashSet<>();
              entry
                  .getValue()
                  .getAsJsonArray()
                  .forEach(
                      name -> where.add(data.getMap().getTerritoryOrThrow(name.getAsString())));
              listing.getBattlesMap().put(BattleType.valueOf(entry.getKey()), where);
            });
    return listing;
  }

  private static JsonObject place(final PlaceData placement) {
    final JsonObject reply = reply("place");
    reply.add("units", ids(placement.getUnits()));
    reply.addProperty("territory", placement.getAt().getName());
    return reply;
  }

  private JsonObject politics(final JsonObject ask) {
    final GamePlayer player = player(ask, "player");
    final Set<String> offered = names(ask.getAsJsonArray("actions"));
    final Collection<PoliticalActionAttachment> actions =
        PoliticalActionAttachment.getPoliticalActionAttachments(player).stream()
            .filter(action -> offered.contains(action.getName()))
            .toList();
    return choice(
        frame.getPoliticalActionChoice(
            player,
            ask.get("firstRun").getAsBoolean(),
            offering(IPoliticsDelegate.class, actions)));
  }

  private JsonObject userAction(final JsonObject ask) {
    final GamePlayer player = player(ask, "player");
    final Set<String> offered = names(ask.getAsJsonArray("actions"));
    final Collection<UserActionAttachment> actions =
        UserActionAttachment.getUserActionAttachments(player).stream()
            .filter(action -> offered.contains(action.getName()))
            .toList();
    return choice(
        frame.getUserActionChoice(
            player,
            ask.get("firstRun").getAsBoolean(),
            offering(IUserActionDelegate.class, actions)));
  }

  /**
   * The delegate the politics and user action panels read the offered actions from: the server's
   * engine offers them, the panel only shows them.
   */
  private static <T> T offering(final Class<T> type, final Collection<?> actions) {
    return type.cast(
        Proxy.newProxyInstance(
            type.getClassLoader(),
            new Class<?>[] {type},
            (proxy, method, args) ->
                switch (method.getName()) {
                  case "getValidActions" -> actions;
                  case "toString" -> "the server's " + type.getSimpleName();
                  default ->
                      throw new UnsupportedOperationException(
                          method.getName() + " is not available in cross-platform games");
                }));
  }

  private static JsonObject choice(final @Nullable Object action) {
    if (action == null) {
      return done();
    }
    final JsonObject reply = reply("choice");
    reply.addProperty(
        "name",
        action instanceof PoliticalActionAttachment politics
            ? politics.getName()
            : ((UserActionAttachment) action).getName());
    return reply;
  }

  /** Units of a battle or of a move to choose from, eg the targets of a bombing raid. */
  private JsonObject selectUnits(final JsonObject ask) {
    final List<Unit> candidates = units(ask.getAsJsonArray("candidates"));
    final Territory where =
        text(ask, "territory").isEmpty()
            ? territoryOf(candidates)
            : territory(ask.get("territory").getAsString());
    final Collection<Unit> chosen =
        frame.selectUnitsQuery(
            where, candidates, text(ask, "title") + ": " + ask.get("message").getAsString());
    final JsonObject reply = reply("units");
    reply.add("units", ids(chosen == null ? List.of() : chosen));
    return reply;
  }

  private Territory territoryOf(final Collection<Unit> units) {
    return data.getMap().getTerritories().stream()
        .filter(territory -> units.stream().anyMatch(territory.getUnitCollection()::contains))
        .findFirst()
        .orElseGet(() -> data.getMap().getTerritories().get(0));
  }

  private JsonObject casualties(final JsonObject ask) {
    final JsonElement dice = ask.get("dice");
    // the server names no territory for AA fire during a move: no battle to show it in
    final boolean inBattle = !text(ask, "territory").isEmpty();
    final CasualtyDetails details =
        frame
            .getBattlePanel()
            .getCasualties(
                units(ask.getAsJsonArray("selectFrom")),
                Map.of(),
                ask.get("count").getAsInt(),
                ask.get("message").getAsString(),
                dice == null || dice.isJsonNull() ? null : diceRoll(dice.getAsJsonObject()),
                player(ask, "hit"),
                new CasualtyList(
                    units(ask.getAsJsonArray("defaultKilled")),
                    units(ask.getAsJsonArray("defaultDamaged"))),
                inBattle ? UUID.fromString(ask.get("battleId").getAsString()) : null,
                ask.get("allowMultipleHitsPerUnit").getAsBoolean());
    final JsonObject reply = reply("casualties");
    reply.add("killed", ids(details.getKilled()));
    reply.add("damaged", ids(details.getDamaged()));
    reply.addProperty("autoCalculated", details.getAutoCalculated());
    return reply;
  }

  /** The dice of a battle step as the server sends them. */
  static DiceRoll diceRoll(final JsonObject dice) {
    return new DiceRoll(
        dies(dice.getAsJsonArray("dice")),
        dice.get("hits").getAsInt(),
        dice.get("expectedHits").getAsDouble(),
        dice.has("player") && !dice.get("player").isJsonNull()
            ? dice.get("player").getAsString()
            : null);
  }

  /** Dice as the server sends them, in battles and bombing raids. */
  static List<Die> dies(final JsonArray dice) {
    final List<Die> dies = new ArrayList<>();
    dice.forEach(
        element -> {
          final JsonObject die = element.getAsJsonObject();
          dies.add(
              new Die(
                  die.get("value").getAsInt(),
                  die.get("rolledAt").getAsInt(),
                  DieType.valueOf(die.get("kind").getAsString())));
        });
    return dies;
  }

  /** A territory to choose, eg where aircraft land; one may be required. */
  private JsonObject selectTerritory(final JsonObject ask) {
    final List<Territory> candidates = territories(ask.getAsJsonArray("candidates"));
    if (candidates.isEmpty()) {
      return done();
    }
    final boolean noneAllowed = ask.get("noneAllowed").getAsBoolean();
    while (true) {
      final Optional<Territory> chosen =
          Interruptibles.awaitResult(
                  () ->
                      SwingAction.invokeAndWaitResult(
                          () ->
                              (Territory)
                                  JOptionPane.showInputDialog(
                                      frame,
                                      ask.get("message").getAsString(),
                                      text(ask, "title"),
                                      JOptionPane.QUESTION_MESSAGE,
                                      null,
                                      candidates.toArray(),
                                      candidates.get(0))))
              .result;
      if (chosen.isPresent()) {
        return territoryChoice(chosen.get());
      }
      if (noneAllowed || Thread.currentThread().isInterrupted()) {
        return done();
      }
    }
  }

  private JsonObject scramble(final JsonObject ask) {
    final Map<Territory, Tuple<Collection<Unit>, Collection<Unit>>> possible =
        new LinkedHashMap<>();
    ask.getAsJsonObject("options")
        .entrySet()
        .forEach(
            entry -> {
              final JsonObject option = entry.getValue().getAsJsonObject();
              possible.put(
                  territory(entry.getKey()),
                  Tuple.of(
                      units(option.getAsJsonArray("airbases")),
                      units(option.getAsJsonArray("units"))));
            });
    final Map<Territory, Collection<Unit>> chosen =
        frame.scrambleUnitsQuery(
            player(ask, "player"), territory(ask.get("scrambleTo").getAsString()), possible);
    final JsonObject units = new JsonObject();
    if (chosen != null) {
      chosen.forEach((from, aircraft) -> units.add(from.getName(), ids(aircraft)));
    }
    final JsonObject reply = reply("scramble");
    reply.add("units", units);
    return reply;
  }

  private JsonObject kamikaze(final JsonObject ask) {
    final Map<Territory, Collection<Unit>> targets = new HashMap<>();
    ask.getAsJsonObject("targets")
        .entrySet()
        .forEach(
            entry ->
                targets.put(territory(entry.getKey()), units(entry.getValue().getAsJsonArray())));
    final Resource resource =
        data.getResourceList().getResourceOrThrow(ask.get("resource").getAsString());
    final Map<Territory, IntegerMap<Unit>> attacks =
        frame.selectKamikazeSuicideAttacks(
            player(ask, "player"), targets, resource, ask.get("max").getAsInt());
    final JsonObject byTerritory = new JsonObject();
    if (attacks != null) {
      attacks.forEach(
          (territory, amounts) ->
              byTerritory.add(
                  territory.getName(), amounts(amounts, unit -> unit.getId().toString())));
    }
    final JsonObject reply = reply("kamikaze");
    reply.add("attacks", byTerritory);
    return reply;
  }

  private JsonObject pick(final JsonObject ask) {
    final Tuple<Territory, Set<Unit>> pick =
        frame.pickTerritoryAndUnits(
            player(ask, "player"),
            territories(ask.getAsJsonArray("territories")),
            units(ask.getAsJsonArray("units")),
            ask.get("unitsPerPick").getAsInt());
    final JsonObject reply = reply("pick");
    reply.addProperty(
        "territory", pick == null || pick.getFirst() == null ? null : pick.getFirst().getName());
    reply.add("units", ids(pick == null ? Set.of() : pick.getSecond()));
    return reply;
  }

  /** How the server's notice for the player shows on the board. */
  void notice(final JsonObject note) {
    switch (note.get("type").getAsString()) {
      case "error" -> frame.notifyErrorOffEdt(note.get("text").getAsString());
      case "message" ->
          frame.notifyMessageOffEdt(note.get("text").getAsString(), text(note, "title"));
      case "tech_results" -> {
        final JsonElement error = note.get("error");
        frame.notifyTechResultsOffEdt(
            error != null && !error.isJsonNull()
                ? new TechResults(error.getAsString())
                : new TechResults(
                    StreamSupport.stream(note.getAsJsonArray("rolls").spliterator(), false)
                        .mapToInt(JsonElement::getAsInt)
                        .toArray(),
                    note.get("remainder").getAsInt(),
                    note.get("hits").getAsInt(),
                    List.copyOf(names(note.getAsJsonArray("advances")))));
      }
      default -> {
        // the start of a phase: the board shows it with the step
      }
    }
  }

  private static JsonObject territoryChoice(final Territory territory) {
    final JsonObject reply = reply("territory");
    reply.addProperty("territory", territory.getName());
    return reply;
  }

  private static JsonObject yesNo(final boolean yes) {
    final JsonObject reply = reply("yes_no");
    reply.addProperty("yes", yes);
    return reply;
  }

  static JsonObject done() {
    return reply("done");
  }

  private static JsonObject reply(final String type) {
    final JsonObject reply = new JsonObject();
    reply.addProperty("type", type);
    return reply;
  }

  private static <T> JsonObject amounts(
      final IntegerMap<T> amounts, final Function<T, String> name) {
    final JsonObject byName = new JsonObject();
    amounts.keySet().forEach(key -> byName.addProperty(name.apply(key), amounts.getInt(key)));
    return byName;
  }

  private static JsonArray ids(final Collection<Unit> units) {
    final JsonArray ids = new JsonArray();
    units.forEach(unit -> ids.add(unit.getId().toString()));
    return ids;
  }

  private static String text(final JsonObject object, final String name) {
    final JsonElement value = object.get(name);
    return value == null || value.isJsonNull() ? "" : value.getAsString();
  }

  private static Set<String> names(final JsonArray array) {
    final Set<String> names = new LinkedHashSet<>();
    array.forEach(element -> names.add(element.getAsString()));
    return names;
  }

  private GamePlayer player(final JsonObject ask, final String name) {
    return data.getPlayerList().getPlayerId(ask.get(name).getAsString());
  }

  private List<GamePlayer> players(final JsonArray names) {
    return StreamSupport.stream(names.spliterator(), false)
        .map(name -> data.getPlayerList().getPlayerId(name.getAsString()))
        .toList();
  }

  private Territory territory(final String name) {
    return data.getMap().getTerritoryOrThrow(name);
  }

  private List<Territory> territories(final JsonArray names) {
    return StreamSupport.stream(names.spliterator(), false)
        .map(name -> territory(name.getAsString()))
        .toList();
  }

  /** The units of the shown game; one it does not have (yet) is left out. */
  private List<Unit> units(final JsonArray ids) {
    return StreamSupport.stream(ids.spliterator(), false)
        .map(id -> data.getUnits().get(UUID.fromString(id.getAsString())))
        .filter(Objects::nonNull)
        .collect(Collectors.toList());
  }
}
