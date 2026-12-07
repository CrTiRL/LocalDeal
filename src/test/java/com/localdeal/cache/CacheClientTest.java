package com.localdeal.cache;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.localdeal.common.BusinessException;
import com.localdeal.port.CacheStore;
import java.time.*;
import java.util.concurrent.*;
import java.util.function.Supplier;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CacheClientTest {
  @Mock CacheStore store;
  @Mock Executor executor;
  @Mock Supplier<String> loader;
  ObjectMapper json = new ObjectMapper().findAndRegisterModules();
  CacheClient cache;

  @BeforeEach
  void setup() {
    cache = new CacheClient(store, json, executor);
  }

  String entry(String value, long seconds) throws Exception {
    return json.writeValueAsString(
        new LogicalExpireData<>(value, Instant.now().plusSeconds(seconds)));
  }

  @Test
  void freshLogicalCacheAvoidsDatabase() throws Exception {
    when(store.get("k")).thenReturn(entry("fresh", 60));
    assertEquals("fresh", cache.logical("k", String.class, Duration.ofMinutes(1), loader));
    verifyNoInteractions(loader, executor);
  }

  @Test
  void staleValueReturnsImmediatelyAndRebuildsOnlyInExecutor() throws Exception {
    when(store.get("k")).thenReturn(entry("old", -60));
    when(store.lock(eq("lock:k"), anyString(), any())).thenReturn(true);
    assertEquals("old", cache.logical("k", String.class, Duration.ofMinutes(1), loader));
    verifyNoInteractions(loader);
    ArgumentCaptor<Runnable> task = ArgumentCaptor.forClass(Runnable.class);
    verify(executor).execute(task.capture());
    when(loader.get()).thenReturn("new");
    task.getValue().run();
    verify(store).put(eq("k"), contains("new"), isNull());
    verify(store).unlock(eq("lock:k"), anyString());
  }

  @Test
  void lockLoserReturnsStaleWithoutAnotherRebuild() throws Exception {
    when(store.get("k")).thenReturn(entry("old", -60));
    assertEquals("old", cache.logical("k", String.class, Duration.ofMinutes(1), loader));
    verifyNoInteractions(loader, executor);
  }

  @Test
  void nullMarkerStopsPenetration() {
    when(store.get("k")).thenReturn("");
    assertNull(cache.logical("k", String.class, Duration.ofMinutes(1), loader));
    verifyNoInteractions(loader);
  }

  @Test
  void missingDatabaseRowGetsShortPhysicalTtl() {
    when(store.lock(eq("lock:k"), anyString(), any())).thenReturn(true);
    assertNull(cache.logical("k", String.class, Duration.ofMinutes(1), loader));
    verify(store).put("k", "", Duration.ofSeconds(30));
    verify(store).unlock(eq("lock:k"), anyString());
  }

  @Test
  void coldCacheWritesLogicalEnvelopeWithoutPhysicalExpiry() {
    when(store.lock(eq("lock:k"), anyString(), any())).thenReturn(true);
    when(loader.get()).thenReturn("loaded");
    assertEquals("loaded", cache.logical("k", String.class, Duration.ofMinutes(1), loader));
    verify(store).put(eq("k"), contains("expireTime"), isNull());
  }

  @Test
  void coldCacheContentionFailsFastWithoutHittingDatabase() {
    assertThrows(
        BusinessException.class,
        () -> cache.logical("k", String.class, Duration.ofMinutes(1), loader));
    verifyNoInteractions(loader);
  }

  @Test
  void doubleCheckUsesOtherBuildersValue() throws Exception {
    when(store.get("k")).thenReturn(null, entry("raced", 60));
    when(store.lock(eq("lock:k"), anyString(), any())).thenReturn(true);
    assertEquals("raced", cache.logical("k", String.class, Duration.ofMinutes(1), loader));
    verifyNoInteractions(loader);
  }

  @Test
  void rejectedTaskReleasesMutexAndReturnsStale() throws Exception {
    when(store.get("k")).thenReturn(entry("old", -60));
    when(store.lock(anyString(), anyString(), any())).thenReturn(true);
    doThrow(new RejectedExecutionException()).when(executor).execute(any());
    assertEquals("old", cache.logical("k", String.class, Duration.ofMinutes(1), loader));
    verify(store).unlock(eq("lock:k"), anyString());
  }

  @Test
  void failedAsyncLoaderReleasesMutex() throws Exception {
    when(store.get("k")).thenReturn(entry("old", -60));
    when(store.lock(anyString(), anyString(), any())).thenReturn(true);
    cache.logical("k", String.class, Duration.ofMinutes(1), loader);
    ArgumentCaptor<Runnable> task = ArgumentCaptor.forClass(Runnable.class);
    verify(executor).execute(task.capture());
    when(loader.get()).thenThrow(new IllegalStateException("database offline"));
    assertDoesNotThrow(() -> task.getValue().run());
    verify(store).unlock(eq("lock:k"), anyString());
    verify(store, never()).put(anyString(), anyString(), any());
  }

  @Test
  void regularCacheAddsBoundedTtlJitter() {
    cache.putWithJitter("k", "v", Duration.ofSeconds(100));
    ArgumentCaptor<Duration> ttl = ArgumentCaptor.forClass(Duration.class);
    verify(store).put(eq("k"), eq("\"v\""), ttl.capture());
    assertTrue(ttl.getValue().toSeconds() >= 101 && ttl.getValue().toSeconds() <= 130);
  }
}
