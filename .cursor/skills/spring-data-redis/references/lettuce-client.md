# Lettuce Client Reference

Source: [Lettuce guide (Java)](https://redis.io/docs/latest/develop/clients/lettuce/)
and [Lettuce connection pooling](https://redis.github.io/lettuce/advanced-usage/connection-pooling/).

Use this reference when Spring Data Redis abstractions are insufficient — custom pooling, direct
command access, async/reactive pipelines, or advanced topology (Cluster, Sentinel, SSL).

---

## Maven Coordinate

When **not** using `spring-boot-starter-data-redis`:

```xml

<dependency>
  <groupId>io.lettuce</groupId>
  <artifactId>lettuce-core</artifactId>
  <version>6.7.1.RELEASE</version>
</dependency>
```

With the Spring Boot starter, Lettuce version is managed by the BOM — do not declare a separate
version unless intentionally overriding.

---

## When to Use Raw Lettuce vs Spring Data Redis

| Scenario                                             | Use                                                                            |
|------------------------------------------------------|--------------------------------------------------------------------------------|
| Standard CRUD, caching, pub/sub in Spring Boot       | Spring Data Redis (`RedisTemplate`, `@Cacheable`)                              |
| Boot auto-config with property overrides             | `spring.data.redis.*` + optional `LettuceClientConfigurationBuilderCustomizer` |
| Custom connection pool tuning beyond Boot properties | `LettucePoolingClientConfiguration` + `LettuceConnectionFactory` bean          |
| Reactive/non-blocking Redis in WebFlux               | `ReactiveRedisTemplate` or Lettuce `reactive()` API                            |
| Fine-grained async command pipelines                 | Lettuce `async()` API                                                          |
| Standalone utility outside Spring context            | Manual `RedisClient` lifecycle (rare in AutoShop)                              |

---

## Synchronous Connection Lifecycle

Basic pattern from the [Lettuce quick start](https://redis.io/docs/latest/develop/clients/lettuce/):

```java
import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisURI;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.sync.RedisCommands;

RedisURI uri = RedisURI.Builder
    .redis("localhost", 6379)
    .withPassword("secret".toCharArray())  // optional
    .build();

RedisClient client = RedisClient.create(uri);
try(
StatefulRedisConnection<String, String> connection = client.connect()){
RedisCommands<String, String> commands = connection.sync();
    commands.

set("foo","bar");

String value = commands.get("foo");
}
    client.

shutdown();
```

**Lifecycle rules:**

- One `RedisClient` per application (expensive to create)
- Connections are thread-safe — share across threads
- Always `connection.close()` and `client.shutdown()` on application stop
- In Spring, `LettuceConnectionFactory` manages this lifecycle — prefer it over manual clients

---

## Asynchronous API

```java
StatefulRedisConnection<String, String> connection = client.connect();
RedisAsyncCommands<String, String> async = connection.async();

RedisFuture<String> future = async.set("key", "value");
future.

thenAccept(result ->{ /* handle */ });
```

Use when building non-blocking pipelines without Spring's reactive stack.

---

## Reactive API

```java
StatefulRedisConnection<String, String> connection = client.connect();
RedisReactiveCommands<String, String> reactive = connection.reactive();

Mono<String> value = reactive.get("key");
```

Pairs with Project Reactor (`Mono`/`Flux`). Spring Boot provides `ReactiveRedisTemplate` when using
the starter in a reactive application.

---

## Connection Pooling

Lettuce connections are **thread-safe by default**; one shared connection is sufficient for most
workloads. Enable pooling only when profiling shows contention.

### Spring Boot path (preferred)

```properties
spring.data.redis.lettuce.pool.enabled=true
spring.data.redis.lettuce.pool.max-active=8
```

Requires `commons-pool2` on the classpath.

### Manual Spring bean

```java

@Bean
LettuceConnectionFactory redisConnectionFactory() {
  GenericObjectPoolConfig<?> poolConfig = new GenericObjectPoolConfig<>();
  poolConfig.setMaxTotal(8);
  poolConfig.setMaxIdle(8);

  LettucePoolingClientConfiguration clientConfig = LettucePoolingClientConfiguration.builder()
      .poolConfig(poolConfig)
      .commandTimeout(Duration.ofSeconds(2))
      .shutdownTimeout(Duration.ofMillis(100))
      .build();

  RedisStandaloneConfiguration server = new RedisStandaloneConfiguration("localhost", 6379);
  return new LettuceConnectionFactory(server, clientConfig);
}
```

### Raw Lettuce pool (outside Spring)

Use `ConnectionPoolSupport` with Apache Commons Pool2, or `AsyncConnectionPoolSupport` for
async/non-blocking pools.
See [Lettuce pooling guide](https://redis.github.io/lettuce/advanced-usage/connection-pooling/).

**Warning:** blocking pools in async/reactive code can deadlock the event loop.

---

## Cluster, Sentinel, SSL

### Via Spring Boot customizer

```java

@Bean
LettuceClientConfigurationBuilderCustomizer lettuceCustomizer() {
  return builder -> builder
      .useSsl()
      .and()
      .commandTimeout(Duration.ofSeconds(5));
}
```

### Topology beans (replace auto-config)

```java

@Bean
RedisClusterConfiguration clusterConfig() {
  RedisClusterConfiguration config = new RedisClusterConfiguration();
  config.clusterNode("redis-node-1", 6379);
  config.clusterNode("redis-node-2", 6379);
  return config;
}

@Bean
LettuceConnectionFactory lettuceConnectionFactory(RedisClusterConfiguration clusterConfig) {
  return new LettuceConnectionFactory(clusterConfig);
}
```

For Sentinel, use `RedisSentinelConfiguration` with master name and sentinel nodes.

---

## RedisURI Builder Options

| Method                               | Purpose                        |
|--------------------------------------|--------------------------------|
| `RedisURI.Builder.redis(host, port)` | Standalone server              |
| `.withPassword(char[])`              | Authentication                 |
| `.withSsl(true)`                     | TLS connection                 |
| `.withDatabase(int)`                 | Select DB index (0–15 default) |
| `.withTimeout(Duration)`             | Connect timeout                |

Or parse a URL:

```java
RedisURI uri = RedisURI.create("redis://:password@host:6379/0");
```

---

## Production Checklist

From Redis.io [Production usage](https://redis.io/docs/latest/develop/clients/lettuce/) and Spring
Data Redis docs:

1. **Connection management** — let Spring manage `LettuceConnectionFactory`; avoid creating
   `RedisClient` per request
2. **Timeouts** — set command timeout (`spring.data.redis.timeout` or `LettuceClientConfiguration`)
3. **Passwords** — externalize via env vars; enable TLS in production
4. **Memory** — set TTL on all ephemeral keys; configure Redis `maxmemory` policy
5. **Monitoring** — expose health via Spring Actuator (`management.health.redis.enabled=true`)
6. **Failover** — use Sentinel or Cluster for HA; configure Lettuce auto-reconnect (enabled by
   default)
7. **Key naming** — consistent prefix scheme (`autoshop:...`) for operability
8. **Serialization** — explicit serializers; avoid Java default serialization

---

## Error Handling

Lettuce throws `RedisConnectionException` on connectivity failures and
`RedisCommandExecutionException` on command errors. Spring Data Redis translates these to
`DataAccessException` subclasses.

For non-critical caches in AutoShop, catch `RedisConnectionFailureException` at the service
boundary, log a warning, and fall back to the database source.

---

## Further Reading

- [Lettuce reference guide](https://redis.github.io/lettuce/)
- [Spring Data Redis documentation](https://docs.spring.io/spring-data/redis/reference/html/)
- [Spring Boot Redis auto-configuration](https://docs.spring.io/spring-boot/reference/data/nosql.html#data.nosql.redis)
