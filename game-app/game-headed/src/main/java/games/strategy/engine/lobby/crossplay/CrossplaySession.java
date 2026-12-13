package games.strategy.engine.lobby.crossplay;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import feign.FeignException;
import feign.FeignException.Unauthorized;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Credentials;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Friend;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Game;
import games.strategy.engine.lobby.crossplay.CrossplayClient.PasswordChange;
import games.strategy.engine.lobby.crossplay.CrossplayClient.RefreshToken;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Tokens;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import lombok.Getter;

/**
 * A player signed in on the TripleA Mobile server. The access token of the sign-in is valid for
 * some minutes only; a request the server refuses for it is sent again with a fresh token. The
 * refresh token goes to a keeper ({@link #keepSignedIn}), eg the client settings, so that the
 * player need not log in again.
 */
final class CrossplaySession {
  /** For the player whose sign-in the server no longer knows, see {@link #isSignedOut}. */
  static final String SIGNED_OUT = "You were signed out. Log in again.";

  /** For the player whose log-in the server refuses. */
  static final String WRONG_LOGIN = "Wrong username or password, or the account is banned.";

  private final CrossplayClient client;
  @Getter private volatile String username;
  private volatile Tokens tokens;
  private volatile Consumer<String> keeper = refreshToken -> {};

  private CrossplaySession(final CrossplayClient client, final Tokens tokens) {
    this.client = client;
    this.tokens = tokens;
    username = tokens.username();
  }

  /**
   * Signs in.
   *
   * @throws FeignException If the server refuses, eg a wrong password, or cannot be reached.
   */
  static CrossplaySession login(
      final CrossplayClient client, final String username, final String password) {
    return newSession(client, client.login(new Credentials(username, password)));
  }

  /** The sign-in of tokens the server just issued, eg for a new account. */
  static CrossplaySession newSession(final CrossplayClient client, final Tokens tokens) {
    return new CrossplaySession(client, tokens);
  }

  /**
   * Signs in again with the refresh token of an earlier sign-in, eg one kept on this computer.
   *
   * @throws FeignException If the server no longer knows the sign-in (401), or cannot be reached.
   */
  static CrossplaySession resume(final CrossplayClient client, final String refreshToken) {
    return newSession(client, client.refresh(new RefreshToken(refreshToken)));
  }

  /**
   * Hands every refresh token of the sign-in to the keeper, the current one at once: the server
   * issues a new one with every trade, and only the newest one is any good.
   */
  void keepSignedIn(final Consumer<String> newKeeper) {
    keeper = newKeeper;
    newKeeper.accept(tokens.refreshToken());
  }

  /** The sign-in ends: a trade still under way must not keep a token again. */
  void stopKeeping() {
    keeper = refreshToken -> {};
  }

  List<Game> lobby() {
    return call(CrossplayClient::lobby);
  }

  List<Game> games() {
    return call(CrossplayClient::games);
  }

  List<Friend> friends() {
    return call(CrossplayClient::friends);
  }

  /**
   * Sends a request that needs the sign-in, eg {@code session.call((api, token) ->
   * api.profile(token, "bob"))}; blocks, so not for the event thread.
   *
   * @throws FeignException If the server refuses or cannot be reached; see {@link #describe}.
   */
  <T> T call(final BiFunction<CrossplayClient, String, T> request) {
    final Tokens used = tokens;
    try {
      return request.apply(client, used.accessToken());
    } catch (final Unauthorized expired) {
      return request.apply(client, tokensAfter(used).accessToken());
    }
  }

  /** As {@link #call}, for a request without an answer. */
  void run(final BiConsumer<CrossplayClient, String> request) {
    call(
        (api, token) -> {
          request.accept(api, token);
          return true;
        });
  }

  /** One trade at a time: a refresh token can be traded in only once. */
  private synchronized Tokens tokensAfter(final Tokens expired) {
    // identity: another request may have traded the same tokens in meanwhile
    if (tokens == expired) {
      signedInAgain(client.refresh(new RefreshToken(expired.refreshToken())));
    }
    return tokens;
  }

  /**
   * Sets a new password, which ends every other sign-in of the player. No other request trades
   * tokens in meanwhile: it would trade the ones the server just revoked and sign the player out.
   *
   * @throws FeignException If the server refuses, eg a wrong current password.
   */
  synchronized void changePassword(final String oldPassword, final String newPassword) {
    signedInAgain(
        call(
            (api, token) ->
                api.changePassword(token, new PasswordChange(oldPassword, newPassword))));
  }

  /** The tokens the server issued in place of the current ones. */
  private synchronized void signedInAgain(final Tokens issued) {
    tokens = issued;
    username = issued.username();
    keeper.accept(issued.refreshToken());
  }

  /** The server knows the player by a new name from now on. */
  void renamed(final String newName) {
    username = newName;
  }

  /** The token to open the socket with; fresh after any request that went through. */
  String accessToken() {
    return tokens.accessToken();
  }

  /** The moderators ordered a new name: nothing else is allowed before {@code rename}. */
  boolean mustRename() {
    return tokens.mustRename();
  }

  /** Until when the player may not chat, in milliseconds since 1970. */
  Optional<Long> mutedUntil() {
    return Optional.ofNullable(tokens.mutedUntil());
  }

  /** Ends the sign-in on the server, so that its tokens are of no use any more. */
  synchronized void logout() {
    client.logout(new RefreshToken(tokens.refreshToken()));
  }

  /** Whether the server no longer knows the sign-in, eg it ended it; the player signs in again. */
  static boolean isSignedOut(final Throwable error) {
    return findFeignException(error).filter(e -> e.status() == 401).isPresent();
  }

  /**
   * What went wrong with a request of a signed-in player, for the player: the server's own words if
   * it sent some, eg about a seat that is taken. Its words about a sign-in that ended ("Invalid
   * refresh token") are not for players.
   */
  static String describe(final Throwable error) {
    return isSignedOut(error) ? SIGNED_OUT : describeLogin(error);
  }

  /**
   * As {@link #describe}, for a request without a sign-in, eg the log-in: there the server's "not
   * signed in" is a wrong password or a ban.
   */
  static String describeLogin(final Throwable error) {
    // shortcut: the server says which of the two, but the JDK's connection drops the body of a 401
    // to a request it streams, as Feign has it do; a client that buffers requests would read it
    // (feign.Client.Default with disableRequestBuffering false), but then the JDK may send a POST
    // twice. Change it when banned players ask why their password is wrong.
    return findFeignException(error)
        .map(
            e ->
                serverMessage(e)
                    .orElseGet(
                        () ->
                            switch (e.status()) {
                              case 401 -> WRONG_LOGIN;
                              case 429 -> "Too many tries. Wait a minute and try again.";
                              default ->
                                  e.status() > 0
                                      ? "The server answered with an error (" + e.status() + ")."
                                      : "The server cannot be reached.";
                            }))
        .orElse("The server cannot be reached.");
  }

  private static Optional<FeignException> findFeignException(final Throwable error) {
    for (Throwable cause = error; cause != null; cause = cause.getCause()) {
      if (cause instanceof FeignException feignException) {
        return Optional.of(feignException);
      }
    }
    return Optional.empty();
  }

  /** The server answers errors as {"error": "..."}; a missing or expired token without any text. */
  private static Optional<String> serverMessage(final FeignException exception) {
    try {
      return Optional.ofNullable(new Gson().fromJson(exception.contentUTF8(), ServerError.class))
          .map(ServerError::error)
          .filter(message -> !message.isBlank());
    } catch (final JsonSyntaxException notJson) {
      return Optional.empty();
    }
  }

  private record ServerError(String error) {}
}
