package app.swapr.feed.dto;

import java.util.List;

/** The profiles user-service found for the requested users. */
public record RankingProfiles(List<RankingProfile> users) {

  /** Rejects a response without a list of users. */
  public RankingProfiles {
    users = List.copyOf(users);
  }
}
