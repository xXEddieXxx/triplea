package games.strategy.engine.framework.startup.ui.panels.main;

import static org.assertj.core.api.Assertions.assertThat;

import games.strategy.engine.data.GameData;
import games.strategy.engine.framework.I18nEngineFramework;
import games.strategy.engine.framework.startup.launcher.ILauncher;
import games.strategy.engine.framework.startup.ui.SetupPanel;
import games.strategy.engine.framework.startup.ui.panels.main.game.selector.GameSelectorModel;
import games.strategy.triplea.settings.ClientSetting;
import games.strategy.triplea.xml.TestMapGameData;
import java.awt.Component;
import java.awt.Container;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import javax.swing.AbstractButton;
import javax.swing.Action;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.sonatype.goodies.prefs.memory.MemoryPreferences;

final class MainPanelTest {
  private final String startGame = text("startup.MainPanel.btn.Play.Lbl");
  // the accessible name and tool tip of the icon-only link back
  private final String backToMainMenu = "Back to Main menu";
  // the main menu's way out, which setup screens no longer have
  private final String quit = "Quit";
  // the game selection's button to choose another game
  private final String changeGame = "Change map...";

  private final GameSelectorModel gameSelectorModel = new GameSelectorModel();
  private HeadedServerSetupModel model;
  private MainPanel mainPanel;

  @BeforeEach
  void givenMainPanel() {
    ClientSetting.setPreferences(new MemoryPreferences());
    model = new HeadedServerSetupModel(gameSelectorModel);
    mainPanel = MainPanelBuilder.buildMainPanel(model, gameSelectorModel);
  }

  @AfterEach
  void resetClientSettingPreferences() {
    ClientSetting.resetPreferences();
  }

  @DisplayName("The main menu fills the window: no game selection and no footer buttons")
  @Test
  void mainMenuHidesGameSelectionAndFooter() {
    model.showSelectType();

    assertThat(buttonTitles(mainPanel))
        .as("choosing how to play comes before choosing a game; the window's close button quits")
        .doesNotContain(quit, startGame, backToMainMenu, changeGame);
  }

  @DisplayName("The main menu has no scroll bars, a setup screen scrolls")
  @Test
  void onlySetupScreensScroll() {
    model.showSelectType();
    final boolean menuScrolls = isInScrollPane(model.getPanel());
    model.showLocal();

    assertThat(List.of(menuScrolls, isInScrollPane(model.getPanel())))
        .as("the main menu fits the window by hiding parts; setup screens may be long")
        .containsExactly(false, true);
  }

  @DisplayName("An online screen takes the window's height, so its chat at the bottom stays shown")
  @Test
  void onlineScreenDoesNotScroll() {
    final SetupPanel onlineScreen = new OnlineScreen();

    mainPanel.setSetupPanel(onlineScreen);

    assertThat(isInScrollPane(onlineScreen))
        .as("in a scroll pane it was as high as it wanted, and the chat fell below a small window")
        .isFalse();
  }

  /** A screen like the lobby or cross-platform play, which fills the window. */
  private static final class OnlineScreen extends SetupPanel {
    @Override
    public boolean isFullWindow() {
      return true;
    }

    @Override
    public List<Action> getUserActions() {
      return List.of();
    }

    @Override
    public String getScreenTitle() {
      return "Lobby";
    }

    @Override
    public boolean isCancelButtonVisible() {
      return false;
    }

    @Override
    public void cancel() {}

    @Override
    public boolean canGameStart() {
      return false;
    }

    @Override
    public void postStartGame() {}

    @Override
    public Optional<? extends ILauncher> getLauncher() {
      return Optional.empty();
    }
  }

  private static boolean isInScrollPane(final Component component) {
    return SwingUtilities.getAncestorOfClass(JScrollPane.class, component) != null;
  }

  @DisplayName("Leaving the main menu brings back the game selection and the footer")
  @Test
  void setupScreenAfterMainMenuShowsGameSelection() {
    model.showSelectType();
    model.showLocal();

    assertThat(buttonTitles(mainPanel))
        .as("the local game screen needs the game selection again")
        .contains(startGame, changeGame);
  }

