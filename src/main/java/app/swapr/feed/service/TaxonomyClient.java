package app.swapr.feed.service;

import app.swapr.feed.exception.UpstreamUnavailableException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Asks user-service about the category taxonomy. */
public interface TaxonomyClient {

  /**
   * Returns the path from the root down to each category, keyed by category ID, calling user-service with the
   * caller's token when a wanted category is not cached. Categories that do not exist have no entry.
   */
  Map<UUID, List<UUID>> paths(String bearerToken, Set<UUID> categoryIds) throws UpstreamUnavailableException;
}
