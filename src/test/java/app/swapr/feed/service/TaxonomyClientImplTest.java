package app.swapr.feed.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import app.swapr.feed.exception.UpstreamUnavailableException;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class TaxonomyClientImplTest {

  private static final String URL = "http://user-service/v1/taxonomy";
  private static final UUID ROOT = UUID.randomUUID();
  private static final UUID BRANCH = UUID.randomUUID();
  private static final UUID DEEP_LEAF = UUID.randomUUID();
  private static final UUID NEW_LEAF = UUID.randomUUID();
  private static final String TREE =
      """
      [{"id":"%s","name":"Sport","leaf":false,"children":[
        {"id":"%s","name":"Climbing","leaf":false,"children":[
          {"id":"%s","name":"Bouldering","leaf":true,"children":[]}]}]}]
      """.formatted(ROOT, BRANCH, DEEP_LEAF);
  private static final String GROWN_TREE =
      """
      [{"id":"%s","name":"Sport","leaf":false,"children":[
        {"id":"%s","name":"Scooters","leaf":true,"children":[]}]}]
      """.formatted(ROOT, NEW_LEAF);

  private MockRestServiceServer server;
  private TaxonomyClient taxonomyClient;

  @BeforeEach
  void setUp() {
    RestClient.Builder builder = RestClient.builder().baseUrl("http://user-service");
    server = MockRestServiceServer.bindTo(builder).build();
    taxonomyClient = new TaxonomyClientImpl(builder.build());
  }

  @Test
  void givesThePathFromTheRootUsingOnlyTheCallerTokenAndCachesTheTree() {
    server.expect(requestTo(URL))
        .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer caller-token"))
        .andExpect(headerDoesNotExist("X-Internal-Token"))
        .andRespond(withSuccess(TREE, MediaType.APPLICATION_JSON));

    assertThat(taxonomyClient.paths("caller-token", Set.of(DEEP_LEAF)))
        .containsEntry(DEEP_LEAF, List.of(ROOT, BRANCH, DEEP_LEAF));
    assertThat(taxonomyClient.paths("caller-token", Set.of(ROOT, BRANCH)))
        .containsEntry(ROOT, List.of(ROOT))
        .containsEntry(BRANCH, List.of(ROOT, BRANCH));
    server.verify();
  }

  @Test
  void refetchesOnceWhenWantedCategoriesAreMissingFromTheCache() {
    server.expect(requestTo(URL)).andRespond(withSuccess(TREE, MediaType.APPLICATION_JSON));
    server.expect(requestTo(URL)).andRespond(withSuccess(GROWN_TREE, MediaType.APPLICATION_JSON));
    UUID unknown = UUID.randomUUID();

    taxonomyClient.paths("t", Set.of(DEEP_LEAF));

    assertThat(taxonomyClient.paths("t", Set.of(NEW_LEAF, unknown, UUID.randomUUID())))
        .containsKey(NEW_LEAF)
        .doesNotContainKey(unknown);
    server.verify();
  }

  @Test
  void failedFetchBecomesUnavailableAndIsNotCached() {
    server.expect(requestTo(URL)).andRespond(withServerError());
    server.expect(requestTo(URL)).andRespond(withSuccess(TREE, MediaType.APPLICATION_JSON));

    assertThatThrownBy(() -> taxonomyClient.paths("t", Set.of(DEEP_LEAF)))
        .isInstanceOf(UpstreamUnavailableException.class);
    assertThat(taxonomyClient.paths("t", Set.of(DEEP_LEAF))).containsKey(DEEP_LEAF);
    server.verify();
  }

  @Test
  void emptyBodyBecomesUnavailable() {
    server.expect(requestTo(URL)).andRespond(withNoContent());

    assertThatThrownBy(() -> taxonomyClient.paths("t", Set.of(DEEP_LEAF)))
        .isInstanceOf(UpstreamUnavailableException.class);
  }

  @Test
  void categoryWithoutIdBecomesUnavailable() {
    server.expect(requestTo(URL))
        .andRespond(withSuccess("[{\"name\":\"Sport\",\"children\":[]}]", MediaType.APPLICATION_JSON));

    assertThatThrownBy(() -> taxonomyClient.paths("t", Set.of(DEEP_LEAF)))
        .isInstanceOf(UpstreamUnavailableException.class);
  }
}
