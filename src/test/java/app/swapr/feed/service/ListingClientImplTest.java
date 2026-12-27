package app.swapr.feed.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import app.swapr.feed.dto.CandidateListing;
import app.swapr.feed.dto.Location;
import app.swapr.feed.exception.UpstreamUnavailableException;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class ListingClientImplTest {

  private static final UUID VIEWER = UUID.randomUUID();
  private static final UUID LISTING = UUID.randomUUID();
  private static final UUID CATEGORY = UUID.randomUUID();
  private static final Location CENTRE = new Location(-53.16, -70.91);
  private static final String URL = "http://listing-service/internal/v1/listings"
      + "?latitude=-53.16&longitude=-70.91&radiusKm=7&excludeOwnerId=" + VIEWER;

  private MockRestServiceServer server;
  private ListingClient listingClient;

  @BeforeEach
  void setUp() {
    RestClient.Builder builder = RestClient.builder().baseUrl("http://listing-service");
    server = MockRestServiceServer.bindTo(builder).build();
    listingClient = new ListingClientImpl(builder.build(), "internal-token");
  }

  @Test
  void readsCandidatesAroundTheViewerWithInternalTokenAndNoUserCredentials() {
    server.expect(requestTo(URL))
        .andExpect(header("X-Internal-Token", "internal-token"))
        .andExpect(headerDoesNotExist(HttpHeaders.AUTHORIZATION))
        .andRespond(withSuccess(
            """
            {"listings":[{"id":"%s","ownerId":"%s","categoryId":"%s","valueBand":"LOW","distanceMetres":1234.5}]}
            """.formatted(LISTING, VIEWER, CATEGORY), MediaType.APPLICATION_JSON));

    assertThat(listingClient.candidates(CENTRE, 7, VIEWER))
        .containsExactly(new CandidateListing(LISTING, CATEGORY, 1234.5));
    server.verify();
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "{}",
      "null",
      "{\"listings\":[{\"categoryId\":\"00000000-0000-0000-0000-000000000001\",\"distanceMetres\":1}]}",
      "{\"listings\":[{\"id\":\"00000000-0000-0000-0000-000000000001\",\"distanceMetres\":1}]}",
      "{\"listings\":[{\"id\":\"00000000-0000-0000-0000-000000000001\","
          + "\"categoryId\":\"00000000-0000-0000-0000-000000000002\"}]}"
  })
  void unusableBodyBecomesUnavailable(String body) {
    server.expect(requestTo(URL)).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

    assertThatThrownBy(() -> listingClient.candidates(CENTRE, 7, VIEWER))
        .isInstanceOf(UpstreamUnavailableException.class);
  }

  @Test
  void errorStatusBecomesUnavailable() {
    server.expect(requestTo(URL)).andRespond(withServerError());

    assertThatThrownBy(() -> listingClient.candidates(CENTRE, 7, VIEWER))
        .isInstanceOf(UpstreamUnavailableException.class);
  }

  @Test
  void emptyBodyBecomesUnavailable() {
    server.expect(requestTo(URL)).andRespond(withNoContent());

    assertThatThrownBy(() -> listingClient.candidates(CENTRE, 7, VIEWER))
        .isInstanceOf(UpstreamUnavailableException.class);
  }
}
