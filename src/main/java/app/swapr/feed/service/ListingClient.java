package app.swapr.feed.service;

import app.swapr.feed.dto.CandidateListing;
import app.swapr.feed.dto.Location;
import app.swapr.feed.exception.UpstreamUnavailableException;
import java.util.List;
import java.util.UUID;

/** Asks listing-service for listings to recommend. */
public interface ListingClient {

  /** Returns the available listings within the radius that the excluded user does not own. */
  List<CandidateListing> candidates(Location centre, int radiusKm, UUID excludeOwnerId)
      throws UpstreamUnavailableException;
}
