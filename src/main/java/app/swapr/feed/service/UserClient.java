package app.swapr.feed.service;

import app.swapr.feed.dto.RankingProfile;
import app.swapr.feed.exception.UpstreamUnavailableException;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Asks user-service about a viewer. */
public interface UserClient {

  /** Returns the user's ranking data, empty when the user has no profile. */
  Optional<RankingProfile> profile(UUID userId) throws UpstreamUnavailableException;

  /** Returns the IDs of every listing the user has dismissed. */
  Set<UUID> dismissedListingIds(UUID userId) throws UpstreamUnavailableException;
}
