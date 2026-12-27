package app.swapr.feed.dto;

import java.util.List;

/** Every candidate listing within a radius. */
public record CandidateListings(List<CandidateListing> listings) {

  /** Rejects a response without a list of listings. */
  public CandidateListings {
    listings = List.copyOf(listings);
  }
}
