package app.swapr.feed.service;

import app.swapr.feed.dto.CandidateListing;
import app.swapr.feed.dto.FeedItem;
import app.swapr.feed.dto.FeedPage;
import app.swapr.feed.dto.RankingProfile;
import app.swapr.feed.dto.WeightedInterest;
import app.swapr.feed.exception.ConflictException;
import app.swapr.feed.exception.FieldError;
import app.swapr.feed.exception.UpstreamUnavailableException;
import app.swapr.feed.exception.ValidationException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

@Service
class FeedServiceImpl implements FeedService {

  private static final double INTEREST_WEIGHT = 0.4;
  private static final double PROXIMITY_WEIGHT = 0.25;
  private static final double DECAY_PER_STEP = 0.5;
  private static final double METRES_PER_KM = 1000.0;
  private static final int DEFAULT_LIMIT = 20;
  private static final int MAX_LIMIT = 50;
  private static final String CURSOR_SEPARATOR = "|";
  private static final Comparator<Position> FEED_ORDER =
      Comparator.comparingDouble(Position::score).reversed().thenComparing(position -> position.id().toString());

  private final UserClient userClient;
  private final ListingClient listingClient;
  private final TaxonomyClient taxonomyClient;

  FeedServiceImpl(UserClient userClient, ListingClient listingClient, TaxonomyClient taxonomyClient) {
    this.userClient = userClient;
    this.listingClient = listingClient;
    this.taxonomyClient = taxonomyClient;
  }

  @Override
  public FeedPage feed(UUID viewerId, String bearerToken, String cursor, String limit)
      throws ValidationException, ConflictException, UpstreamUnavailableException {
    List<FieldError> errors = new ArrayList<>();
    Integer size = limit == null ? Integer.valueOf(DEFAULT_LIMIT) : parsedLimit(limit);
    if (size == null) {
      errors.add(new FieldError("limit", "must be a whole number from 1 to " + MAX_LIMIT));
    }
    Optional<Position> after = cursor == null ? Optional.empty() : Position.decode(cursor);
    if (cursor != null && after.isEmpty()) {
      errors.add(new FieldError("cursor", "is not a valid cursor"));
    }
    if (!errors.isEmpty()) {
      throw new ValidationException(errors);
    }
    List<Ranked> rest = ranking(readyViewer(viewerId), viewerId, bearerToken).stream()
        .filter(ranked -> after.isEmpty() || FEED_ORDER.compare(ranked.position(), after.get()) > 0)
        .toList();
    List<Ranked> page = rest.size() > size ? rest.subList(0, size) : rest;
    String nextCursor = rest.size() > size ? page.get(size - 1).position().encode() : null;
    return new FeedPage(page.stream().map(FeedServiceImpl::item).toList(), nextCursor);
  }

  private RankingProfile readyViewer(UUID viewerId) throws ConflictException, UpstreamUnavailableException {
    Optional<RankingProfile> found = userClient.profile(viewerId);
    boolean noLocation = found.map(RankingProfile::location).isEmpty();
    boolean noInterests = found.map(profile -> profile.interests().isEmpty()).orElse(true);
    if (noLocation && noInterests) {
      throw new ConflictException("Set your location and add interests to see your feed.");
    }
    if (noLocation) {
      throw new ConflictException("Set your location to see your feed.");
    }
    if (noInterests) {
      throw new ConflictException("Add interests to see your feed.");
    }
    return found.get();
  }

  private List<Ranked> ranking(RankingProfile viewer, UUID viewerId, String bearerToken)
      throws UpstreamUnavailableException {
    Set<UUID> dismissed = userClient.dismissedListingIds(viewerId);
    List<CandidateListing> candidates = listingClient.candidates(viewer.location(), viewer.radiusKm(), viewerId)
        .stream()
        .filter(listing -> !dismissed.contains(listing.id()))
        .toList();
    Set<UUID> categories = candidates.stream()
        .map(CandidateListing::categoryId)
        .collect(Collectors.toCollection(HashSet::new));
    viewer.interests().forEach(interest -> categories.add(interest.categoryId()));
    Map<UUID, List<UUID>> paths = taxonomyClient.paths(bearerToken, categories);
    return candidates.stream()
        .map(listing -> new Ranked(listing, new Position(score(listing, viewer, paths), listing.id())))
        .sorted(Comparator.comparing(Ranked::position, FEED_ORDER))
        .toList();
  }

  private static Integer parsedLimit(String raw) {
    try {
      int value = Integer.parseInt(raw);
      return value >= 1 && value <= MAX_LIMIT ? value : null;
    } catch (NumberFormatException e) {
      return null;
    }
  }

  private static double score(CandidateListing listing, RankingProfile viewer, Map<UUID, List<UUID>> paths) {
    double interest = viewer.interests().stream()
        .mapToDouble(wanted -> match(wanted, paths.get(wanted.categoryId()), paths.get(listing.categoryId())))
        .max()
        .orElse(0);
    double proximity = Math.max(0, 1 - listing.distanceMetres() / (viewer.radiusKm() * METRES_PER_KM));
    return (INTEREST_WEIGHT * interest + PROXIMITY_WEIGHT * proximity) / (INTEREST_WEIGHT + PROXIMITY_WEIGHT);
  }

  private static double match(WeightedInterest interest, List<UUID> wanted, List<UUID> offered) {
    if (wanted == null || offered == null) {
      return 0;
    }
    int shared = 0;
    while (shared < Math.min(wanted.size(), offered.size()) && wanted.get(shared).equals(offered.get(shared))) {
      shared++;
    }
    if (shared == 0) {
      return 0;
    }
    int steps = wanted.size() - shared + offered.size() - shared;
    return interest.weight() * Math.pow(DECAY_PER_STEP, steps);
  }

  private static FeedItem item(Ranked ranked) {
    double metres = ranked.listing().distanceMetres();
    return new FeedItem(ranked.listing().id(), (int) Math.max(1, Math.round(metres / METRES_PER_KM)));
  }

  private record Ranked(CandidateListing listing, Position position) {
  }

  private record Position(double score, UUID id) {

    String encode() {
      return Base64.getUrlEncoder().withoutPadding()
          .encodeToString((Double.toString(score) + CURSOR_SEPARATOR + id).getBytes(StandardCharsets.UTF_8));
    }

    static Optional<Position> decode(String cursor) {
      try {
        String text = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
        int split = text.indexOf(CURSOR_SEPARATOR);
        double score = Double.parseDouble(text.substring(0, split));
        if (!Double.isFinite(score)) {
          return Optional.empty();
        }
        return Optional.of(new Position(score, UUID.fromString(text.substring(split + 1))));
      } catch (RuntimeException e) {
        return Optional.empty();
      }
    }
  }
}
