package games.strategy.engine.framework.startup.ui.posted.game.pbem;

import com.google.common.base.Preconditions;
import games.strategy.engine.data.GameState;
import games.strategy.engine.framework.message.PlayerListing;
import games.strategy.engine.framework.startup.launcher.ILauncher;
import games.strategy.engine.framework.startup.launcher.LocalLauncher;
import games.strategy.engine.framework.startup.mc.HeadedLaunchAction;
import games.strategy.engine.framework.startup.mc.HeadedPlayerTypes;
import games.strategy.engine.framework.startup.ui.PlayerSelectorRow;
import games.strategy.engine.framework.startup.ui.PlayerTypes;
import games.strategy.engine.framework.startup.ui.SetupPanel;
import games.strategy.engine.framework.startup.ui.panels.main.game.selector.GameSelectorModel;
import games.strategy.engine.framework.startup.ui.posted.game.DiceServerEditor;
import games.strategy.engine.framework.startup.ui.posted.game.FormCard;
import games.strategy.engine.random.PbemDiceRoller;
import games.strategy.triplea.settings.ClientSetting;
import java.awt.GridBagLayout;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Observable;
import java.util.Observer;
import java.util.Optional;
import javax.swing.Action;
import javax.swing.BorderFactory;
import javax.swing.JPanel;
import org.triplea.swing.SwingAction;
import org.triplea.swing.jpanel.GridBagConstraintsAnchor;
import org.triplea.swing.jpanel.GridBagConstraintsBuilder;
import org.triplea.util.ExitStatus;

/**
 * A panel for setting up Play by Email/Forum. This panel listens to the GameSelectionModel so it
 * can refresh when a new game is selected or save game loaded The MainPanel also listens to this
 * panel, and we notify it through the notifyObservers()
 */
public class PbemSetupPanel extends SetupPanel implements Observer {
  private static final long serialVersionUID = -4027051961383144244L;
  private final GameSelectorModel gameSelectorModel;
  private final DiceServerEditor diceServerEditor;
  private final EmailSenderEditor emailSenderEditor;
  private final List<PlayerSelectorRow> playerTypes = new ArrayList<>();
  private final JPanel localPlayerPanel = new JPanel();

  /**
   * Creates a new instance.
   *
   * @param model the GameSelectionModel, through which changes are obtained when new games are
   *     chosen, or save games loaded
   */
  public PbemSetupPanel(final GameSelectorModel model) {
    gameSelectorModel = model;
    diceServerEditor = new DiceServerEditor(this::fireListener);
    emailSenderEditor = new EmailSenderEditor(this::fireListener);
    layoutComponents();
    layoutPlayers();
    setupListeners();
    loadAll();
  }

  /**
   * One column of cards, as wide as the widest and centered, scrolling in a small window: the
   * players, the dice server and the email cards.
   */
  private void layoutComponents() {
    setLayout(new GridBagLayout());
    setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
    localPlayerPanel.setOpaque(false);
    final FormCard players = new FormCard("Players");
    players.addLine("Choose who plays each nation on this computer.");
    players.addRow(localPlayerPanel);
    add(
        FormCard.newColumn(players, diceServerEditor, emailSenderEditor.build()),
        new GridBagConstraintsBuilder(0, 0)
            .weightX(1.0)
            .weightY(1.0)
            .anchor(GridBagConstraintsAnchor.NORTH)
            .build());
  }

  private void layoutPlayers() {
    layoutPlayerComponents(localPlayerPanel, playerTypes, gameSelectorModel.getGameData());
  }

  @Override
  public List<Action> getUserActions() {
    return List.of();
  }

  @Override
  public boolean isCancelButtonVisible() {
    return true;
  }

  @Override
  public boolean hasResourceModifiers() {
    return true;
  }

  @Override
  public String getScreenTitle() {
    return getWayToPlayTitle("PlayByEmail");
  }

  private void setupListeners() {
    // register, so we get notified when the game model (GameData) changes
    // (e.g if the user load a save game or selects another game)
    gameSelectorModel.addObserver(this);
  }

  private void loadAll() {
    Optional.ofNullable(gameSelectorModel.getGameData())
        .map(GameState::getProperties)
        .ifPresent(
            properties -> {
              diceServerEditor.populateFromGameProperties(properties);
              emailSenderEditor.populateFromGameProperties(properties);
            });
  }

  /** Called when the current game changes. */
  @Override
  public void cancel() {
    gameSelectorModel.deleteObserver(this);
  }

  /** Called when the observers detect change, to see if the game is in a start-able state. */
  @Override
  public boolean canGameStart() {
    final boolean diceServerValid = diceServerEditor.areFieldsValid();
    final boolean emailFieldsValid = emailSenderEditor.areFieldsValid();
    final boolean gameSelected = emailFieldsValid && gameSelectorModel.getGameData() != null;
    final boolean atLeastOnePlayerIsEnabled =
        playerTypes.stream().anyMatch(PlayerSelectorRow::isPlayerEnabled);
    return diceServerValid && emailFieldsValid && gameSelected && atLeastOnePlayerIsEnabled;
  }

  @Override
  public void postStartGame() {
    final GameState data = gameSelectorModel.getGameData();

    Preconditions.checkNotNull(
        data,
        "Game Data must not be null when starting a game, "
            + "this error indicates a programming bug that allowed for the start game button to be "
            + "enabled without first valid game data being loaded. ");
    if (diceServerEditor.areFieldsValid()) {
      diceServerEditor.applyToGameProperties(data.getProperties());
    }
    emailSenderEditor.applyToGameProperties(data.getProperties());
  }

  /**
   * Is called in response to the GameSelectionModel being updated. It means the we have to reload
   * the form
   *
   * @param o always null
   * @param arg always null
   */
  @Override
  public void update(final Observable o, final Object arg) {
    SwingAction.invokeNowOrLater(
        () -> {
          loadAll();
          layoutPlayers();
        });
  }

  /** Called when the user hits play. */
  @Override
  public Optional<ILauncher> getLauncher() {
    Preconditions.checkNotNull(
        gameSelectorModel.getGameData(),
        "Game Data must not be null when launching a game, "
            + "this error indicates a programming bug that allowed for the start game button to be "
            + "enabled without first valid game data being loaded. ");

    if (emailSenderEditor.isForgetPasswordOnShutdown()) {
      ExitStatus.addExitAction(
          () -> {
            ClientSetting.emailPassword.resetValue();
            ClientSetting.flush();
          });
    }

    final PbemDiceRoller randomSource = new PbemDiceRoller(diceServerEditor.newDiceServer());
    final Map<String, PlayerTypes.Type> playerTypes = new HashMap<>();
    final Map<String, Boolean> playersEnabled = new HashMap<>();
    for (final PlayerSelectorRow player : this.playerTypes) {
      playerTypes.put(player.getPlayerName(), player.getPlayerType());
      playersEnabled.put(player.getPlayerName(), player.isPlayerEnabled());
    }
    // we don't need the playerToNode list, the
    // disable-able players, or the alliances
    // list, for a local game
    final PlayerListing pl =
        new PlayerListing(
            null,
            playersEnabled,
            playerTypes,
            gameSelectorModel.getGameName(),
            gameSelectorModel.getGameRound(),
            null,
            null);
    return Optional.of(
        new LocalLauncher(
            gameSelectorModel,
            randomSource,
            pl,
            this,
            new HeadedLaunchAction(this),
            new PlayerTypes(HeadedPlayerTypes.getPlayerTypes())));
  }
}
