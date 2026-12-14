package games.strategy.engine.posted.game.pbf;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.matching;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

import com.github.tomakehurst.wiremock.WireMockServer;
import games.strategy.triplea.UrlConstants;
import games.strategy.triplea.settings.AbstractClientSettingTestCase;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.impl.client.CloseableHttpClient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class NodeBbHttpClientsTest extends AbstractClientSettingTestCase {

  @Test
  void builder_default_attachesUserAgentNoAuthorization() throws Exception {
    final WireMockServer server = new WireMockServer(0);
    try {
      server.start();
      server.stubFor(get(urlEqualTo("/")).willReturn(aResponse().withStatus(200)));

      try (CloseableHttpClient client = NodeBbHttpClients.builder().build()) {
        client.execute(new HttpGet("http://localhost:" + server.port() + "/")).close();
      }

      server.verify(
          getRequestedFor(urlEqualTo("/"))
              .withHeader("User-Agent", matching("triplea/.*"))
              .withHeader("Authorization", absent()));
    } finally {
      server.stop();
    }
  }

  @Test
  void builder_withBearerToken_attachesUserAgentAndAuthorization() throws Exception {
    final WireMockServer server = new WireMockServer(0);
    try {
      server.start();
      server.stubFor(get(urlEqualTo("/")).willReturn(aResponse().withStatus(200)));

      try (CloseableHttpClient client =
          NodeBbHttpClients.builder().bearerToken("test-token").build()) {
        client.execute(new HttpGet("http://localhost:" + server.port() + "/")).close();
      }

      server.verify(
          getRequestedFor(urlEqualTo("/"))
              .withHeader("User-Agent", matching("triplea/.*"))
              .withHeader("Authorization", equalTo("Bearer test-token")));
    } finally {
      server.stop();
    }
  }

  @DisplayName(
      "For axisandallies.org the login token's requests carry the proof-of-life cookie and"
          + " follow no redirect")
  @Test
  void axisAndAlliesGetsProofOfLifeAndNoRedirect() throws Exception {
    final WireMockServer server = new WireMockServer(0);
    try {
      server.start();
      server.stubFor(
          get(urlEqualTo("/"))
              .willReturn(aResponse().withStatus(302).withHeader("Location", "/elsewhere")));

      final int status;
      try (CloseableHttpClient client =
              NodeBbHttpClients.builderFor(UrlConstants.AXIS_AND_ALLIES_FORUM)
                  .bearerToken("test-token")
                  .build();
          CloseableHttpResponse response =
              client.execute(new HttpGet("http://localhost:" + server.port() + "/"))) {
        status = response.getStatusLine().getStatusCode();
      }

      assertThat(status).as("the redirect is the answer, the token stays here").isEqualTo(302);
      server.verify(getRequestedFor(urlEqualTo("/")).withHeader("Cookie", equalTo("nbb_human=1")));
      server.verify(0, getRequestedFor(urlEqualTo("/elsewhere")));
    } finally {
      server.stop();
    }
  }

  @DisplayName("The TripleA forum gets no proof-of-life cookie: its bot protection asks for none")
  @Test
  void tripleaForumGetsNoProofOfLife() throws Exception {
    final WireMockServer server = new WireMockServer(0);
    try {
      server.start();
      server.stubFor(get(urlEqualTo("/")).willReturn(aResponse().withStatus(200)));

      try (CloseableHttpClient client =
          NodeBbHttpClients.builderFor(UrlConstants.TRIPLEA_FORUM).build()) {
        client.execute(new HttpGet("http://localhost:" + server.port() + "/")).close();
      }

      server.verify(getRequestedFor(urlEqualTo("/")).withHeader("Cookie", absent()));
    } finally {
      server.stop();
    }
  }
}
