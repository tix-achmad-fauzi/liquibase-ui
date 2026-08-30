---
name: spring-data-redis
description: Spring Data Redis and Lettuce integration for Spring Boot 4 — RedisTemplate, caching (@Cacheable), pub/sub, connection config, and testing. Use when implementing Redis integration, cache managers, distributed locks, rate limiting, pub/sub, session store, or Lettuce client configuration.
---

# Spring Data Redis Skill

Redis integration patterns for AutoShop's Spring Boot 4.0.1 + Vaadin monolith, using **Spring Data
Redis** as the primary abstraction and **Lettuce** as the default driver.

Official references:

- [Spring Data Redis](https://spring.io/projects/spring-data-redis)
- [Lettuce guide (Java)](https://redis.io/docs/latest/develop/clients/lettuce/)
- [Spring Boot — Working with NoSQL (Redis)](https://docs.spring.io/spring-boot/reference/data/nosql.html#data.nosql.redis)

Low-level Lettuce API details: [references/lettuce-client.md](references/lettuce-client.md).

## When to Use

| Need                                                     | Approach                                                     |
|----------------------------------------------------------|--------------------------------------------------------------|
| Cache hot reads (dashboard aggregates, permission sets)  | `@Cacheable` + `RedisCacheManager`                           |
| Cross-instance event broadcast (permission version bump) | Redis pub/sub via `RedisMessageListenerContainer`            |
| Ephemeral counters, rate limits, TTL keys                | `StringRedisTemplate` with explicit TTL                      |
| Structured object storage                                | Custom `RedisTemplate<String, Object>` with JSON serializers |
| Advanced pooling, reactive streams, geo-failover         | Raw Lettuce client — see reference doc                       |

AutoShop today has **no Redis dependency**. Add it only when a spec (PRD/TECH/PLAN) calls for
caching, pub/sub, or distributed coordination. A future fit: broadcasting permission-cache version
changes instead of relying solely on per-session version checks in `AccessControl`.

**Default rule:** prefer Spring Data Redis + Boot auto-config. Drop to raw Lettuce only for cases
documented in [references/lettuce-client.md](references/lettuce-client.md).

---

## Dependencies

Add to `pom.xml`:

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-data-redis</artifactId>
</dependency>
```

Lettuce is included transitively — **do not** add `io.lettuce:lettuce-core` manually unless
overriding the BOM version.

Optional — only when enabling Lettuce connection pooling:

```xml
<dependency>
    <groupId>org.apache.commons</groupId>
    <artifactId>commons-pool2</artifactId>
</dependency>
```

Lettuce connections are thread-safe; pooling is often unnecessary unless profiling shows contention.

---

## Configuration

Use the Spring Boot 4 property namespace **`spring.data.redis.*`** (not legacy `spring.redis.*`).

### application.properties (dev profile)

```properties
spring.data.redis.host=${REDIS_HOST:localhost}
spring.data.redis.port=${REDIS_PORT:6379}
spring.data.redis.password=${REDIS_PASSWORD:}
spring.data.redis.timeout=2s
```

Or a single URL (host/port/username/password properties are ignored when url is set):

```properties
spring.data.redis.url=redis://${REDIS_PASSWORD:}@${REDIS_HOST:localhost}:${REDIS_PORT:6379}
```

### .env.example placeholders

```bash
REDIS_HOST=localhost
REDIS_PORT=6379
REDIS_PASSWORD=
```

### Pooling (optional)

```properties
spring.data.redis.lettuce.pool.enabled=true
spring.data.redis.lettuce.pool.max-active=8
spring.data.redis.lettuce.pool.max-idle=8
spring.data.redis.lettuce.pool.min-idle=0
```

Requires `commons-pool2` on the classpath.

### Advanced customization

Register beans implementing `LettuceClientConfigurationBuilderCustomizer` or provide
`RedisStandaloneConfiguration` / `RedisSentinelConfiguration` / `RedisClusterConfiguration` to
override auto-config. Custom `@Bean` types replace defaults (except `RedisTemplate` which is
replaced only when the bean name is `redisTemplate`).

---

## Beans and Usage

Boot auto-configures `RedisConnectionFactory`, `StringRedisTemplate`, and a default
`RedisTemplate<Object, Object>` when the starter is present.

### Inject StringRedisTemplate (simple key-value)

```java
@Service
public class RateLimitService {

    private final StringRedisTemplate redis;

    public RateLimitService(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public boolean allow(String key, Duration window) {
        Boolean created = redis.opsForValue().setIfAbsent(key, "1", window);
        return Boolean.TRUE.equals(created);
    }
}
```

### Custom RedisTemplate with JSON values

Place in `com.imobil.autoshop.config.RedisConfig`:

```java
@Configuration
public class RedisConfig {

    @Bean
    RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory connectionFactory) {
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

        GenericJackson2JsonRedisSerializer json =
                new GenericJackson2JsonRedisSerializer(mapper);

        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(connectionFactory);
        template.setKeySerializer(new StringRedisSerializer());
        template.setHashKeySerializer(new StringRedisSerializer());
        template.setValueSerializer(json);
        template.setHashValueSerializer(json);
        template.afterPropertiesSet();
        return template;
    }
}
```

Use constructor injection everywhere — no field `@Autowired`.

---

## Caching

Enable on the application class or a `@Configuration`:

```java
@EnableCaching
```

Define cache names and TTL via `RedisCacheManager`:

```java
@Configuration
@EnableCaching
public class CacheConfig {

    @Bean
    RedisCacheManager cacheManager(RedisConnectionFactory connectionFactory) {
        RedisCacheConfiguration defaults = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(Duration.ofMinutes(10))
                .prefixCacheNameWith("autoshop:")
                .serializeKeysWith(
                        RedisSerializationContext.SerializationPair.fromSerializer(
                                new StringRedisSerializer()))
                .serializeValuesWith(
                        RedisSerializationContext.SerializationPair.fromSerializer(
                                new GenericJackson2JsonRedisSerializer()));

        return RedisCacheManager.builder(connectionFactory)
                .cacheDefaults(defaults)
                .withCacheConfiguration("permissions",
                        defaults.entryTtl(Duration.ofHours(1)))
                .build();
    }
}
```

Service usage:

```java
@Cacheable(value = "permissions", key = "#username")
public Set<String> loadPermissions(String username) { ... }

@CacheEvict(value = "permissions", allEntries = true)
public void invalidateAllPermissions() { ... }
```

### Key naming conventions

- Prefix all keys: `autoshop:{domain}:{...}`
- **Outlet-scoped data must include `outletId` in the cache key** — never cache tenant data without
  outlet isolation
- Permission broadcast keys: `autoshop:permissions:version`

---

## Pub/Sub

For cross-instance signals (e.g. permission version bump):

```java
@Configuration
public class RedisPubSubConfig {

    @Bean
    RedisMessageListenerContainer redisMessageListenerContainer(
            RedisConnectionFactory connectionFactory,
            MessageListener permissionInvalidationListener) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.addMessageListener(
                permissionInvalidationListener,
                new ChannelTopic("autoshop:permissions:invalidate"));
        return container;
    }
}
```

Listener:

```java
@Component
public class PermissionInvalidationListener implements MessageListener {

    @Override
    public void onMessage(Message message, byte[] pattern) {
        // Trigger AccessControl refresh or bump local version counter
    }
}
```

Publish from a service:

```java
redis.convertAndSend("autoshop:permissions:invalidate", payload);
```

Ensure the container shuts down gracefully — Spring manages the bean lifecycle.

---

## AutoShop Constraints

1. **Vaadin monolith** — no REST controllers for app features; Redis logic lives in `config/` and
   `service/`
2. **Constructor injection** — match existing service patterns
3. **Secrets externalized** — Redis password via env vars, not committed properties
4. **Outlet scoping** — cache keys and pub/sub payloads must respect multi-outlet tenancy
5. **Graceful degradation** — non-critical caches should fail open (log + fall back to DB) when
   Redis is unavailable
6. **Scheduled/webhook paths** — `DunningJob` and webhook handlers run without a Vaadin session;
   pass explicit IDs, do not rely on session-scoped beans in Redis listeners

---

## Testing

### Unit tests — mock the template

When verifying service logic only, mock `StringRedisTemplate` or `RedisTemplate` with Mockito.

### Slice test

```java
@DataRedisTest
class PermissionCacheServiceTest {

    @Autowired
    StringRedisTemplate redis;

    @MockitoBean
    PermissionCatalog permissionCatalog;

    // ...
}
```

Requires a running Redis instance or Testcontainers.

### Testcontainers (integration tests)

Follow the existing PostgreSQL/MinIO pattern in `*IT` tests:

```java
@Container
static GenericContainer<?> redis = new GenericContainer<>("redis:7-alpine")
        .withExposedPorts(6379);

@DynamicPropertySource
static void redisProperties(DynamicPropertyRegistry registry) {
    registry.add("spring.data.redis.host", redis::getHost);
    registry.add("spring.data.redis.port", () -> redis.getMappedPort(6379));
}
```

### Smoke test

```java
@Test
void redisSetGet() {
    redis.opsForValue().set("autoshop:health", "ok", Duration.ofSeconds(10));
    assertThat(redis.opsForValue().get("autoshop:health")).isEqualTo("ok");
}
```

---

## Pitfalls

1. **Pooling overkill** — Lettuce multiplexes one connection; add pooling only when measured
   necessary
2. **Missing TTL** — ephemeral keys without expiry leak memory
3. **Large values** — do not store media blobs or large PDFs in Redis; use MinIO
4. **Outlet isolation** — caching `Customer` lists without `outletId` in the key causes cross-tenant
   leaks
5. **Serialization mismatches** — changing serializer format invalidates existing keys; version
   cache names or flush on deploy
6. **Blocking in reactive paths** — do not call `RedisTemplate` sync methods inside WebFlux/Reactor
   pipelines
7. **Custom RedisTemplate bean name** — must be exactly `redisTemplate` to replace Boot's default
8. **Property namespace** — use `spring.data.redis.*` in Boot 4, not `spring.redis.*`

---

## Verification

1. Run `./mvnw test` — including any new `@DataRedisTest` or Testcontainers IT
2. Confirm Redis connects on startup (no connection refused in logs)
3. Verify cache hit/miss with logging or Redis CLI: `redis-cli KEYS 'autoshop:*'`
4. Confirm outlet-scoped cache keys include `outletId`
5. Test Redis-down behavior for non-critical caches (graceful fallback)

---

## Additional Resources

- [references/lettuce-client.md](references/lettuce-client.md) — sync/async/reactive Lettuce API,
  pooling, cluster/sentinel, production checklist
