package games.strategy.engine.lobby.crossplay;

import feign.Headers;
import feign.Param;
import feign.RequestLine;
import feign.Response;
import java.net.URI;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import lombok.Builder;
import org.triplea.http.client.HttpClient;

/**
 * The TripleA Mobile server's REST API, as its {@code Rest.kt} defines it: accounts, profiles,
 * friends, chat history and the games before they run. The records are the server's JSON. It leaves
 * out every value that has its default, so a missing text is {@code null}, a missing number 0 and a
 * missing flag false; a value whose default is something else is a {@code @Nullable} wrapper here
 * and has a method that fills the default in. A value without a default is always there: those are
 * the components that are not {@code @Nullable}.
 *
 * <p>Call the methods that take a token through {@link CrossplaySession#call}, which keeps the
 * token fresh.
 */
interface CrossplayClient {
  String AUTHORIZATION = "Authorization: Bearer {token}";

  /**
   * A request that failed is not sent again: repeating one whose answer was lost would eg create a
   * second game, or trade in a refresh token that was already traded in.
   */
  static CrossplayClient newClient(final URI server) {
    return HttpClient.newClientWithoutRetries(CrossplayClient.class, server);
  }

  // signing in

  /** What the server can do, eg send mail; needs no sign-in. */
  @RequestLine("GET /server/features")
  Features features();

  /** Creates an account and signs it in; refused with the reason, eg a taken name. */
  @RequestLine("POST /auth/register")
  Tokens register(Registration registration);

  @RequestLine("POST /auth/login")
  Tokens login(Credentials credentials);

  /** Trades the refresh token, which is used up by this, for new tokens. */
  @RequestLine("POST /auth/refresh")
  Tokens refresh(RefreshToken refreshToken);

  @RequestLine("POST /auth/logout")
  void logout(RefreshToken refreshToken);

  /** Mails a code to the account's confirmed address; answers the same whether there is one. */
  @RequestLine("POST /auth/forgot")
  void forgotPassword(Login login);

  /** Sets a new password with the mailed code and signs in. */
  @RequestLine("POST /auth/reset")
  Tokens resetPassword(PasswordReset reset);

  // the player's own account

  @RequestLine("GET /account")
  @Headers(AUTHORIZATION)
  Account account(@Param("token") String accessToken);

  @RequestLine("PUT /account/username")
  @Headers(AUTHORIZATION)
  void rename(@Param("token") String accessToken, Username newName);

  @RequestLine("PUT /account/profile")
  @Headers(AUTHORIZATION)
  Profile updateProfile(@Param("token") String accessToken, ProfileUpdate update);

  /** Answers with new tokens; every older token of the account stops working. */
  @RequestLine("POST /account/password")
  @Headers(AUTHORIZATION)
  Tokens changePassword(@Param("token") String accessToken, PasswordChange change);

  /** Mails a code to the address; it is the account's once {@link #confirmEmail} got the code. */
  @RequestLine("POST /account/email")
  @Headers(AUTHORIZATION)
  void requestEmail(@Param("token") String accessToken, NewEmail email);

  @RequestLine("POST /account/email/confirm")
  @Headers(AUTHORIZATION)
  void confirmEmail(@Param("token") String accessToken, Code code);

  @RequestLine("PUT /account/notifications")
  @Headers(AUTHORIZATION)
  void setNotifications(@Param("token") String accessToken, Notifications notifications);

  @RequestLine("DELETE /account")
  @Headers(AUTHORIZATION)
  void deleteAccount(@Param("token") String accessToken, Password password);

  // players

  @RequestLine("GET /users/{username}/profile")
  @Headers(AUTHORIZATION)
  Profile profile(@Param("token") String accessToken, @Param("username") String username);

  @RequestLine("GET /leaderboard")
  @Headers(AUTHORIZATION)
  Leaderboard leaderboard(@Param("token") String accessToken);

