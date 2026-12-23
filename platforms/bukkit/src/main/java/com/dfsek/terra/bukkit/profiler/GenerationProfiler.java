package com.dfsek.terra.bukkit.profiler;

import java.util.Map;

import com.dfsek.terra.api.config.ConfigPack;
import com.dfsek.terra.api.profiler.Profiler;
import com.dfsek.terra.api.profiler.Timings;

/**
 * The profiler of Terra (/terraprofiler) that also tells a listener what is measured. Without a
 * listener nothing changes.
 */
public final class GenerationProfiler implements Profiler {
  private final Profiler terra;
  private volatile Listener listener;

  public GenerationProfiler(Profiler terra) {
    this.terra = terra;
  }

  public interface Listener {
    void push(String frame);

    void pop(String frame);

    boolean recording();

    /** Terrain or features of a chunk are done. */
    void chunk(boolean terrain, ConfigPack pack, int chunkX, int chunkZ, long seed, long nanos);
  }

  /** Tells this listener what is measured from now on; null for nobody. */
  public void listen(Listener listener) {
    this.listener = listener;
  }

  /** 0 when nobody is recording. */
  public long chunkStart() {
    Listener current = listener;
    return current != null && current.recording() ? System.nanoTime() : 0;
  }

  public void chunkEnd(long start, boolean terrain, ConfigPack pack, int chunkX, int chunkZ, long seed) {
    if (start == 0) return;
    long nanos = System.nanoTime() - start;
    Listener current = listener;
    if (current != null) current.chunk(terrain, pack, chunkX, chunkZ, seed, nanos);
  }

  @Override
  public void push(String frame) {
    terra.push(frame);
    Listener current = listener;
    if (current != null) current.push(frame);
  }

  @Override
  public void pop(String frame) {
    Listener current = listener;
    if (current != null) current.pop(frame);
    terra.pop(frame);
  }

  @Override
  public void start() {
    terra.start();
  }

  @Override
  public void stop() {
    terra.stop();
  }

  @Override
  public void reset() {
    terra.reset();
  }

  @Override
  public Map<String, Timings> getTimings() {
    return terra.getTimings();
  }
}
