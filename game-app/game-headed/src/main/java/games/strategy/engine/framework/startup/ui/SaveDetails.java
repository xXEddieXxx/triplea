package games.strategy.engine.framework.startup.ui;

import games.strategy.engine.data.GameData;
import games.strategy.engine.data.GamePlayer;
import games.strategy.engine.data.GamePlayer.Type;
import games.strategy.engine.data.GameStep;
import games.strategy.engine.posted.game.pbem.IEmailSender;
import games.strategy.engine.posted.game.pbf.IForumPoster;
import games.strategy.triplea.Constants;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;

/**
 * What a save tells about its game, for the Load game page to help choose which one to continue:
 * game and map, round, step and the nation on turn, how it is played and who plays each nation.
 *
 * @param playerOnTurn The nation whose step it is; "" for a step of no nation.
 * @param postedTo Where an email game sends its turns, or the forum and topic of a forum game; ""
 *     for other games.
 * @param previewUrl The preview picture of the installed map; "" if the map is not installed.
 */
record SaveDetails(
    String gameName,
    String mapName,
    int round,
    String step,
    String playerOnTurn,
    GameKind kind,
    String postedTo,
    List<Nation> nations,
    String previewUrl) {

  /** How the game is played: on this computer, over the network, by email or by forum. */
  enum GameKind {
    LOCAL,
    NETWORK,
    EMAIL,
    FORUM
  }

  /**
   * A nation and who plays it as the save recorded it, eg "Human", "Hard (AI)", or {@link
   * SaveDetails#NETWORK_PLAYER} for a player on another computer; "" if nobody was chosen yet.
   */
  record Nation(String name, String playedBy) {}

  // ServerGame records the players of other computers of a network game as "Human:Client"
  static final String NETWORK_PLAYER = "Client";

  /**
   * @param previewUrlOfMap The preview picture of a map by its name, "" if it has none.
   */
  static SaveDetails of(final GameData data, final UnaryOperator<String> previewUrlOfMap) {
    final GameStep step = data.getSequence().getStep();
    final List<Nation> nations =
        data.getPlayerList().getPlayers().stream()
            .filter(player -> !player.isHidden())
            .map(player -> new Nation(player.getName(), playedBy(player)))
            .toList();
    final String mapName = data.getProperties().get(Constants.MAP_NAME, "");
    final GameKind kind = kindOf(data, nations);
    final String postedTo =
        switch (kind) {
          case FORUM ->
              data.getProperties().get(IForumPoster.NAME, "")
                  + " #"
                  + data.getProperties().get(IForumPoster.TOPIC_ID, "");
          case EMAIL -> data.getProperties().get(IEmailSender.RECIPIENTS, "");
          default -> "";
        };
    return new SaveDetails(
        data.getGameName(),
        mapName,
        data.getSequence().getRound(),
        step.getDisplayName(),
        Optional.ofNullable(step.getPlayerId()).map(GamePlayer::getName).orElse(""),
        kind,
        postedTo,
        nations,
        mapName.isEmpty() ? "" : previewUrlOfMap.apply(mapName));
  }

  /** As the setup screens tell the kinds apart ({@code HeadedServerSetupModel.showScreenOf}). */
  private static GameKind kindOf(final GameData data, final List<Nation> nations) {
    if (data.getProperties().get(IForumPoster.NAME) != null) {
      return GameKind.FORUM;
    }
    if (data.getProperties().get(IEmailSender.SUBJECT) != null) {
      return GameKind.EMAIL;
    }
    return nations.stream().anyMatch(nation -> nation.playedBy().equals(NETWORK_PLAYER))
        ? GameKind.NETWORK
        : GameKind.LOCAL;
  }

  private static String playedBy(final GamePlayer player) {
    final Type type = player.getPlayerType();
    return "null".equalsIgnoreCase(type.id.strip()) ? "" : type.name.strip();
  }
}