  /** The players seen in the last hour. */
  @RequestLine("GET /players/active")
  @Headers(AUTHORIZATION)
  ActivePlayers activePlayers(@Param("token") String accessToken);

  /**
   * @param names Usernames, separated by commas.
   * @return The profile icon id of each of them the server knows, by username.
   */
  @RequestLine("GET /players/icons?names={names}")
  @Headers(AUTHORIZATION)
  Map<String, String> icons(@Param("token") String accessToken, @Param("names") String names);

  // friends

  @RequestLine("GET /friends")
  @Headers(AUTHORIZATION)
  List<Friend> friends(@Param("token") String accessToken);

  @RequestLine("POST /friends/requests")
  @Headers(AUTHORIZATION)
  void requestFriend(@Param("token") String accessToken, Username friend);

  @RequestLine("POST /friends/{username}/accept")
  @Headers(AUTHORIZATION)
  void acceptFriend(@Param("token") String accessToken, @Param("username") String username);

  /** Ends a friendship, declines a request or takes the player's own request back. */
  @RequestLine("DELETE /friends/{username}")
  @Headers(AUTHORIZATION)
  void removeFriend(@Param("token") String accessToken, @Param("username") String username);

  /** The usernames the player blocked. */
  @RequestLine("GET /blocks")
  @Headers(AUTHORIZATION)
  List<String> blocks(@Param("token") String accessToken);

  @RequestLine("POST /blocks")
  @Headers(AUTHORIZATION)
  void block(@Param("token") String accessToken, Username blocked);

  @RequestLine("DELETE /blocks/{username}")
  @Headers(AUTHORIZATION)
  void unblock(@Param("token") String accessToken, @Param("username") String username);

  @RequestLine("POST /reports")
  @Headers(AUTHORIZATION)
  void report(@Param("token") String accessToken, Report report);

  // chat; new messages come over the socket, see CrossplaySocket

  /**
   * The latest messages of a channel, newest first.
   *
   * @param channel {@code lobby}, {@code game:<game id>} or the private {@link Friend#channel}.
   */
  @RequestLine("GET /chat/{channel}")
  @Headers(AUTHORIZATION)
  List<ChatMessage> chat(@Param("token") String accessToken, @Param("channel") String channel);

  @RequestLine("POST /chat/{channel}/read")
  @Headers(AUTHORIZATION)
  void markRead(
      @Param("token") String accessToken, @Param("channel") String channel, ChatRead read);

  // games

  /** The games of the maps the server has, to create a game from. */
  @RequestLine("GET /maps")
  @Headers(AUTHORIZATION)
  List<MapGame> maps(@Param("token") String accessToken);

  @RequestLine("POST /games")
  @Headers(AUTHORIZATION)
  Game createGame(@Param("token") String accessToken, NewGame game);

  /** The games the player may see and join or watch: open, full and running ones. */
  @RequestLine("GET /lobby")
  @Headers(AUTHORIZATION)
  List<Game> lobby(@Param("token") String accessToken);

  /** The games the player has a seat in or created. */
  @RequestLine("GET /games")
  @Headers(AUTHORIZATION)
  List<Game> games(@Param("token") String accessToken);

  /** The game of an invite code, with its open seats, before joining it. */
  @RequestLine("GET /games/by-code/{code}")
  @Headers(AUTHORIZATION)
  Game gameByCode(@Param("token") String accessToken, @Param("code") String code);

  /** Takes an open seat of a game that has not started. */
  @RequestLine("POST /games/{id}/join")
  @Headers(AUTHORIZATION)
  Game join(@Param("token") String accessToken, @Param("id") String id, Join join);

  /** With the right password the player may join and watch the game from now on. */
  @RequestLine("POST /games/{id}/unlock")
  @Headers(AUTHORIZATION)
  void unlock(@Param("token") String accessToken, @Param("id") String id, Password password);

  @RequestLine("POST /games/{id}/leave")
  @Headers(AUTHORIZATION)
  void leave(@Param("token") String accessToken, @Param("id") String id, Leave leave);

