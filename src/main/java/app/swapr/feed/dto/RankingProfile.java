package app.swapr.feed.dto;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** What user-service knows about a user for ranking, with no location when no city is chosen. */
public record RankingProfile(UUID id, Location location, int radiusKm, List<WeightedInterest> interests) {

  /** Rejects a profile without an ID or a list of interests. */
  public RankingProfile {
    Objects.requireNonNull(id);
    interests = List.copyOf(interests);
  }
}
