package app.swapr.feed.exception;

/** Thrown when another service gives no usable answer, so no feed can be built. */
public class UpstreamUnavailableException extends RuntimeException {

  /** Creates the exception. */
  public UpstreamUnavailableException() {
    super("The feed is unavailable.");
  }
}
