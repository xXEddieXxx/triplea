package games.strategy.engine.framework.startup.ui.panels.main;

import static games.strategy.engine.framework.CliProperties.SERVER_PASSWORD;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.base.Preconditions;
import games.strategy.engine.data.GameData;
import games.strategy.engine.framework.startup.launcher.LocalLauncher;
import games.strategy.engine.framework.startup.login.ClientLoginValidator;
import games.strategy.engine.framework.startup.mc.ClientModel;
import games.strategy.engine.framework.startup.mc.HeadedLaunchAction;
import games.strategy.engine.framework.startup.mc.HeadedPlayerTypes;
import games.strategy.engine.framework.startup.mc.ServerModel;
import games.strategy.engine.framework.startup.mc.ServerModel.Hosting;
import games.strategy.engine.framework.startup.ui.ClientSetupPanel;
import games.strategy.engine.framework.startup.ui.LocalSetupPanel;
import games.strategy.engine.framework.startup.ui.MetaSetupPanel;
import games.strategy.engine.framework.startup.ui.ServerSetupPanel;
import games.strategy.engine.framework.startup.ui.SetupPanel;
import games.strategy.engine.framework.startup.ui.panels.main.game.selector.GameSelectorModel;
import games.strategy.engine.framework.startup.ui.panels.main.game.selector.SavedGameLoader;
import games.strategy.engine.framework.startup.ui.posted.game.pbem.PbemSetupPanel;
import games.strategy.engine.framework.startup.ui.posted.game.pbf.PbfSetupPanel;
import games.strategy.engine.lobby.client.login.LobbyLogin;
import games.strategy.engine.lobby.client.login.LoginResult;
import games.strategy.engine.lobby.client.ui.LobbyModel;
import games.strategy.engine.lobby.client.ui.LobbyPanel;
import games.strategy.engine.lobby.crossplay.CrossplayPanel;
import games.strategy.engine.posted.game.pbem.IEmailSender;
import games.strategy.engine.posted.game.pbem.PbemMessagePoster;
import games.strategy.engine.posted.game.pbf.IForumPoster;
import java.awt.Dimension;
import java.nio.file.Path;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import lombok.Getter;
import lombok.Setter;
import org.triplea.game.client.HeadedGameRunner;
import org.triplea.swing.EventThreadJOptionPane;
import org.triplea.swing.SwingComponents;

/** This class provides a way to switch between different ISetupPanel displays. */
public class HeadedServerSetupModel {
  @Getter protected final GameSelectorModel gameSelectorModel;
  // loads a save into the game selector and says whether it loaded
  private final Predicate<Path> saveGameLoader;
  @Getter protected SetupPanel panel = null;

  @Setter private Consumer<SetupPanel> panelChangeListener;
  @Getter @Setter private JFrame ui;
  // set in a client started for one game, eg of the lobby: what to do instead of the main menu
  private @Nullable Runnable oneGameDone;

  public HeadedServerSetupModel(final GameSelectorModel gameSelectorModel) {
    this(gameSelectorModel, save -> SavedGameLoader.load(gameSelectorModel, save));
  }

  @VisibleForTesting
  HeadedServerSetupModel(
      final GameSelectorModel gameSelectorModel, final Predicate<Path> saveGameLoader) {
    this.gameSelectorModel = gameSelectorModel;
    this.saveGameLoader = saveGameLoader;
  }

  /**
   * Shows the main menu; in a client started for one game of the lobby ({@link #playOneGame}) ends
   * that client instead, as its lobby, in the window it came from, is the player's menu.
   */
  public void showSelectType() {
    if (oneGameDone != null) {
      oneGameDone.run();
      return;
    }
    setGameTypePanel(new MetaSetupPanel(this));
  }

  /**
   * Makes this a client for one game, eg hosted or joined from the lobby, which starts a client of
   * its own: wherever it would show the main menu, {@code done} runs instead, eg to end the client,
   * so no second main menu shows. That is when a joined game was left or could not be joined, when
   * the connection to the host or hosting the game failed (after the message saying why), when the
   * player cancelled the host options (quietly), and when the player leaves the setup screen of the
   * game. A host whose game ended goes back to that setup screen, where the game stays open in the
   * lobby.
   */
  public void playOneGame(final Runnable done) {
    oneGameDone = done;
  }

