package app.swapr.feed.service;

import app.swapr.feed.dto.CandidateListing;
import app.swapr.feed.dto.CandidateListings;
import app.swapr.feed.dto.Location;
import app.swapr.feed.exception.UpstreamUnavailableException;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
class ListingClientImpl implements ListingClient {

  private static final String INTERNAL_TOKEN_HEADER = "X-Internal-Token";

  private final RestClient restClient;
  private final String internalToken;

  ListingClientImpl(RestClient listingServiceClient, @Value("${swapr.internal-token}") String internalToken) {
    this.restClient = listingServiceClient;
    this.internalToken = internalToken;
  }

  @Override
  public List<CandidateListing> candidates(Location centre, int radiusKm, UUID excludeOwnerId)
      throws UpstreamUnavailableException {
    try {
      CandidateListings body = restClient.get()
          .uri("/internal/v1/listings?latitude={latitude}&longitude={longitude}&radiusKm={radiusKm}"
              + "&excludeOwnerId={excludeOwnerId}", centre.latitude(), centre.longitude(), radiusKm, excludeOwnerId)
          .header(INTERNAL_TOKEN_HEADER, internalToken)
          .retrieve()
          .body(CandidateListings.class);
      if (body == null) {
        throw new UpstreamUnavailableException();
      }
      return body.listings();
    } catch (RestClientException | IllegalArgumentException e) {
      throw new UpstreamUnavailableException();
    }
  }
}
