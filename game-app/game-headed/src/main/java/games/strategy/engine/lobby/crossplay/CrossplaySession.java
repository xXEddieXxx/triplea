package games.strategy.engine.lobby.crossplay;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import feign.FeignException;
import feign.FeignException.Unauthorized;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Credentials;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Friend;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Game;
import games.strategy.engine.lobby.crossplay.CrossplayClient.RefreshToken;
import games.strategy.engine.lobby.crossplay.CrossplayClient.Tokens;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import lombok.Getter;

/**
 * A player signed in on the TripleA Mobile server. The access token of the sign-in is valid for
 * some minutes only; a request the server refuses for it is sent again with a fresh token. The
 * tokens are kept in memory only, so the player signs in again after a restart.
 */
final class CrossplaySession {
  private final CrossplayClient client;
  @Getter private final String username;
  private Tokens tokens;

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
    return new CrossplaySession(client, client.login(new Credentials(username, password)));
  }

  List<Game> lobby() {
    return call(client::lobby);
  }

  List<Game> games() {
    return call(client::games);
  }

  List<Friend> friends() {
    return call(client::friends);
  }

  /** One request at a time: a refresh token can be traded in only once. */
  private synchronized <T> T call(final Function<String, T> request) {
    try {
      return request.apply(tokens.accessToken());
    } catch (final Unauthorized expired) {
      // shortcut: the shared HttpClient sends a request again when the connection breaks, and a
      // second trade of the same token is refused, so a lost answer here means logging in again;
      // give HttpClient a way to switch the repeats off when players report that.
      tokens = client.refresh(new RefreshToken(tokens.refreshToken()));
      return request.apply(tokens.accessToken());
    }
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
   * What went wrong with a request, for the player: the server's own words if it sent some, eg
   * about the password.
   */
  static String describe(final Throwable error) {
    return findFeignException(error)
        .map(
            e ->
                serverMessage(e)
                    .orElseGet(
                        () ->
                            switch (e.status()) {
                              case 401 -> "Wrong username or password.";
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

  /** The server answers errors as {"error": "..."}; sign-in errors without any text. */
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
