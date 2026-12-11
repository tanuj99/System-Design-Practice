package secureplatform.feed;

import java.util.Collections; import java.util.Set; import java.util.concurrent.ConcurrentHashMap;

public final class SocialGraph {
    private final ConcurrentHashMap<String, Set<String>> following = new ConcurrentHashMap<>(); private final ConcurrentHashMap<String, Set<String>> followers = new ConcurrentHashMap<>();
    public void follow(String follower, String author) { if (follower.equals(author)) throw new IllegalArgumentException("cannot follow yourself"); following.computeIfAbsent(follower,k->ConcurrentHashMap.newKeySet()).add(author); followers.computeIfAbsent(author,k->ConcurrentHashMap.newKeySet()).add(follower); }
    public Set<String> following(String user) { return immutable(following.get(user)); } public Set<String> followers(String user) { return immutable(followers.get(user)); } public int followerCount(String user) { return followers(user).size(); }
    private static Set<String> immutable(Set<String> set) { return set == null ? Collections.emptySet() : Collections.unmodifiableSet(set); }
}
