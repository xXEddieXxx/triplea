package games.strategy.engine.lobby.crossplay;

import feign.Headers;
import feign.Param;
import feign.RequestLine;
import java.net.URI;
import java.util.List;
import javax.annotation.Nullable;
import org.triplea.http.client.HttpClient;

/**
 * The part of the TripleA Mobile server's REST API the desktop client uses: signing in and the
 * lists of the lobby, the player's games and friends. The records are the server's JSON; it leaves
 * out every value that has its default, so a missing text is {@code null}, a missing number 0 and a
 * missing flag false. A value without a default is always there (the server's {@code Rest.kt}):
 * those are the components that are not {@code @Nullable}.
 */
interface CrossplayClient {
  String AUTHORIZATION = "Authorization: Bearer {token}";

  static CrossplayClient newClient(final URI server) {
    return HttpClient.newClient(CrossplayClient.class, server);
  }

  @RequestLine("POST /auth/login")
  Tokens login(Credentials credentials);

  /** Trades the refresh token, which is used up by this, for new tokens. */
  @RequestLine("POST /auth/refresh")
  Tokens refresh(RefreshToken refreshToken);

  @RequestLine("POST /auth/logout")
  void logout(RefreshToken refreshToken);

  /** The games the player may see and join or watch: open, full and running ones. */
  @RequestLine("GET /lobby")
  @Headers(AUTHORIZATION)
  List<Game> lobby(@Param("token") String accessToken);

  /** The games the player has a seat in or created. */
  @RequestLine("GET /games")
  @Headers(AUTHORIZATION)
  List<Game> games(@Param("token") String accessToken);

  @RequestLine("GET /friends")
  @Headers(AUTHORIZATION)
  List<Friend> friends(@Param("token") String accessToken);

  record Credentials(String username, String password) {}

  record RefreshToken(String refreshToken) {}

  /** The access token is valid for minutes, the refresh token for weeks. */
  record Tokens(String accessToken, String refreshToken, String username) {}

  /**
   * A game of the server.
   *
   * @param status lobby (players gather), running, finished or aborted.
   * @param visibility public, friends, password or, if missing, link (only with the invite code).
   * @param timeControl The pace the creator intends; none for no preference.
   * @param turn Who is to move in a running game.
   * @param title The creator's name for the game; none: the game is called by {@code gameName}.
   */
  record Game(
      String id,
      String mapName,
      String gameName,
      String status,
      List<Seat> seats,
      int round,
      @Nullable String visibility,
      @Nullable String creator,
      @Nullable Pace timeControl,
      @Nullable Turn turn,
      boolean rated,
      @Nullable String title,
      @Nullable List<String> winners) {}

  /**
   * A nation of a game and who plays it.
   *
   * @param kind HUMAN, OPEN (nobody holds it yet), EASY_AI, FAST_AI, HARD_AI or DOES_NOTHING.
   * @param username The player of a HUMAN seat.
   * @param invited The creator gave the seat to the player, who has not pressed Ready since.
   */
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
   * @param status accepted, incoming (they asked) or outgoing (the player asked).
   * @param activity What an online friend plays, eg "playing Big World · round 3".
   * @param lastSeen When the friend's last connection closed, in milliseconds since 1970.
   */
  record Friend(
      String username,
      String status,
      boolean online,
      int unread,
      @Nullable String activity,
      @Nullable Long lastSeen) {}
}
