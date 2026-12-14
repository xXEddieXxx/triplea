package games.strategy.triplea.ui;

import static org.assertj.core.api.Assertions.assertThat;

import games.strategy.engine.data.GameData;
import games.strategy.engine.stats.ProductionStat;
import games.strategy.engine.stats.ResourceStat;
import games.strategy.engine.stats.TuvStat;
import games.strategy.engine.stats.UnitsStat;
import games.strategy.triplea.Constants;
import games.strategy.triplea.xml.TestMapGameData;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.List;
import javax.swing.Icon;
import javax.swing.ImageIcon;
import javax.swing.JLabel;
import javax.swing.JTable;
import javax.swing.table.TableCellRenderer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The formatting of the side panel's tables: Players, Resources and Technology. */
final class SidePanelTableTest {
  @Test
  @DisplayName("Players columns have short titles, their tool tips say what they mean")
  void playersColumnTitles() {
    final GameData gameData = TestMapGameData.REVISED.getGameData();
    final var pus = new ResourceStat(gameData.getResourceList().getResourceOrThrow(Constants.PUS));

    assertThat(StatPanel.shortTitle(new ProductionStat()))
        .as("production is abbreviated so that all columns fit the narrow panel")
        .isEqualTo("Prod.");
    assertThat(StatPanel.shortTitle(new TuvStat())).isEqualTo("TUV");
    assertThat(StatPanel.toolTip(new TuvStat()))
        .as("the abbreviation is spelled out")
        .contains("total unit value");
    assertThat(StatPanel.toolTip(new UnitsStat())).startsWith("Units: ");
    assertThat(StatPanel.toolTip(pus))
        .as("a resource column says it is the amount the player has")
        .isEqualTo("PUs: the amount the player has now");
  }

  @Test
  @DisplayName("Resources show the amount and the income with its sign")
  void resourceAmountAndIncome() {
    assertThat(EconomyPanel.amountAndIncome(12, 5)).isEqualTo("12 (+5)");
    assertThat(EconomyPanel.amountAndIncome(3, -2)).isEqualTo("3 (-2)");
    assertThat(EconomyPanel.amountAndIncome(0, 0))
        .as("no income still reads as a change of nothing")
        .isEqualTo("0 (+0)");
  }

  @Test
  @DisplayName("Technologies show a painted check mark for yes and a dash for no")
  void technologyMarks() {
    final JTable table =
        new JTable(
            new Object[][] {{"Jet Power", Constants.SIGN_TECH_ENABLED}},
            new String[] {"Technology", "Russians"});

    final JLabel yes =
        (JLabel)
            new TechnologyPanel.MarkRenderer()
                .getTableCellRendererComponent(
                    table, Constants.SIGN_TECH_ENABLED, false, false, 0, 1);

    assertThat(yes.getIcon())
        .as("a painted check, the ✓ glyph is missing from some fonts")
        .isInstanceOf(MarkIcon.class);
    assertThat(yes.getText()).isEmpty();
    assertThat(TechnologyPanel.markOf(Constants.SIGN_TECH_NOT_ENABLED)).isEqualTo("–");
    assertThat(TechnologyPanel.markOf("3")).as("the tokens row keeps its number").isEqualTo("3");
  }

  @Test
  @DisplayName("Technology names shorten to initials, a long single word is cut")
  void technologyAbbreviations() {
    assertThat(TechnologyPanel.abbreviation("Long Range Aircraft")).isEqualTo("LRA");
    assertThat(TechnologyPanel.abbreviation("Super subs")).isEqualTo("SS");
    assertThat(TechnologyPanel.abbreviation("AA Radar"))
        .as("a word in capitals stays whole")
        .isEqualTo("AAR");
    assertThat(TechnologyPanel.abbreviation("Paratroopers")).isEqualTo("Para.");
    assertThat(TechnologyPanel.abbreviation("Rockets"))
        .as("short enough as it is")
        .isEqualTo("Rockets");
  }

  @Test
  @DisplayName("At the narrow panel all technology names are short, wider all are in full")
  void namesShortenWhenNarrow() {
    final JTable table =
        new JTable(
            new Object[][] {{"Long Range Aircraft"}, {"Jet Power"}}, new String[] {"Technology"});
    final TableCellRenderer renderer =
        SidePanelTable.newShorteningRenderer(TechnologyPanel::abbreviation);

    table.setSize(240, 200);
    final JLabel narrow =
        (JLabel) renderer.getTableCellRendererComponent(table, "Jet Power", false, false, 1, 0);
    final String narrowText = narrow.getText();
    final String narrowTip = narrow.getToolTipText();
    table.setSize(800, 200);
    final JLabel wide =
        (JLabel) renderer.getTableCellRendererComponent(table, "Jet Power", false, false, 1, 0);

    assertThat(narrowText)
        .as("Long Range Aircraft would take more than two fifths: all are short alike")
        .isEqualTo("JP");
    assertThat(narrowTip).as("the full name on hover").isEqualTo("Jet Power");
    assertThat(wide.getText()).isEqualTo("Jet Power");
  }

  @Test
  @DisplayName("Players show their flag alone, the name as tool tip and accessible name")
  void playersAsFlags() {
    final JTable table =
        new JTable(new Object[][] {{"Russians"}, {"Allies"}}, new String[] {"Player"});
    final Icon flag = new ImageIcon(new BufferedImage(12, 12, BufferedImage.TYPE_INT_ARGB));
    final TableCellRenderer renderer =
        SidePanelTable.newFlagOnlyRenderer(row -> row == 0 ? flag : null);

    final JLabel nation =
        (JLabel) renderer.getTableCellRendererComponent(table, "Russians", false, false, 0, 0);
    final String nationText = nation.getText();
    final String nationTip = nation.getToolTipText();
    final String nationName = nation.getAccessibleContext().getAccessibleName();
    final JLabel alliance =
        (JLabel) renderer.getTableCellRendererComponent(table, "Allies", false, false, 1, 0);

    assertThat(nationText).as("no name beside the flag, the values get the room").isEmpty();
    assertThat(List.of(nationTip, nationName)).containsOnly("Russians");
    assertThat(alliance.getText()).as("an alliance's total has no flag").isEqualTo("Allies");
  }

  @Test
  @DisplayName("Stripes mix a share of the text color into the background")
  void blendMixesColors() {
    assertThat(SidePanelTable.blend(Color.BLACK, Color.WHITE, 0.1))
        .as("10 % of white on black")
        .isEqualTo(new Color(26, 26, 26));
    assertThat(SidePanelTable.blend(Color.BLACK, Color.WHITE, 0)).isEqualTo(Color.BLACK);
  }
}