  /** Sets Ready on all seats of the player; the game starts once every person is ready. */
  @RequestLine("POST /games/{id}/ready")
  @Headers(AUTHORIZATION)
  Game ready(@Param("token") String accessToken, @Param("id") String id, Ready ready);

  /** The creator alone, and only before the game starts. */
  @RequestLine("DELETE /games/{id}")
  @Headers(AUTHORIZATION)
  void deleteGame(@Param("token") String accessToken, @Param("id") String id);

  /** The creator says who plays a nation of a game that has not started. */
  @RequestLine("PUT /games/{id}/seats/{nation}")
  @Headers(AUTHORIZATION)
  Game putSeat(
      @Param("token") String accessToken,
      @Param("id") String id,
      @Param("nation") String nation,
      SeatUpdate seat);

  /**
   * The latest save of a game the player has a seat in, as TripleA writes saves (gzip): the bytes
   * of the answer, which Feign does not decode. Its status is the caller's to check.
   */
  @RequestLine("GET /games/{id}/save")
  @Headers(AUTHORIZATION)
  Response save(@Param("token") String accessToken, @Param("id") String id);

  /** Gives up a running game; the AI keeps the player's seats. Answers the game as it is then. */
  @RequestLine("POST /games/{id}/resign")
  @Headers(AUTHORIZATION)
  Game resign(@Param("token") String accessToken, @Param("id") String id);

  /** Offers the other players to end a running game, as a draw or cancelled. */
  @RequestLine("POST /games/{id}/end-offer")
  @Headers(AUTHORIZATION)
  Game offerEnd(@Param("token") String accessToken, @Param("id") String id, Draw offer);

  @RequestLine("POST /games/{id}/end-offer/answer")
  @Headers(AUTHORIZATION)
  Game answerEndOffer(@Param("token") String accessToken, @Param("id") String id, Accept answer);

  // what the client sends

  /**
   * @param ageConfirmed The player is 16 or older; the server refuses an account without it.
   * @param email Optional; the server mails a confirmation code to it.
   */
  record Registration(
      String username, String password, boolean ageConfirmed, @Nullable String email) {}

  record Credentials(String username, String password) {}

  record RefreshToken(String refreshToken) {}

  /**
   * @param login A username or a confirmed e-mail address.
   */
  record Login(String login) {}

  record PasswordReset(String login, String code, String newPassword) {}

  record Username(String username) {}

  /** A value left out stays as it is. */
  record ProfileUpdate(@Nullable String icon, @Nullable String status) {}

  record PasswordChange(String oldPassword, String newPassword) {}

  record NewEmail(String email, String password) {}

  record Code(String code) {}

  record Notifications(boolean notifyByEmail) {}

  record Password(String password) {}

  record ChatRead(long lastReadId) {}

  /**
   * @param reason Optional text, up to 1000 characters.
   * @param chatMessageId The message a report is about.
   * @param category harassment, spam, name, cheating or other.
   * @param target message, name, status, game_name or game.
   */
  @Builder
  record Report(
      String username,
      String reason,
      @Nullable Long chatMessageId,
      String category,
      String target,
      @Nullable String gameId) {}

  /**
   * A game to create.
   *
   * @param seats HUMAN seats with a username are invitations, OPEN seats wait for someone to join.
   * @param visibility public, friends, link or password.
   * @param timeControl The intended pace; none for no preference.
   * @param abandonAfterDays 30 resigns a player who did not answer for that long; 0 never.
   * @param options The game options that differ from the game's defaults, name to value.
   * @param password Of a password game, 4 to 64 characters.
   * @param title The name of the game in the lobby, 3 to 40 characters; none shows the game's.
   */
  @Builder
  record NewGame(
      String mapName,
      String gameName,
      List<Seat> seats,
      String visibility,
      @Nullable Pace timeControl,
      boolean allowSpectators,
      boolean rated,
      int abandonAfterDays,
      Map<String, String> options,
      boolean autoCasualties,
      boolean editAutoAccept,
      @Nullable String password,
      @Nullable String title) {}

