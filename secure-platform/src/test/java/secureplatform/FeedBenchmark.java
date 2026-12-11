package secureplatform;

import java.time.Instant; import java.util.Map; import java.util.concurrent.ConcurrentHashMap; import secureplatform.feed.*; import secureplatform.model.Post;

/** Simple assignment benchmark: compares pull read cost for 10, 100, and 1000 followees. */
public final class FeedBenchmark {
    public static void main(String[] args) { for (int followees : new int[]{10,100,1000}) { Map<String,Post> posts=new ConcurrentHashMap<>(); SocialGraph graph=new SocialGraph(); for(int i=0;i<followees;i++){String author="author-"+i;graph.follow("reader",author);Post p=new Post("post-"+i,author,"benchmark",Instant.now());posts.put(p.id(),p);} FeedService service=new FeedService(posts,graph,new FeedConfig(FeedMode.PULL,10000,20,1,0)); long start=System.nanoTime(); int result=service.getFeed("reader").size(); long elapsed=System.nanoTime()-start; System.out.println("followees="+followees+" postsReturned="+result+" latencyNanos="+elapsed+" latencyMicros="+(elapsed/1000)); } }
}
