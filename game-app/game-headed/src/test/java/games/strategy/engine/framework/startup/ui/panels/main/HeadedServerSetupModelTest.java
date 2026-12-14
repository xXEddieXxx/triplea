package games.strategy.engine.framework.startup.ui.panels.main;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import games.strategy.engine.data.GameData;
import games.strategy.engine.framework.startup.mc.ClientModel;
import games.strategy.engine.framework.startup.mc.ServerModel;
import games.strategy.engine.framework.startup.mc.ServerModel.Hosting;
import games.strategy.engine.framework.startup.ui.LocalSetupPanel;
import games.strategy.engine.framework.startup.ui.SetupPanel;
import games.strategy.engine.framework.startup.ui.panels.main.game.selector.GameSelectorModel;
import games.strategy.engine.framework.startup.ui.posted.game.pbem.PbemSetupPanel;
import games.strategy.engine.framework.startup.ui.posted.game.pbf.PbfSetupPanel;
import games.strategy.engine.posted.game.pbem.IEmailSender;
import games.strategy.engine.posted.game.pbf.IForumPoster;
import games.strategy.triplea.settings.ClientSetting;
import games.strategy.triplea.xml.TestMapGameData;
import java.awt.Window;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.sonatype.goodies.prefs.memory.MemoryPreferences;

final class HeadedServerSetupModelTest {
  private final GameSelectorModel gameSelectorModel = new GameSelectorModel();

  @BeforeEach
  void givenClientSettings() {
    ClientSetting.setPreferences(new MemoryPreferences());
  }

  @AfterEach
  void resetClientSettingPreferences() {
    ClientSetting.resetPreferences();
  }

  @DisplayName("A client started for one game of the lobby ends where it would show the main menu")
  @Test
  void oneGameClientEndsInsteadOfMainMenu() {
    final HeadedServerSetupModel model = new HeadedServerSetupModel(gameSelectorModel);
    final List<String> done = new ArrayList<>();
    model.playOneGame(() -> done.add("done"));

    model.showSelectType();

    assertThat(done)
        .as("a second main menu next to the lobby's window confused the player")
        .containsExactly("done");
    assertThat(model.getPanel()).as("no main menu was built").isNull();
  }

  @DisplayName("A client for one game whose connection failed ends instead of keeping a menu")
  @Test
  void oneGameClientEndsWhenConnectionFails() throws Exception {
    final HeadedServerSetupModel model = new HeadedServerSetupModel(gameSelectorModel);
    final List<String> done = new ArrayList<>();
    model.playOneGame(() -> done.add("done"));
    final ClientModel notConnected = mock(ClientModel.class);
    when(notConnected.createClientMessenger(any())).thenReturn(false);

    model.showClient(notConnected);
    SwingUtilities.invokeAndWait(() -> {});

    assertThat(done)
        .as("the main menu built at the start stayed next to the lobby's window")
        .containsExactly("done");
    verify(notConnected).cancel();
  }

  @DisplayName("A host for one game that could not host says so, then ends instead of a menu")
  @Test
  void oneGameHostEndsWhenHostingFails() throws Exception {
    final HeadedServerSetupModel model = new HeadedServerSetupModel(gameSelectorModel);
    final List<String> shown = new ArrayList<>();
    model.playOneGame(() -> shown.add("done"));

    model.showServer(givenServer(Hosting.FAILED), () -> shown.add("not hosted"));
    SwingUtilities.invokeAndWait(() -> {});

    assertThat(shown)
        .as("the player reads why before the client ends; no main menu stays")
        .containsExactly("not hosted", "done");
  }

  @DisplayName("A host for one game whose player cancelled the host options ends without a message")
  @Test
  void oneGameHostEndsQuietlyWhenCancelled() throws Exception {
    final HeadedServerSetupModel model = new HeadedServerSetupModel(gameSelectorModel);
    final List<String> shown = new ArrayList<>();
    model.playOneGame(() -> shown.add("done"));

    model.showServer(givenServer(Hosting.CANCELLED), () -> shown.add("not hosted"));
    SwingUtilities.invokeAndWait(() -> {});

    assertThat(shown)
        .as("Cancel is no failure: no message, and no main menu in a one-game client")
        .containsExactly("done");
  }