  /**
   * Opens a save the player dropped onto the window, as one from outside ({@link #openSavedGame}).
   * A game of this computer is then to start at once, as it was saved; an email or forum game goes
   * to its own screen, which keeps its posting settings and where the player chooses the nations.
   * On a joined game, whose host chooses the game, a drop does nothing, as Load game is off there.
   *
   * @return whether the save's game is to start now
   */
  public boolean openDroppedSave(final Path save) {
    if (!gameSelectorModel.isCanSelect() || !openSavedGame(save)) {
      return false;
    }
    if (!(panel instanceof LocalSetupPanel)) {
      return false;
    }
    final GameData data = gameSelectorModel.getGameData();
    if (PbemMessagePoster.gameDataHasPlayByEmailOrForumMessengers(data)) {
      // dropped on the screen for games on this computer, which would drop the settings
      showScreenOf(data);
      return false;
    }
    // as the Start button: only a game the screen can start
    return panel.canGameStart();
  }

  /**
   * Opens a save from outside the client, eg from the file manager: on the main menu, which does
   * not show the selected game, like Continue; on a setup screen into that screen.
   *
   * @return whether the save opened: not when it did not load or the player stayed online
   */
  public boolean openSavedGame(final Path save) {
    // the main menu and the online screens show no game selection: continue the save on its screen
    if (panel == null || panel.isFullWindow()) {
      // the save would replace the lobby or the cross-platform screen and end its connection or
      // sign-in: only if the player agrees
      if (panel != null
          && !panel.isMainMenu()
          && JOptionPane.showConfirmDialog(
                  ui,
                  "Opening the saved game leaves \""
                      + panel.getScreenTitle()
                      + "\". Open it anyway?",
                  "Leave this screen?",
                  JOptionPane.OK_CANCEL_OPTION)
              != JOptionPane.OK_OPTION) {
        return false;
      }
      return continueSavedGame(save);
    }
    return saveGameLoader.test(save);
  }

  /**
   * Continues a saved game on its setup screen: an email or forum game on the screen of its kind,
   * which keeps its posting settings, any other game on the screen for games on this computer. If
   * the save does not load, the current screen stays.
   *
   * @return whether the save loaded
   */
  public boolean continueSavedGame(final Path save) {
    if (!saveGameLoader.test(save)) {
      return false;
    }
    showScreenOf(gameSelectorModel.getGameData());
    return true;
  }

  /** The screen of the game's kind: by forum, by email, or else on this computer. */
  private void showScreenOf(final @Nullable GameData data) {
    if (data != null && data.getProperties().get(IForumPoster.NAME) != null) {
      showPbf();
    } else if (data != null && data.getProperties().get(IEmailSender.SUBJECT) != null) {
      showPbem();
    } else {
      showLocal();
    }
  }

  /**
   * Opens a saved game to look at only ({@link LocalLauncher#newViewer}), eg another's game of the
   * forum: nobody plays and nothing is posted. If the save does not load, the current screen stays.
   */
  public void viewSavedGame(final Path save) {
    if (saveGameLoader.test(save)) {
      MainPanelBuilder.launch(
          ui,
          LocalLauncher.newViewer(gameSelectorModel, ui, new HeadedLaunchAction(ui)),
          gameSelectorModel,
          // the other player's save leaves the selection, as after watching
          gameSelectorModel::onGameEnded);
    }
  }

  public void showLocal() {
    setGameTypePanel(new LocalSetupPanel(gameSelectorModel));
  }

  public void showPbf() {
    setGameTypePanel(new PbfSetupPanel(gameSelectorModel));
  }

  /**
   * The setup of a game by forum whose turns go to the thread, eg one where players gathered for a
   * game that has no save yet: the player chooses the map and the nations, the first turn is posted
   * there.
   */
  public void showPbf(final String forumName, final int topicId) {
    final PbfSetupPanel setup = new PbfSetupPanel(gameSelectorModel);
    setup.playInThread(forumName, topicId);
    setGameTypePanel(setup);
  }

  public void showPbem() {
    setGameTypePanel(new PbemSetupPanel(gameSelectorModel));
  }

