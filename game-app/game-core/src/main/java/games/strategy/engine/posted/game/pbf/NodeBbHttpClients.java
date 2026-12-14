package games.strategy.engine.posted.game.pbf;

import games.strategy.engine.posted.game.pbf.NodeBbForum.BotProtection;
import java.util.ArrayList;
import java.util.List;
import org.apache.http.Header;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.message.BasicHeader;
import org.triplea.config.product.ProductVersionReader;

/**
 * Builds {@link CloseableHttpClient} instances configured for talking to NodeBB forum APIs.
 *
 * <p>Each client carries a {@code User-Agent: triplea/<version>} default header identifying TripleA
 * so legitimate forum traffic can be distinguished from anonymous bot traffic by the forum's WAF
 * (e.g. for whitelisting via a Cloudflare rule). A forum whose Cloudflare rule asks for the cookie
 * of its proof-of-life plugin gets it with every request ({@link Builder#botProtection}). No client
 * follows a redirect, so a session or token never leaves the forum.
 *
 * <p>Usage:
 *
 * <pre>
 *   try (CloseableHttpClient client = NodeBbHttpClients.builder().build()) { ... }
 *   try (CloseableHttpClient client =
 *       NodeBbHttpClients.builder().bearerToken(token).build()) { ... }
 * </pre>
 */
final class NodeBbHttpClients {
  private static final String PROOF_OF_LIFE_COOKIE = "nbb_human=1";

  private static final int CONNECT_TIMEOUT_MILLIS = 10_000;

  /** Long enough for a save game going up to the forum, which answers once it has it all. */
  private static final int READ_TIMEOUT_MILLIS = 60_000;

  private NodeBbHttpClients() {}

  static Builder builder() {
    return new Builder();
  }

  /** A builder for requests to the forum at the address, with the cookies that forum asks for. */
  static Builder builderFor(final String forumUrl) {
    return builder().botProtection(botProtectionAt(forumUrl));
  }

  /** The bot protection of the known forum at the address; none for another address. */
  static BotProtection botProtectionAt(final String forumUrl) {
    return NodeBbForum.ofUrl(forumUrl).map(NodeBbForum::botProtection).orElse(BotProtection.NONE);
  }

  static final class Builder {
    private String bearerToken;
    private String sessionCookie;
    private BotProtection botProtection = BotProtection.NONE;

    private Builder() {}

    /** Sends what the forum's bot protection asks for, see {@link BotProtection}. */
    Builder botProtection(final BotProtection botProtection) {
      this.botProtection = botProtection;
      return this;
    }

    Builder bearerToken(final String bearerToken) {
      this.bearerToken = bearerToken;
      return this;
    }

    /** The player's browser session, the value of NodeBB's "express.sid" cookie. */
    Builder sessionCookie(final String sessionCookie) {
      this.sessionCookie = sessionCookie;
      return this;
    }

    CloseableHttpClient build() {
      final List<Header> headers = new ArrayList<>();
      headers.add(
          new BasicHeader("User-Agent", "triplea/" + ProductVersionReader.getCurrentVersion()));
      if (bearerToken != null) {
        headers.add(new BasicHeader("Authorization", "Bearer " + bearerToken));
      }
      final List<String> cookies = new ArrayList<>();
      if (sessionCookie != null) {
        cookies.add("express.sid=" + sessionCookie);
      }
      if (botProtection == BotProtection.PROOF_OF_LIFE_COOKIE) {
        cookies.add(PROOF_OF_LIFE_COOKIE);
      }
      if (!cookies.isEmpty()) {
        headers.add(new BasicHeader("Cookie", String.join("; ", cookies)));
      }
      return HttpClients.custom()
          .setDefaultHeaders(headers)
          // a forum that takes the connection and never answers must not hold a turn forever;
          // a request with a config of its own keeps it
          .setDefaultRequestConfig(
              RequestConfig.custom()
                  .setConnectTimeout(CONNECT_TIMEOUT_MILLIS)
                  .setConnectionRequestTimeout(CONNECT_TIMEOUT_MILLIS)
                  .setSocketTimeout(READ_TIMEOUT_MILLIS)
                  .build())
          .disableCookieManagement()
          // the session, token and cookies go to the forum alone, never to where it redirects
          .disableRedirectHandling()
          .build();
    }
  }
}