  record Join(String nation, @Nullable String inviteCode) {}

  record Leave(String nation) {}

  record Ready(boolean ready) {}

  /**
   * @param kind As {@link Seat#kind}.
   * @param username The player of a HUMAN seat.
   */
  record SeatUpdate(String kind, @Nullable String username) {}

  /**
   * @param draw Finished without a winner; else cancelled, without a result.
   */
  record Draw(boolean draw) {}

  record Accept(boolean accept) {}

  // what the server answers

  /**
   * @param email Whether the server sends mail: without it there is no e-mail address, no
   *     confirmation and no password reset.
   */
  record Features(boolean email) {}

  /**
   * The access token is valid for minutes, the refresh token for weeks.
   *
   * @param mustRename The moderators ordered a new name: {@link #rename} before anything else.
   * @param mutedUntil Until when the player may not chat, in milliseconds since 1970.
   */
  record Tokens(
      String accessToken,
      String refreshToken,
      String username,
      boolean mustRename,
      @Nullable Long mutedUntil) {}

  /**
   * @param email The confirmed address.
   * @param notifyByEmail Open battle decisions are mailed.
   */
  record Account(String username, @Nullable String email, boolean notifyByEmail) {}

  /**
   * A player as the others see them.
   *
   * @param icon A profile icon id, see {@link CrossplayIcons}.
   * @param status The player's own words, up to 60 characters.
   * @param stats Of games against other players.
   * @param recentGames Up to 10 ended games, newest first.
   * @param aiStats Of games where all people played together against the AI.
   * @param rating The Elo rating, see {@link #ratingOrStart}.
   * @param ratedGames Finished rated games; the rating is provisional below 20.
   * @param achievements The badges earned, oldest first.
   * @param winsByNation Wins with each nation, which unlock the nation's unit icons.
   * @param maps One entry for every scenario the player finished a game on.
   */
  @Builder
  record Profile(
      String username,
      String icon,
      String status,
      Stats stats,
      @Nullable List<RecentGame> recentGames,
      @Nullable Stats aiStats,
      @Nullable Integer rating,
      int ratedGames,
      @Nullable List<Achievement> achievements,
      @Nullable Map<String, Integer> winsByNation,
      @Nullable List<MapProgress> maps) {
    /** Every player starts at 1200. */
    int ratingOrStart() {
      return rating == null ? 1200 : rating;
    }
  }

  /**
   * Counted over the games that ended after they started: played = won + lost + resigned +
   * abandoned + draws.
   *
   * @param winRate won / (won + lost + resigned), 0 to 1.
   */
  @Builder
  record Stats(
      int played,
      int won,
      int lost,
      int resigned,
      int abandoned,
      double winRate,
      @Nullable String mostPlayedMap,
      @Nullable String mostPlayedNation,
      int draws) {}

  /**
   * An ended game of a profile.
   *
   * @param nations The ones the player played.
   * @param result won, lost, resigned, abandoned or draw.
   * @param endedAt In milliseconds since 1970.
   * @param replay Whether the server still keeps its last save.
   * @param ratingChange By this game; none for an unrated one.
   */
  record RecentGame(
      String id,
      String mapName,
      String gameName,
      List<String> nations,
      String result,
      long endedAt,
      boolean replay,
      boolean vsAi,
      @Nullable Integer ratingChange) {}

  /**
   * @param unlockedAt In milliseconds since 1970.
   */
  record Achievement(String id, long unlockedAt) {}

  record MapProgress(String key, int wins, List<String> wonWith) {}

  /** The highest ratings of players with at least 5 rated games, highest first. */
  record Leaderboard(List<LeaderboardEntry> entries) {}

  record LeaderboardEntry(String username, String icon, int rating, int ratedGames) {}

  /**
   * @param total All active players; {@code players} are the first 50, those online first.
   */
  record ActivePlayers(int total, List<ActivePlayer> players) {}

