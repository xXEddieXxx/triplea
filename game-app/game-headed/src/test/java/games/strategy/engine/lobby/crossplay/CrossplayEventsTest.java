package games.strategy.engine.lobby.crossplay;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import games.strategy.engine.data.GameData;
import games.strategy.engine.data.Territory;
import games.strategy.engine.data.Unit;
import games.strategy.engine.display.IDisplay;
import games.strategy.triplea.delegate.Die;
import games.strategy.triplea.delegate.Die.DieType;
import games.strategy.triplea.delegate.battle.BattleDelegate;
import games.strategy.triplea.delegate.battle.BattleTracker;
import games.strategy.triplea.delegate.battle.IBattle.BattleType;
import games.strategy.triplea.delegate.battle.MustFightBattle;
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
  private static final String OTHER_BATTLE = "3f2a1c9e-0000-4000-8000-000000000002";
  private static final String DICE =
      """
      {"type":"dice_rolled","step":"Russians fire",
       "dice":{"dice":[{"value":1,"rolledAt":3,"kind":"HIT"}],"hits":1,"expectedHits":0.5}}""";

  private final GameData data = TestMapGameData.REVISED.getGameData();
  private final IDisplay display = mock(IDisplay.class);
  private final CrossplayEvents events = new CrossplayEvents(null, display);

  @DisplayName("A battle starts on the display with the shown game's territory, nations and units")
  @Test
  void battleStarted() {
    final Territory germany = data.getMap().getTerritoryOrThrow("Germany");
    final Unit defender = germany.getUnits().iterator().next();

    show(battleStarted(BATTLE, defender.getId() + "\",\"" + UUID.randomUUID()));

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

  @DisplayName("The killed units of a battle reach the display in a list it may change")
  @Test
  void casualtiesCanBeChangedByTheDisplay() {
    final Unit killed = data.getMap().getTerritoryOrThrow("Germany").getUnits().iterator().next();
    show(battleStarted(BATTLE, killed.getId().toString()));

    show(
        """
        {"type":"units_died","battleId":"%s","player":"Germans","dead":["%s"]}"""
            .formatted(BATTLE, killed.getId()));

    @SuppressWarnings("unchecked")
    final ArgumentCaptor<Collection<Unit>> dead = ArgumentCaptor.forClass(Collection.class);
    verify(display)
        .deadUnitNotification(
            eq(UUID.fromString(BATTLE)),
            eq(data.getPlayerList().getPlayerId("Germans")),
            dead.capture(),
            anyMap());
    // the engine hands the display lists it may add to: an unmodifiable one failed each battle
    dead.getValue().add(killed);
    assertThat(dead.getValue()).as("added to like the engine's lists").hasSize(2);
  }

  @DisplayName("Bombing dice reach the display as TripleA's dice")
  @Test
  void bombingResults() {
    givenBattleShown();

    show(
        """
        {"type":"bombing_results","battleId":"%s","cost":7,
         "dice":[{"value":3,"rolledAt":4,"kind":"HIT"}]}"""
            .formatted(BATTLE));

    verify(display).bombingResults(UUID.fromString(BATTLE), List.of(new Die(3, 4, DieType.HIT)), 7);
  }

  @DisplayName("The steps of a battle the board did not see start stay off the battle shown")
  @Test
  void eventsOfABattleNotShownAreLeftOut() {
    givenBattleShown();

    // eg the server dropped the start of the next battle with the oldest events of a long turn
    show(
        """
        {"type":"battle_step","battleId":"%s","step":"Russians select casualties"}"""
            .formatted(OTHER_BATTLE));
    show(
        """
        {"type":"battle_steps","battleId":"%s","steps":["Russians fire"]}"""
            .formatted(OTHER_BATTLE));

    verify(display, never()).gotoBattleStep(any(), anyString());
    verify(display, never()).listBattleSteps(any(), anyList());
  }

  @DisplayName("The steps of the battle shown reach the display")
  @Test
  void eventsOfTheBattleShownAreShown() {
    givenBattleShown();

    show(
        """
        {"type":"battle_step","battleId":"%s","step":"Russians fire"}"""
            .formatted(BATTLE));
    show(DICE);

    verify(display).gotoBattleStep(UUID.fromString(BATTLE), "Russians fire");
    verify(display).notifyDice(any(), eq("Russians fire"));
  }

  @DisplayName("Dice after the end of the battle shown belong to one the board did not see start")
  @Test
  void diceWithoutABattleGoingOnAreLeftOut() {
    givenBattleShown();
    show(
        """
        {"type":"battle_ended","battleId":"%s","message":"Russians win"}"""
            .formatted(BATTLE));

    show(DICE);

    verify(display).battleEnd(UUID.fromString(BATTLE), "Russians win");
    verify(display, never()).notifyDice(any(), anyString());
  }

  @DisplayName(
      "A board opened during a battle shows it from the save when it is asked for casualties")
  @Test
  void questionInABattleNotShownShowsTheBattle() {
    final MustFightBattle battle = givenBattleInGermany(data);
    final Territory germany = data.getMap().getTerritoryOrThrow("Germany");

    events.showBattleAsked(
        casualtiesAsked(battle.getBattleId(), "\"Germany\""), givenSaveWith(battle), data);

    @SuppressWarnings("unchecked")
    final ArgumentCaptor<Collection<Unit>> defending = ArgumentCaptor.forClass(Collection.class);
    verify(display)
        .showBattle(
            eq(battle.getBattleId()),
            eq(germany),
            anyString(),
            eq(List.of()),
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
        .as("the defenders of the battle in the save, found in the shown game by id")
        .isNotEmpty()
        .containsExactlyInAnyOrderElementsOf(germany.getUnits());
    verify(display).listBattleSteps(battle.getBattleId(), battle.getStepStrings());
  }

  @DisplayName("The steps of a battle shown for a question reach the display")
  @Test
  void eventsOfABattleShownForAQuestionAreShown() {
    final MustFightBattle battle = givenBattleInGermany(data);
    events.showBattleAsked(
        casualtiesAsked(battle.getBattleId(), "\"Germany\""), givenSaveWith(battle), data);

    show(
        """
        {"type":"battle_step","battleId":"%s","step":"Russians fire"}"""
            .formatted(battle.getBattleId()));

    verify(display).gotoBattleStep(battle.getBattleId(), "Russians fire");
  }

  @DisplayName("A question in the battle shown leaves the display as it is")
  @Test
  void questionInTheBattleShownShowsItOnce() {
    givenBattleShown();
    final GameData save = mock(GameData.class);

    events.showBattleAsked(casualtiesAsked(UUID.fromString(BATTLE), "\"Germany\""), save, data);

    verifyNoInteractions(save);
  }

  @DisplayName("Casualties of AA fire during a move are not asked in a battle")
  @Test
  void casualtiesDuringAMoveShowNoBattle() {
    final GameData save = mock(GameData.class);

    events.showBattleAsked(casualtiesAsked(UUID.fromString(BATTLE), "null"), save, data);

    verifyNoInteractions(save, display);
  }

  /** The Russians attack Germany in the save; the shown game is the same game. */
  private static MustFightBattle givenBattleInGermany(final GameData data) {
    final MustFightBattle battle =
        new MustFightBattle(
            data.getMap().getTerritoryOrThrow("Germany"),
            data.getPlayerList().getPlayerId("Russians"),
            data,
            new BattleTracker());
    battle.determineStepStrings();
    return battle;
  }

  private static GameData givenSaveWith(final MustFightBattle battle) {
    final BattleTracker tracker = mock(BattleTracker.class);
    when(tracker.getPendingBattle(battle.getBattleId())).thenReturn(battle);
    final BattleDelegate delegate = mock(BattleDelegate.class);
    when(delegate.getBattleTracker()).thenReturn(tracker);
    final GameData save = mock(GameData.class);
    when(save.getBattleDelegate()).thenReturn(delegate);
    return save;
  }

  private static JsonObject casualtiesAsked(final UUID battle, final String territory) {
    return JsonParser.parseString(
            """
            {"type":"casualties","battleId":"%s","territory":%s,"selectFrom":[],"count":1}"""
                .formatted(battle, territory))
        .getAsJsonObject();
  }

  @DisplayName("A move is not shown as an event: the next save brings it")
  @Test
  void movesComeWithTheSave() {
    show("{\"type\":\"units_moved\"}");

    verifyNoInteractions(display);
  }

  private void givenBattleShown() {
    show(battleStarted(BATTLE, UUID.randomUUID().toString()));
  }

  private void show(final String event) {
    final JsonObject json = JsonParser.parseString(event).getAsJsonObject();
    events.show(json, data);
  }

  private static String battleStarted(final String battle, final String defenderIds) {
    return """
        {"type":"battle_started","battleId":"%s","territory":"Germany",
         "title":"Battle in Germany","attackingUnits":[],
         "defendingUnits":["%s"],"attacker":"Russians","defender":"Germans",
         "battleType":"NORMAL"}"""
        .formatted(battle, defenderIds);
  }
}
