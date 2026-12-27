package app.swapr.feed.service;

import app.swapr.feed.dto.DismissedListingIds;
import app.swapr.feed.dto.RankingProfile;
import app.swapr.feed.dto.RankingProfiles;
import app.swapr.feed.exception.UpstreamUnavailableException;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
class UserClientImpl implements UserClient {

  private static final String INTERNAL_TOKEN_HEADER = "X-Internal-Token";

  private final RestClient restClient;
  private final String internalToken;

  UserClientImpl(RestClient userServiceClient, @Value("${swapr.internal-token}") String internalToken) {
    this.restClient = userServiceClient;
    this.internalToken = internalToken;
  }

  @Override
  public Optional<RankingProfile> profile(UUID userId) throws UpstreamUnavailableException {
    return get(RankingProfiles.class, "/internal/v1/users?ids={id}", userId).users().stream()
        .filter(user -> user.id().equals(userId))
        .findFirst();
  }

  @Override
  public Set<UUID> dismissedListingIds(UUID userId) throws UpstreamUnavailableException {
    return get(DismissedListingIds.class, "/internal/v1/users/{userId}/dismissals", userId).listingIds();
  }

  private <T> T get(Class<T> type, String path, UUID userId) throws UpstreamUnavailableException {
    try {
      T body = restClient.get()
          .uri(path, userId)
          .header(INTERNAL_TOKEN_HEADER, internalToken)
          .retrieve()
          .body(type);
      if (body == null) {
        throw new UpstreamUnavailableException();
      }
      return body;
    } catch (RestClientException | IllegalArgumentException e) {
      throw new UpstreamUnavailableException();
    }
  }
}
