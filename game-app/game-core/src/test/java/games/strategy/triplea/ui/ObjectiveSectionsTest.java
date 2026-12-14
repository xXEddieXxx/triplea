package games.strategy.triplea.ui;

import static org.assertj.core.api.Assertions.assertThat;

import games.strategy.engine.data.GameData;
import games.strategy.triplea.attachments.RulesAttachment;
import games.strategy.triplea.ui.ObjectiveSections.Objective;
import games.strategy.triplea.ui.ObjectiveSections.Section;
import games.strategy.triplea.xml.TestMapGameData;
import java.util.List;
import java.util.Properties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

final class ObjectiveSectionsTest {
  private static final String GAME = "World_War_II_v3_1941_Test.";

  private final GameData data = TestMapGameData.WW2V3_1941.getGameData();

  @Test
  @DisplayName("Objectives are grouped by the map's sections, each with its status and PUs")
  void objectivesGroupedWithStatusAndReward() {
    final Properties properties = givenGermanObjectives();

    final List<Section> sections =
        new ObjectiveSections(properties.entrySet(), data)
            .evaluate(new ObjectiveDummyDelegateBridge(data));

    assertThat(sections)
        .extracting(Section::name)
        .as("one section per group, other games ignored")
        .containsExactly("Germans");
    assertThat(sections.getFirst().objectives())
        .as("in the group's order, HTML dropped; Germany holds the west at the start, not the east")
        .containsExactly(
            new Objective("Hold Western Europe", true, "Met", "+5 PUs"),
            new Objective("Take 3 of the East", false, "Not met", "+5 PUs"));
    assertThat(sections.getFirst().metCount()).as("one of two met").isEqualTo(1);
  }

  private static Properties givenGermanObjectives() {
    final Properties properties = new Properties();
    // listed in reverse: the group's list decides the order
    properties.setProperty(
        GAME + "TABLEGROUP.1;Germans", "objectiveAttachment1;objectiveAttachment2");
    properties.setProperty(GAME + "Germans;objectiveAttachment2", "Take 3 of the East");
    properties.setProperty(GAME + "Germans;objectiveAttachment1", "Hold <b>Western Europe</b>");
    properties.setProperty("Another_Game.Germans;objectiveAttachment3", "Not this game");
    return properties;
  }

  @Test
  @DisplayName("The status says how often an objective counts and how many uses are left")
  void statusNamesMultipleAndUses() throws Exception {
    final RulesAttachment unlimited = givenObjectiveWithUses(-1);
    final RulesAttachment twoLeft = givenObjectiveWithUses(2);
    final RulesAttachment usedUp = givenObjectiveWithUses(0);

    assertThat(ObjectiveSections.statusNotMet(unlimited))
        .as("unlimited uses add nothing")
        .isEqualTo("Not met");
    assertThat(ObjectiveSections.statusNotMet(twoLeft))
        .as("uses left are counted also while not met")
        .isEqualTo("Not met · 2 uses left");
    assertThat(ObjectiveSections.statusMet(twoLeft))
        .as("uses left are counted")
        .isEqualTo("Met · 2 uses left");
    assertThat(ObjectiveSections.statusMet(usedUp)).as("no uses left").isEqualTo("Met · used up");
  }

  private RulesAttachment givenObjectiveWithUses(final int uses) throws Exception {
    final RulesAttachment rules = new RulesAttachment("objectiveAttachmentX", null, data);
    rules.getPropertyOrThrow("uses").setValue(uses);
    return rules;
  }

  @Test
  @DisplayName("An objective counting each territory pays per territory, as the end turn does")
  void rewardCountsEachTerritory() throws Exception {
    final RulesAttachment perTerritory = givenObjectivePayingForEach("Germany:Poland");

    perTerritory.isSatisfied(null, new ObjectiveDummyDelegateBridge(data));

    assertThat(ObjectiveSections.reward(perTerritory, 2))
        .as("3 PUs for each of the 2 territories Germany holds, doubled by the PU multiplier")
        .isEqualTo("+12 PUs");
  }

  private RulesAttachment givenObjectivePayingForEach(final String territories) throws Exception {
    final RulesAttachment rules =
        new RulesAttachment(
            "objectiveAttachmentX", data.getPlayerList().getPlayerId("Germans"), data);
    rules.getPropertyOrThrow("objectiveValue").setValue(3);
    rules.getPropertyOrThrow("directOwnershipTerritories").setValue("each:" + territories);
    return rules;
  }

  @Test
  @DisplayName("Objective texts lose their HTML tags but keep line breaks and characters")
  void plainTextFromHtml() {
    assertThat(ObjectiveSections.plainText("<html>A &amp; B<br/>C &lt;5&gt;</html>"))
        .as("tags gone, <br/> a line break, entities decoded")
        .isEqualTo("A & B\nC <5>");
  }
}