  @DisplayName(
      "A setup screen has the players and the game's options on tabs, the map in its column; the"
          + " main menu has neither")
  @Test
  void setupScreenShowsGameOptionsOnTheirTab() throws Exception {
    final GameData revised = TestMapGameData.REVISED.getGameData();
    gameSelectorModel.setGameData(revised);
    model.showLocal();
    // the game's part updates on the Swing thread
    SwingUtilities.invokeAndWait(() -> {});
    final JTabbedPane tabs = findTabs(mainPanel);
    final List<String> onPlayersTab = buttonTitles(mainPanel);
    tabs.setSelectedIndex(1);
    final List<String> onOptionsTab = buttonTitles(mainPanel);
    model.showPbem();
    final int tabOfNextScreen = tabs.getSelectedIndex();

    model.showSelectType();

    assertThat(List.of(tabs.getTitleAt(0), tabs.getTitleAt(1)))
        .as("the count tells there are options before the tab is opened")
        .containsExactly(
            "Players", "Game options · " + revised.getProperties().getEditableProperties().size());
    assertThat(onPlayersTab)
        .as("the players first; the map's card and the income switch stay in the column")
        .contains(
            "Load game...",
            startGame,
            // the local game's players have income fields for it to show
            text("startup.SetupPanel.resourceModifiers.Lbl"))
        .doesNotContain("Reset");
    assertThat(onOptionsTab)
        .as("the options with the whole width of the tab")
        .contains("Reset", "Rule sets", "Load game...");
    assertThat(tabOfNextScreen).as("each screen starts with its players").isZero();
    assertThat(buttonTitles(mainPanel))
        .as("the main menu chooses how to play first")
        .doesNotContain("Reset", "Load game...");
  }

  private static JTabbedPane findTabs(final Container container) {
    return allComponents(container)
        .filter(JTabbedPane.class::isInstance)
        .map(JTabbedPane.class::cast)
        .findFirst()
        .orElseThrow();
  }

  private static Stream<Component> allComponents(final Container container) {
    return Arrays.stream(container.getComponents())
        .flatMap(
            component ->
                Stream.concat(
                    Stream.of(component),
                    component instanceof Container inner ? allComponents(inner) : Stream.empty()));
  }

  @DisplayName("A setup screen has the link back at the top, Start Game in the footer, no Quit")
  @Test
  void setupScreenShowsBackLinkAndStartGame() {
    model.showLocal();

    assertThat(buttonTitles(mainPanel))
        .as("the bar leaves the screen, the footer keeps only the ways forward")
        .contains(backToMainMenu, startGame)
        .doesNotContain("Cancel", quit);
    assertThat(mainPanel.getScreenTitle())
        .as("the bar and the links back of pages opened here name the screen")
        .isEqualTo(text("startup.SetupPanelModel.btn.StartLocalGame.Lbl"));
  }

  @DisplayName("The link back of a setup screen cancels it and shows the main menu")
  @Test
  void backLinkReturnsToMainMenu() {
    model.showLocal();

    findButton(mainPanel, backToMainMenu).doClick();

    assertThat(model.getPanel().isMainMenu())
        .as("the link does what Cancel did: the screen is cancelled for the main menu")
        .isTrue();
  }

  private static AbstractButton findButton(final Container container, final String title) {
    return Arrays.stream(container.getComponents())
        .flatMap(MainPanelTest::buttonsOf)
        .filter(button -> title.equals(button.getAccessibleContext().getAccessibleName()))
        .findFirst()
        .orElseThrow();
  }

  private static Stream<AbstractButton> buttonsOf(final Component component) {
    if (component instanceof AbstractButton button) {
      return Stream.of(button);
    }
    return component instanceof Container container
        ? Arrays.stream(container.getComponents()).flatMap(MainPanelTest::buttonsOf)
        : Stream.empty();
  }

  private static String text(final String key) {
    return I18nEngineFramework.get().getText(key);
  }

  /**
   * The titles of the buttons a player can see, so not those in hidden panels; the icon-only link
   * back is named by its tool tip, where it leads.
   */
  private static List<String> buttonTitles(final Container container) {
    return Arrays.stream(container.getComponents()).flatMap(MainPanelTest::buttonTitlesOf).toList();
  }

  private static Stream<String> buttonTitlesOf(final Component component) {
    if (!component.isVisible()) {
      return Stream.empty();
    }
    if (component instanceof AbstractButton button) {
      return Stream.ofNullable(
          button.getText().isEmpty() ? button.getToolTipText() : button.getText());
    }
    return component instanceof Container container
        ? buttonTitles(container).stream()
        : Stream.empty();
  }
}
