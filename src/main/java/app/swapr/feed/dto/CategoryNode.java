package app.swapr.feed.dto;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** A category in the taxonomy tree returned by user-service. */
public record CategoryNode(UUID id, List<CategoryNode> children) {

  /** Rejects a category without an ID. */
  public CategoryNode {
    Objects.requireNonNull(id);
  }
}
