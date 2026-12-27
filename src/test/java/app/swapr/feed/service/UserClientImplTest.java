package app.swapr.feed.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import app.swapr.feed.dto.Location;
import app.swapr.feed.dto.RankingProfile;
import app.swapr.feed.dto.WeightedInterest;
import app.swapr.feed.exception.UpstreamUnavailableException;
import java.net.SocketTimeoutException;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class UserClientImplTest {

  private static final UUID USER = UUID.randomUUID();
  private static final UUID CATEGORY = UUID.randomUUID();
  private static final String PROFILE_URL = "http://user-service/internal/v1/users?ids=" + USER;
  private static final String DISMISSALS_URL = "http://user-service/internal/v1/users/" + USER + "/dismissals";

  private MockRestServiceServer server;
  private UserClient userClient;

  @BeforeEach
  void setUp() {
    RestClient.Builder builder = RestClient.builder().baseUrl("http://user-service");
    server = MockRestServiceServer.bindTo(builder).build();
    userClient = new UserClientImpl(builder.build(), "internal-token");
  }

  @Test
  void readsProfileWithInternalTokenAndNoUserCredentials() {
    server.expect(requestTo(PROFILE_URL))
        .andExpect(header("X-Internal-Token", "internal-token"))
        .andExpect(headerDoesNotExist(HttpHeaders.AUTHORIZATION))
        .andRespond(withSuccess(
            """
            {"users":[{"id":"%s","location":{"latitude":-53.16,"longitude":-70.91},"radiusKm":7,
              "interests":[{"categoryId":"%s","weight":0.5}],"extra":true}]}
            """.formatted(USER, CATEGORY), MediaType.APPLICATION_JSON));

    assertThat(userClient.profile(USER)).contains(new RankingProfile(USER, new Location(-53.16, -70.91), 7,
        List.of(new WeightedInterest(CATEGORY, 0.5))));
    server.verify();
  }

  @Test
  void readsProfileWithoutLocation() {
    server.expect(requestTo(PROFILE_URL)).andRespond(withSuccess(
        "{\"users\":[{\"id\":\"%s\",\"location\":null,\"radiusKm\":25,\"interests\":[]}]}".formatted(USER),
        MediaType.APPLICATION_JSON));

    assertThat(userClient.profile(USER)).contains(new RankingProfile(USER, null, 25, List.of()));
  }

  @Test
  void givesNoProfileWhenUserServiceHasNone() {
    server.expect(requestTo(PROFILE_URL))
        .andRespond(withSuccess("{\"users\":[]}", MediaType.APPLICATION_JSON));

    assertThat(userClient.profile(USER)).isEmpty();
  }

  @Test
  void readsDismissedListingIdsWithInternalTokenAndNoUserCredentials() {
    server.expect(requestTo(DISMISSALS_URL))
        .andExpect(header("X-Internal-Token", "internal-token"))
        .andExpect(headerDoesNotExist(HttpHeaders.AUTHORIZATION))
        .andRespond(withSuccess("{\"listingIds\":[\"%s\"]}".formatted(CATEGORY), MediaType.APPLICATION_JSON));

    assertThat(userClient.dismissedListingIds(USER)).containsExactly(CATEGORY);
    server.verify();
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "{}",
      "null",
      "not json",
      "{\"users\":[null]}",
      "{\"users\":[{\"radiusKm\":7,\"interests\":[]}]}",
      "{\"users\":[{\"id\":\"00000000-0000-0000-0000-000000000001\",\"interests\":[]}]}",
      "{\"users\":[{\"id\":\"00000000-0000-0000-0000-000000000001\",\"radiusKm\":7}]}"
  })
  void unusableProfileBodyBecomesUnavailable(String body) {
    server.expect(requestTo(PROFILE_URL)).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

    assertThatThrownBy(() -> userClient.profile(USER)).isInstanceOf(UpstreamUnavailableException.class);
  }

  @Test
  void missingDismissalIdsBecomeUnavailable() {
    server.expect(requestTo(DISMISSALS_URL)).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

    assertThatThrownBy(() -> userClient.dismissedListingIds(USER))
        .isInstanceOf(UpstreamUnavailableException.class);
  }

  @Test
  void errorStatusBecomesUnavailable() {
    server.expect(requestTo(PROFILE_URL)).andRespond(withServerError());

    assertThatThrownBy(() -> userClient.profile(USER)).isInstanceOf(UpstreamUnavailableException.class);
  }

  @Test
  void emptyBodyBecomesUnavailable() {
    server.expect(requestTo(DISMISSALS_URL)).andRespond(withNoContent());

    assertThatThrownBy(() -> userClient.dismissedListingIds(USER))
        .isInstanceOf(UpstreamUnavailableException.class);
  }

  @Test
  void timeoutBecomesUnavailable() {
    server.expect(requestTo(DISMISSALS_URL)).andRespond(withException(new SocketTimeoutException()));

    assertThatThrownBy(() -> userClient.dismissedListingIds(USER))
        .isInstanceOf(UpstreamUnavailableException.class);
  }

  @Test
  void unsetAddressBecomesUnavailable() {
    UserClient unconfigured = new UserClientImpl(RestClient.builder().baseUrl("").build(), "internal-token");

    assertThatThrownBy(() -> unconfigured.profile(USER)).isInstanceOf(UpstreamUnavailableException.class);
  }
}
