package demo;

import java.time.Duration;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Deque;
import java.util.List;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentLinkedDeque;

import io.lettuce.core.LettuceVersion;
import io.lettuce.core.cluster.RedisClusterClient;
import io.lettuce.core.cluster.models.partitions.RedisClusterNode;
import io.lettuce.core.*;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.sync.RedisCommands;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringBootVersion;
import org.springframework.core.env.Environment;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** 每秒寫入 3 個節點各一次，記錄成功幾個，以及 Lettuce 目前記住的節點位址。 */
@RestController
public class RedisCheck {

    private static final Logger log = LoggerFactory.getLogger(RedisCheck.class);

    /** 這 3 個 key 剛好分別存在 3 個節點上。 */
    private static final List<String> KEYS = List.of("spring-2", "spring-4", "spring-1");

    @Value("${spring.data.redis.password}")
    private String password;

    private final StringRedisTemplate redis;
    private final LettuceConnectionFactory factory;
    private final Environment env;
    private final Deque<String> history = new ConcurrentLinkedDeque<>();
    private volatile String status = "還在啟動";



    public RedisCheck(StringRedisTemplate redis, LettuceConnectionFactory factory, Environment env) {
        this.redis = redis;
        this.factory = factory;

        this.env = env;
    }

    @Scheduled(fixedDelay = 1000)
    public void check() {
        int ok = 0;
        for (String key : KEYS) {
            try {
                redis.opsForValue().increment(key);
                ok++;
            } catch (RuntimeException e) {
                log.debug("{} failed", key, e);
            }
        }
        String now = ok + "/3 個節點可用，連線的位址：" + connectedNodes();
        if (!now.equals(status)) {
            status = now;
            String time = LocalTime.now(ZoneId.of("Asia/Taipei")).truncatedTo(ChronoUnit.SECONDS).toString();
            history.addFirst(time + "  " + now);
            log.info(now);
        }
        while (history.size() > 20) {
            history.removeLast();
        }
    }

    /** 直接問 Lettuce 它手上的節點清單，這就是換 IP 之後會過期的那一份。 */
    private String connectedNodes() {
        try {
            RedisClusterClient client = (RedisClusterClient) factory.getRequiredNativeClient();
            TreeSet<String> hosts = new TreeSet<>();
            for (RedisClusterNode node : client.getPartitions()) {
                RedisURI uri = RedisURI.builder()
                        .withHost(node.getUri().getHost())
                        .withPort(node.getUri().getPort())
                        .withPassword(password.toCharArray())
                        .withTimeout(Duration.ofSeconds(1))
                        .build();
                RedisClient client1 = RedisClient.create(uri);
                try (StatefulRedisConnection<String, String> conn = client1.connect()){
                    RedisCommands<String, String> commands = conn.sync();
                    String result = commands.ping();
                    log.info("Ping to {}, result {}",node.getUri().getHost(), result);
                    hosts.add(node.getUri().getHost());
                } catch (Exception e) {
                    log.error("Cannot connect to node: " + node.getUri().getHost() +" with error", e);
                }
                client1.shutdown();
            }
            return String.join("、", hosts);
        } catch (RuntimeException e) {
            return "還沒有";
        }
    }

    @GetMapping(value = "/", produces = "text/html;charset=UTF-8")
    public String page() {
        return """
                <meta http-equiv="refresh" content="2">
                <title>spring-client</title>
                <h1>Spring Boot %s，Lettuce %s</h1>
                <p>目前模式：%s</p>
                <h2>%s</h2>
                <h3>變化紀錄（最新的在最上面）</h3>
                <p>%s</p>
                """.formatted(SpringBootVersion.getVersion(), LettuceVersion.getVersion(),
                String.join(",", env.getActiveProfiles()), status, String.join("\n<br/>", history));
    }

    @GetMapping("/healthz")
    public String healthz() {
        return "ok";
    }
}
