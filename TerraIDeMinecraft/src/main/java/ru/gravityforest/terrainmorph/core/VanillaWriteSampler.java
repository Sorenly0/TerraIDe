package ru.gravityforest.terrainmorph.core;

/**
 * Low-overhead statistical profiler for the normal Minecraft block writer.
 * Timer reads happen only once per 64 writes; every call counts toward the
 * extrapolated cost. Includes synchronous lighting and listener work performed
 * by setBlockState, not the later network flush or render on the client.
 */
public final class VanillaWriteSampler {
    private static final int SAMPLE_MASK = 63;
    private long attempts;
    private long sampledTimeNs;
    private int samples;

    /** Call once immediately before every write attempt. */
    public boolean shouldSampleWrite() {
        return (attempts++ & SAMPLE_MASK) == 0;
    }
    /** Call after the sampled write, even if that write threw an exception. */
    public void recordSample(long nanos) {
        sampledTimeNs += Math.max(0L,nanos);
        samples++;
    }
    public long attempts() { return attempts; }
    public int samples() { return samples; }
    public long sampledTotalNanos() { return sampledTimeNs; }
    public long estimatedNanos() {
        return samples==0 ? 0L : Math.round((double) sampledTimeNs * attempts / samples);
    }
}
