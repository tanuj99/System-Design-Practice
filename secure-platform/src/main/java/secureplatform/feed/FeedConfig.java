package secureplatform.feed;

public final class FeedConfig {
    private final FeedMode mode; private final int celebrityThreshold; private final int pageSize; private final double recencyWeight; private final double likeWeight;
    public FeedConfig(FeedMode mode, int celebrityThreshold, int pageSize, double recencyWeight, double likeWeight) { this.mode=mode;this.celebrityThreshold=celebrityThreshold;this.pageSize=pageSize;this.recencyWeight=recencyWeight;this.likeWeight=likeWeight; }
    public FeedMode mode(){return mode;} public int celebrityThreshold(){return celebrityThreshold;} public int pageSize(){return pageSize;} public double recencyWeight(){return recencyWeight;} public double likeWeight(){return likeWeight;}
    public static FeedConfig fromEnvironment() { String mode = System.getenv().getOrDefault("FEED_MODE", "HYBRID"); int threshold = Integer.parseInt(System.getenv().getOrDefault("FEED_CELEBRITY_THRESHOLD", "10000")); double rw = Double.parseDouble(System.getenv().getOrDefault("FEED_RECENCY_WEIGHT", "1.0")); double lw = Double.parseDouble(System.getenv().getOrDefault("FEED_LIKE_WEIGHT", "0.15")); return new FeedConfig(FeedMode.valueOf(mode.toUpperCase()), threshold, 20, rw, lw); }
}
