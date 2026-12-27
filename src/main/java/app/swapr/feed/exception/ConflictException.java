package app.swapr.feed.exception;

/** Thrown when the viewer's profile is not ready for a feed, carrying the detail to report. */
public class ConflictException extends RuntimeException {

  /** Creates the exception with the detail shown to the caller. */
  public ConflictException(String detail) {
    super(detail);
  }
}
