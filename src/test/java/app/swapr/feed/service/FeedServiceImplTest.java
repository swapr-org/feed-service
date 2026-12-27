package app.swapr.feed.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import app.swapr.feed.dto.CandidateListing;
import app.swapr.feed.dto.FeedItem;
import app.swapr.feed.dto.FeedPage;
import app.swapr.feed.dto.Location;
import app.swapr.feed.dto.RankingProfile;
import app.swapr.feed.dto.WeightedInterest;
import app.swapr.feed.exception.ConflictException;
import app.swapr.feed.exception.FieldError;
import app.swapr.feed.exception.UpstreamUnavailableException;
import app.swapr.feed.exception.ValidationException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class FeedServiceImplTest {

  private static final UUID VIEWER = UUID.randomUUID();
  private static final String TOKEN = "viewer-token";
  private static final Location HOME = new Location(-53.16, -70.91);
  private static final int RADIUS_KM = 10;
  private static final UUID OUTDOORS = UUID.randomUUID();
  private static final UUID CAMPING = UUID.randomUUID();
  private static final UUID TENTS = UUID.randomUUID();
  private static final UUID STOVES = UUID.randomUUID();
  private static final UUID HIKING = UUID.randomUUID();
  private static final UUID BOOTS = UUID.randomUUID();
  private static final UUID MUSIC = UUID.randomUUID();
  private static final UUID GUITARS = UUID.randomUUID();

  @Mock
  private UserClient userClient;
  @Mock
  private ListingClient listingClient;
  @Mock
  private TaxonomyClient taxonomyClient;

  private FeedService feedService;

  @BeforeEach
  void setUp() {
    feedService = new FeedServiceImpl(userClient, listingClient, taxonomyClient);
    lenient().when(taxonomyClient.paths(eq(TOKEN), anySet()))
        .thenReturn(Map.of(
            CAMPING, List.of(OUTDOORS, CAMPING),
            TENTS, List.of(OUTDOORS, CAMPING, TENTS),
            STOVES, List.of(OUTDOORS, CAMPING, STOVES),
            BOOTS, List.of(OUTDOORS, HIKING, BOOTS),
            GUITARS, List.of(MUSIC, GUITARS)));
  }

  @Test
  void listsCandidatesWithWholeKilometreDistances() {
    viewerInterestedIn(new WeightedInterest(TENTS, 1.0));
    CandidateListing next = listing(TENTS, 40);
    CandidateListing further = listing(TENTS, 2600);
    candidates(next, further);

    FeedPage page = feed(null, null);

    assertThat(page.items()).containsExactly(new FeedItem(next.id(), 1), new FeedItem(further.id(), 3));
    assertThat(page.nextCursor()).isNull();
  }

  @Test
  void ranksByHowCloseTheCategoryIsInTheTree() {
    viewerInterestedIn(new WeightedInterest(TENTS, 1.0));
    CandidateListing otherRoot = listing(GUITARS, 1000);
    CandidateListing otherSubtopic = listing(BOOTS, 1000);
    CandidateListing sibling = listing(STOVES, 1000);
    CandidateListing exact = listing(TENTS, 1000);
    candidates(otherRoot, otherSubtopic, sibling, exact);

    assertThat(ids(feed(null, null))).containsExactly(exact.id(), sibling.id(), otherSubtopic.id(), otherRoot.id());
  }

  @Test
  void ranksNearerListingFirstWithinCategory() {
    viewerInterestedIn(new WeightedInterest(TENTS, 1.0));
    CandidateListing far = listing(TENTS, 9000);
    CandidateListing near = listing(TENTS, 2000);
    candidates(far, near);

    assertThat(ids(feed(null, null))).containsExactly(near.id(), far.id());
  }

  @Test
  void weighsInterestAgainstProximityOverTheRadius() {
    viewerInterestedIn(new WeightedInterest(TENTS, 1.0));
    CandidateListing adjacentAtHome = listing(STOVES, 0);
    CandidateListing exactAtTheEdge = listing(TENTS, 10_000);
    CandidateListing exactBeyondTheEdge = listing(TENTS, 30_000);
    CandidateListing otherRootAtHome = listing(GUITARS, 0);
    candidates(otherRootAtHome, exactAtTheEdge, adjacentAtHome, exactBeyondTheEdge);

    // 0.35, 0.40, 0.40 and 0.25 before the common divisor
    List<UUID> order = ids(feed(null, null));

    assertThat(order.subList(0, 2)).containsExactlyInAnyOrder(exactAtTheEdge.id(), exactBeyondTheEdge.id());
    assertThat(order.subList(2, 4)).containsExactly(adjacentAtHome.id(), otherRootAtHome.id());
  }

  @Test
  void takesTheBestWeightedInterest() {
    viewerInterestedIn(new WeightedInterest(TENTS, 0.2), new WeightedInterest(GUITARS, 1.0),
        new WeightedInterest(CAMPING, 0.9));
    CandidateListing guitar = listing(GUITARS, 1000);
    CandidateListing tent = listing(TENTS, 1000);
    CandidateListing boot = listing(BOOTS, 1000);
    candidates(boot, tent, guitar);

    assertThat(ids(feed(null, null))).containsExactly(guitar.id(), tent.id(), boot.id());
  }

  @Test
  void givesAnUnknownCategoryNoInterestMatch() {
    viewerInterestedIn(new WeightedInterest(TENTS, 1.0));
    CandidateListing unknown = listing(UUID.randomUUID(), 1000);
    CandidateListing boot = listing(BOOTS, 1000);
    CandidateListing guitar = listing(GUITARS, 500);
    candidates(unknown, boot, guitar);

    assertThat(ids(feed(null, null))).containsExactly(boot.id(), guitar.id(), unknown.id());
  }

  @Test
  void breaksTiesByTheTextFormOfTheListingId() {
    viewerInterestedIn(new WeightedInterest(TENTS, 1.0));
    UUID first = UUID.fromString("00000000-0000-0000-0000-000000000001");
    UUID last = UUID.fromString("f0000000-0000-0000-0000-000000000000");
    candidates(new CandidateListing(last, TENTS, 1000), new CandidateListing(first, TENTS, 1000));

    assertThat(ids(feed(null, null))).containsExactly(first, last);
  }

  @Test
  void leavesOutDismissedListings() {
    viewerInterestedIn(new WeightedInterest(TENTS, 1.0));
    CandidateListing kept = listing(TENTS, 1000);
    CandidateListing gone = listing(TENTS, 500);
    candidates(kept, gone);
    dismissed(gone.id());

    assertThat(ids(feed(null, null))).containsExactly(kept.id());
  }

  @Test
  void returnsAnEmptyPageWhenNothingMatches() {
    viewerInterestedIn(new WeightedInterest(TENTS, 1.0));
    candidates();

    assertThat(feed(null, null)).isEqualTo(new FeedPage(List.of(), null));
  }

  @Test
  void pagesThroughTheRankingWithoutRepeats() {
    viewerInterestedIn(new WeightedInterest(TENTS, 1.0));
    CandidateListing[] all = {listing(TENTS, 1000), listing(TENTS, 2000), listing(TENTS, 3000),
        listing(TENTS, 4000), listing(TENTS, 5000)};
    candidates(all);

    FeedPage first = feed(null, "2");
    FeedPage second = feed(first.nextCursor(), "2");
    FeedPage third = feed(second.nextCursor(), "2");

    assertThat(ids(first)).containsExactly(all[0].id(), all[1].id());
    assertThat(ids(second)).containsExactly(all[2].id(), all[3].id());
    assertThat(ids(third)).containsExactly(all[4].id());
    assertThat(third.nextCursor()).isNull();
  }

  @Test
  void resumesBetweenListingsWithEqualScores() {
    viewerInterestedIn(new WeightedInterest(TENTS, 1.0));
    UUID first = UUID.fromString("00000000-0000-0000-0000-000000000001");
    UUID last = UUID.fromString("f0000000-0000-0000-0000-000000000000");
    candidates(new CandidateListing(last, TENTS, 1000), new CandidateListing(first, TENTS, 1000));

    FeedPage page = feed(null, "1");

    assertThat(ids(feed(page.nextCursor(), "1"))).containsExactly(last);
  }

  @Test
  void keepsPagesFullAndDropsTheCursorOnAnExactlyFullLastPage() {
    viewerInterestedIn(new WeightedInterest(TENTS, 1.0));
    CandidateListing near = listing(TENTS, 1000);
    CandidateListing gone = listing(TENTS, 2000);
    CandidateListing far = listing(TENTS, 3000);
    candidates(near, gone, far);
    dismissed(gone.id());

    FeedPage page = feed(null, "2");

    assertThat(ids(page)).containsExactly(near.id(), far.id());
    assertThat(page.nextCursor()).isNull();
  }

  @Test
  void neitherRepeatsNorSkipsWhenListingsChangeBetweenPages() {
    viewerInterestedIn(new WeightedInterest(TENTS, 1.0));
    CandidateListing one = listing(TENTS, 1000);
    CandidateListing two = listing(TENTS, 2000);
    CandidateListing three = listing(TENTS, 3000);
    CandidateListing four = listing(TENTS, 4000);
    candidates(one, two, three, four);
    FeedPage first = feed(null, "2");

    CandidateListing added = listing(TENTS, 500);
    candidates(added, one, three, four);
    dismissed(one.id(), two.id());

    assertThat(ids(feed(first.nextCursor(), "2"))).containsExactly(three.id(), four.id());
  }

  @Test
  void returnsTwentyByDefaultAndAtMostFiftyOnRequest() {
    viewerInterestedIn(new WeightedInterest(TENTS, 1.0));
    candidates(Stream.generate(() -> listing(TENTS, 1000)).limit(60).toArray(CandidateListing[]::new));

    assertThat(feed(null, null).items()).hasSize(20);
    assertThat(feed(null, "50").items()).hasSize(50);
  }

  @ParameterizedTest
  @ValueSource(strings = {"0", "51", "-1", "ten", "1.5", ""})
  void rejectsLimitOutsideOneToFifty(String limit) {
    assertThatThrownBy(() -> feed(null, limit))
        .isInstanceOfSatisfying(ValidationException.class, e -> assertThat(e.errors())
            .containsExactly(new FieldError("limit", "must be a whole number from 1 to 50")));
  }

  @ParameterizedTest
  @ValueSource(strings = {"made-up", "!!!", "", "TmFOfDAwMDAwMDAwLTAwMDAtMDAwMC0wMDAwLTAwMDAwMDAwMDAwMQ"})
  void rejectsCursorItDidNotIssue(String cursor) {
    assertThatThrownBy(() -> feed(cursor, null))
        .isInstanceOfSatisfying(ValidationException.class, e -> assertThat(e.errors())
            .containsExactly(new FieldError("cursor", "is not a valid cursor")));
  }

  @Test
  void reportsEveryFieldErrorBeforeCallingAnyService() {
    assertThatThrownBy(() -> feed("made-up", "0"))
        .isInstanceOfSatisfying(ValidationException.class,
            e -> assertThat(e.errors()).extracting(FieldError::field).containsExactly("limit", "cursor"));

    verifyNoInteractions(userClient, listingClient, taxonomyClient);
  }

  @Test
  void refusesViewerWithoutProfile() {
    assertConflict("Set your location and add interests to see your feed.");
  }

  @Test
  void refusesViewerWithoutLocationOrInterests() {
    profile(new RankingProfile(VIEWER, null, RADIUS_KM, List.of()));

    assertConflict("Set your location and add interests to see your feed.");
  }

  @Test
  void refusesViewerWithoutLocation() {
    profile(new RankingProfile(VIEWER, null, RADIUS_KM, List.of(new WeightedInterest(TENTS, 1.0))));

    assertConflict("Set your location to see your feed.");
  }

  @Test
  void refusesViewerWithoutInterests() {
    profile(new RankingProfile(VIEWER, HOME, RADIUS_KM, List.of()));

    assertConflict("Add interests to see your feed.");
  }

  @Test
  void givesNoReducedFeedWhenAnUpstreamCallFails() {
    viewerInterestedIn(new WeightedInterest(TENTS, 1.0));
    candidates(listing(TENTS, 1000));
    when(userClient.dismissedListingIds(VIEWER)).thenThrow(new UpstreamUnavailableException());

    assertThatThrownBy(() -> feed(null, null)).isInstanceOf(UpstreamUnavailableException.class);
  }

  private void assertConflict(String detail) {
    assertThatThrownBy(() -> feed(null, null)).isInstanceOf(ConflictException.class).hasMessage(detail);
  }

  private static List<UUID> ids(FeedPage page) {
    return page.items().stream().map(FeedItem::listingId).toList();
  }

  private FeedPage feed(String cursor, String limit) {
    return feedService.feed(VIEWER, TOKEN, cursor, limit);
  }

  private void viewerInterestedIn(WeightedInterest... interests) {
    profile(new RankingProfile(VIEWER, HOME, RADIUS_KM, List.of(interests)));
  }

  private void profile(RankingProfile profile) {
    lenient().when(userClient.profile(VIEWER)).thenReturn(Optional.of(profile));
  }

  private void candidates(CandidateListing... listings) {
    lenient().when(listingClient.candidates(HOME, RADIUS_KM, VIEWER)).thenReturn(List.of(listings));
  }

  private void dismissed(UUID... ids) {
    lenient().when(userClient.dismissedListingIds(VIEWER)).thenReturn(Set.of(ids));
  }

  private static CandidateListing listing(UUID categoryId, double metres) {
    return new CandidateListing(UUID.randomUUID(), categoryId, metres);
  }
}
