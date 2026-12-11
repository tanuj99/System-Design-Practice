package secureplatform;

import java.time.Instant; import java.util.Map; import java.util.concurrent.ConcurrentHashMap; import secureplatform.feed.*; import secureplatform.model.Post;

public final class FeedServiceTest {
    public static void main(String[] args) { Map<String,Post> posts=new ConcurrentHashMap<>(); SocialGraph graph=new SocialGraph(); graph.follow("reader","author"); Post p=new Post("p1","author","hello",Instant.now()); posts.put(p.id(),p);
        FeedService pull=new FeedService(posts,graph,new FeedConfig(FeedMode.PULL,10000,20,1,0)); check(pull.getFeed("reader").size()==1,"pull feed");
        FeedService push=new FeedService(posts,graph,new FeedConfig(FeedMode.PUSH,10000,20,1,0)); push.onPostCreated(p); check(push.cachedPostCount("reader")==1,"push cache"); check(push.getFeed("reader").size()==1,"push feed");
        FeedService hybrid=new FeedService(posts,graph,new FeedConfig(FeedMode.HYBRID,0,20,1,0)); hybrid.onPostCreated(p); check(hybrid.cachedPostCount("reader")==0,"celebrity is not fanned out"); check(hybrid.getFeed("reader").size()==1,"hybrid pull for celebrity");
        System.out.println("FeedServiceTest: PASS"); }
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
}