  /**
   * Starts the game server and then displays the game start screen, awaiting remote game clients.
   */
  public ServerModel showServer() {
    return showServer(
        new ServerModel(gameSelectorModel, new HeadedLaunchAction(ui)),
        () ->
            // the one message of a failure (ServerModel only logs it); blocks until closed, so a
            // one-game client ends only after the player read it
            EventThreadJOptionPane.showMessageDialog(
                ui,
                "The game could not be hosted, eg its network port is in use. Close any other"
                    + " TripleA game you are hosting or choose another port, and check your"
                    + " firewall.",
                "Host a game",
                JOptionPane.ERROR_MESSAGE));
  }

  @VisibleForTesting
  ServerModel showServer(final ServerModel serverModel, final Runnable tellNotHosted) {
    final Hosting hosting = serverModel.initialize();
    if (hosting == Hosting.HOSTED) {
      onServerMessengerCreated(serverModel);
      return serverModel;
    }
    if (hosting == Hosting.FAILED) {
      tellNotHosted.run();
    }
    // the player stays where Host was chosen; a one-game client has no menu to stay on
    if (oneGameDone != null) {
      SwingUtilities.invokeLater(oneGameDone);
    }
    return serverModel;
  }

  private void onServerMessengerCreated(final ServerModel serverModel) {

    serverModel
        .getMessenger()
        .setLoginValidator(
            ClientLoginValidator.builder()
                .password(System.getProperty(SERVER_PASSWORD))
                .serverMessenger(serverModel.getMessenger())
                .build());

    SwingUtilities.invokeLater(
        () -> {
          setGameTypePanel(new ServerSetupPanel(serverModel, gameSelectorModel));

          // for whatever reason, the server window is showing very, very small, causing the nation
          // info to be cut and requiring scroll bars
          final int x = Math.max(ui.getPreferredSize().width, 800);
          final int y = Math.max(ui.getPreferredSize().height, 660);
          ui.setPreferredSize(new Dimension(x, y));
          ui.setSize(new Dimension(x, y));
        });
  }

  /**
   * A method that establishes a connection to a remote game and displays the game start screen
   * after the connection was successfully established.
   */
  public void showClient() {
    Preconditions.checkState(!SwingUtilities.isEventDispatchThread());
    showClient(
        new ClientModel(
            gameSelectorModel,
            this::showSelectType,
            new HeadedLaunchAction(ui),
            HeadedGameRunner::showMainFrame,
            HeadedGameRunner::clientLeftGame,
            HeadedPlayerTypes.CLIENT_PLAYER));
  }

  @VisibleForTesting
  void showClient(final ClientModel model) {
    if (model.createClientMessenger(ui)) {
      SwingUtilities.invokeLater(() -> setGameTypePanel(new ClientSetupPanel(model)));
    } else {
      // createClientMessenger already said why, in a dialog that waited until it was closed
      model.cancel();
      SwingUtilities.invokeLater(this::showSelectType);
    }
  }

  private void setGameTypePanel(final SetupPanel panel) {
    if (this.panel != null) {
      this.panel.cancel();
    }
    this.panel = panel;

    Optional.ofNullable(panelChangeListener).ifPresent(listener -> listener.accept(panel));
  }

  /**
   * Shows the sign-in of the lobby in the main window, as the cross-platform one; once signed in,
   * the lobby. Leaving it shows the main menu again.
   */
  public void login() {
    setGameTypePanel(new LobbyLogin(this::showLobby, this::showSelectType));
  }

  /** Shows the lobby in the main window; leaving it shows the main menu again. */
  private void showLobby(final LoginResult loginResult) {
    final var lobbyModel =
        new LobbyModel(
            loginResult,
            error -> SwingComponents.showError(null, "Error communicating with lobby", error));
    setGameTypePanel(new LobbyPanel(lobbyModel, ui, this::showSelectType));
  }

  /**
   * Shows cross-platform play, the games of the TripleA Mobile server, in the main window; the
   * player signs in there. Leaving it shows the main menu again.
   */
  public void showCrossplay() {
    setGameTypePanel(new CrossplayPanel(this::showSelectType, this::viewSavedGame));
  }
}
