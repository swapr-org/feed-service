package app.swapr.feed.dto;

import java.util.Objects;
import java.util.UUID;

/** A category a user is interested in, with its stored weight. */
public record WeightedInterest(UUID categoryId, double weight) {

  /** Rejects an interest without a category. */
  public WeightedInterest {
    Objects.requireNonNull(categoryId);
  }
}
