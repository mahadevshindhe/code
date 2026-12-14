package com.sysdesign.springcache;

import com.github.benmanes.caffeine.cache.stats.CacheStats;
import com.sysdesign.springcache.twolevel.InvalidationBus;
import com.sysdesign.springcache.twolevel.TwoLevelConfig;
import com.sysdesign.springcache.twolevel.TwoLevelConfig.InstanceName;
import com.sysdesign.springcache.twolevel.TwoLevelConfig.SharedInfrastructure;
import org.springframework.cache.CacheManager;
import org.springframework.cache.caffeine.CaffeineCache;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.IntFunction;

/** Runs every Spring cache scenario in order. */
public class SpringCacheDemo {

    public static void main(String[] args) throws Exception {
        try (AnnotationConfigApplicationContext ctx = new AnnotationConfigApplicationContext(CaffeineConfig.class)) {
            ProductService service = ctx.getBean(ProductService.class);
            ProductRepository db = ctx.getBean(ProductRepository.class);
            basics(service, db, ctx.getBean(CacheManager.class));
            keysAndNulls(service, db);
            selfInvocation(service, db);
            ttl(service, db, ctx.getBean(FakeTicker.class));
            stampede(service, db);
        }
        twoLevel();
    }

    static void basics(ProductService service, ProductRepository db, CacheManager caches) {
        header("1. @Cacheable / @CachePut / @CacheEvict on a Caffeine cache");
        db.resetCalls();
        for (int i = 0; i < 3; i++) {
            service.find(1);
        }
        System.out.println("find(1) x3                     -> database calls: " + db.calls());
        service.update(new Product(1, "product-1", new BigDecimal("9.99")));
        System.out.println("update(price 9.99) (@CachePut) -> find(1) returns " + service.find(1).price() + ", database calls: " + db.calls());
        service.delete(1);
        System.out.println("delete(1) (@CacheEvict)        -> find(1) = " + service.find(1) + ", database calls: " + db.calls());
        CacheStats stats = ((CaffeineCache) caches.getCache("products")).getNativeCache().stats();
        System.out.printf("Caffeine stats for 'products'  -> hits %d, misses %d, hit rate %.0f%%%n", stats.hitCount(), stats.missCount(), 100 * stats.hitRate());
    }

    static void keysAndNulls(ProductService service, ProductRepository db) {
        header("2. Keys and nulls");
        db.resetCalls();
        service.search("product-1", 0);
        service.search("product-1", 0);
        service.search("product-1", 1);
        System.out.println("search(q,0) x2 + search(q,1)    -> database calls: " + db.calls() + "  (key = SimpleKey[query, page])");
        db.resetCalls();
        for (int i = 0; i < 3; i++) {
            service.find(999);
        }
        System.out.println("find(999) x3, unless null       -> database calls: " + db.calls() + "  (misses never cached: penetration risk)");
        db.resetCalls();
        for (int i = 0; i < 3; i++) {
            service.findCachingMisses(999);
        }
        System.out.println("findCachingMisses(999) x3       -> database calls: " + db.calls() + "  (null cached; give such caches a short TTL)");
    }

    static void selfInvocation(ProductService service, ProductRepository db) {
        header("3. Self-invocation: a call from inside the bean skips the caching proxy");
        db.resetCalls();
        for (int i = 0; i < 3; i++) {
            service.findViaSelfCall(42);
        }
        System.out.println("findViaSelfCall(42) x3 -> database calls: " + db.calls() + " (this.find() is a plain method call)");
        db.resetCalls();
        for (int i = 0; i < 3; i++) {
            service.find(42);
        }
        System.out.println("find(42) x3 via proxy  -> database calls: " + db.calls());
    }

    static void ttl(ProductService service, ProductRepository db, FakeTicker ticker) {
        header("4. Per-cache TTL: 'prices' expires after 30 s, the default caches after 10 min");
        db.resetCalls();
        service.priceSync(5);
        ticker.advance(Duration.ofSeconds(29));
        service.priceSync(5);
        System.out.println("t=0 and t=29 s -> database calls: " + db.calls());
        ticker.advance(Duration.ofSeconds(2));
        service.priceSync(5);
        System.out.println("t=31 s         -> database calls: " + db.calls() + " (expired, reloaded)");
    }

    /** 50 threads miss the same key at once; returns database calls. */
    public static int concurrentMisses(ProductService service, ProductRepository db, boolean sync, long key) throws Exception {
        db.resetCalls();
        db.setLatencyMillis(200);
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<Product>> results = new ArrayList<>();
            for (int i = 0; i < 50; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    return sync ? service.priceSync(key) : service.priceNoSync(key);
                }));
            }
            start.countDown();
            for (Future<Product> f : results) {
                f.get();
            }
        } finally {
            db.setLatencyMillis(0);
        }
        return db.calls();
    }

    static void stampede(ProductService service, ProductRepository db) throws Exception {
        header("5. Cache stampede: 50 concurrent requests for one uncached key (database takes 200 ms)");
        System.out.println("@Cacheable              -> database calls: " + concurrentMisses(service, db, false, 77));
        System.out.println("@Cacheable(sync = true) -> database calls: " + concurrentMisses(service, db, true, 78));
    }

    /** Two instances share a remote cache; A changes a price, B reads it. Returns B's view at 0 s and 31 s. */
    public static List<String> twoInstances(boolean invalidation, boolean print) {
        FakeTicker ticker = new FakeTicker();
        ProductRepository db = new ProductRepository();
        InvalidationBus bus = new InvalidationBus();
        bus.setEnabled(invalidation);
        SharedInfrastructure shared = new SharedInfrastructure(db, new ConcurrentMapCacheManager(), bus, ticker);
        IntFunction<AnnotationConfigApplicationContext> instance = i -> {
            AnnotationConfigApplicationContext ctx = new AnnotationConfigApplicationContext();
            ctx.registerBean(SharedInfrastructure.class, () -> shared);
            ctx.registerBean(ProductRepository.class, () -> db);
            ctx.registerBean(InstanceName.class, () -> new InstanceName(i == 0 ? "A" : "B"));
            ctx.register(TwoLevelConfig.class);
            ctx.refresh();
            return ctx;
        };
        List<String> seen = new ArrayList<>();
        try (AnnotationConfigApplicationContext a = instance.apply(0); AnnotationConfigApplicationContext b = instance.apply(1)) {
            ProductService sa = a.getBean(ProductService.class), sb = b.getBean(ProductService.class);
            sa.find(7);
            int afterA = db.calls();
            sb.find(7);
            if (print) {
                System.out.printf("A reads product 7 -> database calls %d; B reads it -> database calls %d (served from the shared L2)%n", afterA, db.calls());
            }
            sa.update(new Product(7, "product-7", new BigDecimal("12.50")));
            seen.add(sb.find(7).price().toPlainString());
            ticker.advance(TwoLevelConfig.LOCAL_TTL.plusSeconds(1));
            seen.add(sb.find(7).price().toPlainString());
        }
        return seen;
    }

    static void twoLevel() {
        header("6. Two-level cache (Caffeine L1 per instance + shared L2), A changes the price 17 -> 12.50");
        twoInstances(true, true);
        List<String> without = twoInstances(false, false);
        List<String> with = twoInstances(true, false);
        System.out.printf("no invalidation messages -> B sees %s right away, %s after the 30 s L1 TTL%n", without.get(0), without.get(1));
        System.out.printf("pub/sub invalidation     -> B sees %s right away, %s after the 30 s L1 TTL%n", with.get(0), with.get(1));
    }

    private static void header(String title) {
        System.out.println();
        System.out.println("=== " + title + " ===");
    }
}