  @DisplayName("Cancelling the host options or a failed hosting keeps the player on the menu")
  @Test
  void hostNotOpenedKeepsMenu() throws Exception {
    final HeadedServerSetupModel model = new HeadedServerSetupModel(gameSelectorModel);
    final List<String> shown = new ArrayList<>();

    model.showServer(givenServer(Hosting.CANCELLED), () -> shown.add("cancelled"));
    model.showServer(givenServer(Hosting.FAILED), () -> shown.add("not hosted"));
    SwingUtilities.invokeAndWait(() -> {});

    assertThat(shown).as("only the failure says why, once").containsExactly("not hosted");
    assertThat(model.getPanel()).as("the menu Host was chosen on stays, none is built").isNull();
  }

  private static ServerModel givenServer(final Hosting hosting) {
    final ServerModel serverModel = mock(ServerModel.class);
    when(serverModel.initialize()).thenReturn(hosting);
    return serverModel;
  }

  @DisplayName("Continuing an email game opens its own screen, which keeps its email settings")
  @Test
  void emailGameContinuesOnEmailScreen() {
    final GameData save = TestMapGameData.REVISED.getGameData();
    save.getProperties().set(IEmailSender.SUBJECT, "Our game");
    final HeadedServerSetupModel model = givenModelLoading(save);

    model.continueSavedGame(Path.of("email game.tsvg"));

    assertThat(model.getPanel())
        .as("the screen for games on this computer would clear the email settings at the start")
        .isInstanceOf(PbemSetupPanel.class);
  }

  @DisplayName("Continuing any other game opens the screen for games on this computer")
  @Test
  void otherGameContinuesOnLocalScreen() {
    final HeadedServerSetupModel model = givenModelLoading(TestMapGameData.REVISED.getGameData());

    model.continueSavedGame(Path.of("my game.tsvg"));

    assertThat(model.getPanel())
        .as("a save without email or forum settings is played on this computer")
        .isInstanceOf(LocalSetupPanel.class);
  }

  @DisplayName("Continuing a forum game opens its own screen, which keeps its forum settings")
  @Test
  void forumGameContinuesOnForumScreen() {
    final GameData save = TestMapGameData.REVISED.getGameData();
    save.getProperties().set(IForumPoster.NAME, "Our forum");
    final HeadedServerSetupModel model = givenModelLoading(save);

    model.continueSavedGame(Path.of("forum game.tsvg"));

    assertThat(model.getPanel())
        .as("the screen for games on this computer would clear the forum settings at the start")
        .isInstanceOf(PbfSetupPanel.class);
  }

  @DisplayName("A save opened from outside, eg the file manager, on the main menu is continued")
  @Test
  void saveOpenedOnMainMenuIsContinued() {
    final HeadedServerSetupModel model = givenModelLoading(TestMapGameData.REVISED.getGameData());
    model.showSelectType();

    model.openSavedGame(Path.of("my game.tsvg"));

    assertThat(model.getPanel())
        .as("the main menu does not show the loaded game, its setup screen does")
        .isInstanceOf(LocalSetupPanel.class);
  }

  @DisplayName("A save opened from outside on a setup screen is loaded into that screen")
  @Test
  void saveOpenedOnSetupScreenStaysThere() {
    final GameData save = TestMapGameData.REVISED.getGameData();
    final HeadedServerSetupModel model = givenModelLoading(save);
    model.showLocal();
    final SetupPanel screen = model.getPanel();

    model.openSavedGame(Path.of("my game.tsvg"));

    assertThat(model.getPanel()).as("eg a hosted game keeps its screen").isSameAs(screen);
    assertThat(gameSelectorModel.getGameData())
        .as("the save is loaded into the screen that is open")
        .isSameAs(save);
  }