  record ActivePlayer(String username, @Nullable String icon, boolean online) {}

  /**
   * @param status accepted, incoming (they asked) or outgoing (the player asked).
   * @param unread Private messages from them the player has not read.
   * @param activity What an online friend plays, eg "playing Big World · round 3".
   * @param lastSeen When the friend's last connection closed, in milliseconds since 1970.
   * @param channel The private chat with an accepted friend.
   * @param icon Their profile icon id.
   */
  @Builder
  record Friend(
      String username,
      String status,
      boolean online,
      int unread,
      @Nullable String activity,
      @Nullable Long lastSeen,
      @Nullable String channel,
      @Nullable String icon) {}

  /**
   * A chat message; also what the socket sends for a new one.
   *
   * @param username "deleted user" for a deleted account.
   * @param sentAt In milliseconds since 1970.
   */
  record ChatMessage(long id, String channel, String username, String text, long sentAt) {}

  /**
   * A game of a map on the server.
   *
   * @param nations In the game's player order.
   */
  record MapGame(String mapName, String gameName, List<String> nations) {}

  /**
   * A game of the server.
   *
   * @param status lobby (players gather), running, finished or aborted.
   * @param version The number of the latest save.
   * @param winners The winning nations of a finished game.
   * @param visibility public, friends, password or, if missing, link (only with the invite code).
   * @param inviteCode Of a link game, and only for the players who hold a seat.
   * @param creator Only they may change or delete a game that has not started.
   * @param timeControl The pace the creator intends; none for no preference.
   * @param mapReady See {@link #isMapReady}.
   * @param error Why an aborted game was aborted.
   * @param allowSpectators See {@link #allowsSpectators}.
   * @param turn Who is to move in a running game.
   * @param vsAi Every person started on one team, against the AI.
   * @param title The creator's name for the game; none: the game is called by {@code gameName}.
   * @param endOffer The open offer to end a running game by agreement.
   * @param options The game options that differ from the game's defaults.
   * @param turnSince When the current turn started, in milliseconds since 1970.
   */
  @Builder(toBuilder = true)
  record Game(
      String id,
      String mapName,
      String gameName,
      String status,
      List<Seat> seats,
      long version,
      int round,
      @Nullable List<String> winners,
      @Nullable String visibility,
      @Nullable String inviteCode,
      @Nullable String creator,
      @Nullable Pace timeControl,
      @Nullable Boolean mapReady,
      @Nullable String error,
      @Nullable Boolean allowSpectators,
      @Nullable Turn turn,
      boolean vsAi,
      boolean rated,
      @Nullable String title,
      @Nullable EndOffer endOffer,
      @Nullable Map<String, String> options,
      @Nullable Long turnSince) {
    /** False while the server downloads the game's map; Ready is refused until then. */
    boolean isMapReady() {
      return mapReady == null || mapReady;
    }

    /** Whether players who can see the game may watch it while it runs. */
    boolean allowsSpectators() {
      return allowSpectators == null || allowSpectators;
    }
  }

  /**
   * A nation of a game and who plays it.
   *
   * @param kind HUMAN, OPEN (nobody holds it yet), EASY_AI, FAST_AI, HARD_AI or DOES_NOTHING.
   * @param username The player of a HUMAN seat.
   * @param invited The creator gave the seat to the player, who has not pressed Ready since.
   */
  @Builder
  record Seat(
      String nation,
      String kind,
      @Nullable String username,
      boolean ready,
      boolean resigned,
      @Nullable String team,
      boolean invited) {}

  /**
   * @param type live, hours or daily; older games also blitz, rapid or correspondence.
   */
  record Pace(String type) {}

  record Turn(String nation, @Nullable String username, boolean ai) {}

  /**
   * @param by Who made the offer.
   * @param accepted Who said yes so far.
   * @param expiresAt In milliseconds since 1970.
   */
  record EndOffer(boolean draw, String by, @Nullable List<String> accepted, long expiresAt) {}
}