  @DisplayName("A save that does not load leaves the player on the current screen")
  @Test
  void failedLoadKeepsScreen() {
    final HeadedServerSetupModel model =
        new HeadedServerSetupModel(gameSelectorModel, save -> false);

    model.continueSavedGame(Path.of("broken.tsvg"));

    assertThat(model.getPanel())
        .as("the error dialog explains the failure; no setup screen opens behind it")
        .isNull();
  }

  @DisplayName("A dropped save of a game on this computer starts; a forum game first asks nations")
  @Test
  void droppedSaveStartsLocalGame() {
    final GameData forumGame = TestMapGameData.REVISED.getGameData();
    forumGame.getProperties().set(IForumPoster.NAME, "Our forum");
    final HeadedServerSetupModel local = givenModelLoading(TestMapGameData.REVISED.getGameData());
    local.showSelectType();
    final HeadedServerSetupModel forum = givenModelLoading(forumGame);
    forum.showSelectType();

    final boolean localStarts = local.openDroppedSave(Path.of("my game.tsvg"));
    final boolean forumStarts = forum.openDroppedSave(Path.of("forum game.tsvg"));

    assertThat(List.of(localStarts, forumStarts))
        .as("the forum game stays on its screen, where the player chooses the nations to play")
        .containsExactly(true, false);
    assertThat(forum.getPanel()).isInstanceOf(PbfSetupPanel.class);
  }

  @DisplayName("A forum save dropped on the local screen goes to its own screen, not started")
  @Test
  void droppedForumSaveOnLocalScreenKeepsItsSettings() {
    final GameData forumGame = TestMapGameData.REVISED.getGameData();
    forumGame.getProperties().set(IForumPoster.NAME, "Our forum");
    final HeadedServerSetupModel model = givenModelLoading(forumGame);
    model.showLocal();

    final boolean starts = model.openDroppedSave(Path.of("forum game.tsvg"));

    assertThat(starts).as("the local screen would clear the forum settings at the start").isFalse();
    assertThat(model.getPanel()).isInstanceOf(PbfSetupPanel.class);
  }

  @DisplayName("A drop on a joined game loads nothing: its host chooses the game")
  @Test
  void dropOnJoinedGameLoadsNothing() {
    final GameData save = TestMapGameData.REVISED.getGameData();
    final HeadedServerSetupModel model = givenModelLoading(save);
    gameSelectorModel.setCanSelect(false);

    final boolean starts = model.openDroppedSave(Path.of("my game.tsvg"));

    assertThat(starts).as("as Load game is off there").isFalse();
    assertThat(gameSelectorModel.getGameData()).as("nothing loaded").isNotSameAs(save);
  }

  @DisplayName("A dropped save that does not load starts nothing")
  @Test
  void droppedBrokenSaveStartsNothing() {
    final HeadedServerSetupModel model =
        new HeadedServerSetupModel(gameSelectorModel, save -> false);
    model.showLocal();

    assertThat(model.openDroppedSave(Path.of("broken.tsvg")))
        .as("the game selected on the screen stays, nothing starts")
        .isFalse();
  }

  @DisplayName("A save to watch that does not load opens nothing")
  @Test
  void failedLoadWatchesNothing() {
    final HeadedServerSetupModel model =
        new HeadedServerSetupModel(gameSelectorModel, save -> false);

    final int windows = Window.getWindows().length;

    // a launch would open the loading window, or throw without a display
    assertThatCode(() -> model.viewSavedGame(Path.of("broken.tsvg")))
        .as("no game to launch: the error dialog explains the failure")
        .doesNotThrowAnyException();
    assertThat(Window.getWindows()).as("no loading window opens").hasSize(windows);
  }

  private HeadedServerSetupModel givenModelLoading(final GameData save) {
    return new HeadedServerSetupModel(
        gameSelectorModel,
        file -> {
          gameSelectorModel.setGameData(save);
          return true;
        });
  }
}
