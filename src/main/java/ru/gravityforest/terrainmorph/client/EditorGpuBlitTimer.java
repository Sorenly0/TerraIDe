package ru.gravityforest.terrainmorph.client;

import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL33;

/** Optional asynchronous GL timestamps around the viewport composite only. */
public final class EditorGpuBlitTimer {
    private static final int SLOTS = 4;
    private static final int[] starts = new int[SLOTS];
    private static final int[] ends = new int[SLOTS];
    private static final boolean[] pending = new boolean[SLOTS];
    private static boolean initialized;
    private static boolean supported = true;
    private static boolean measuring;
    private static int cursor;
    private static double lastMs = -1;

    private EditorGpuBlitTimer() { }

    public static double lastMilliseconds() { return lastMs; }

    public static void begin() {
        if (!EditorRenderMetrics.isEnabled() || !supported || measuring) return;
        try {
            if (!GL.getCapabilities().OpenGL33) { supported = false; return; }
            if (!initialized) {
                initialized = true; // Allow cleanup after partial GL query allocation failure.
                for (int i = 0; i < SLOTS; i++) {
                    starts[i] = GL15.glGenQueries();
                    ends[i] = GL15.glGenQueries();
                }
            }
            poll();
            if (pending[cursor]) return; // Never block the render thread for a GPU query.
            GL33.glQueryCounter(starts[cursor], GL33.GL_TIMESTAMP);
            measuring = true;
        } catch (RuntimeException error) {
            supported = false;
            close();
        }
    }

    public static void end() {
        if (!measuring) return;
        try {
            GL33.glQueryCounter(ends[cursor], GL33.GL_TIMESTAMP);
            pending[cursor] = true;
            cursor = (cursor + 1) % SLOTS;
        } catch (RuntimeException error) {
            supported = false;
            close();
        } finally {
            measuring = false;
        }
    }

    private static void poll() {
        for (int i = 0; i < SLOTS; i++) {
            if (!pending[i] || GL15.glGetQueryObjecti(ends[i], GL15.GL_QUERY_RESULT_AVAILABLE) == 0) continue;
            long start = GL33.glGetQueryObjecti64(starts[i], GL15.GL_QUERY_RESULT);
            long end = GL33.glGetQueryObjecti64(ends[i], GL15.GL_QUERY_RESULT);
            lastMs = Math.max(0L, end - start) / 1_000_000.0;
            pending[i] = false;
        }
    }

    public static void close() {
        if (initialized) {
            for (int i = 0; i < SLOTS; i++) {
                if (starts[i] != 0) GL15.glDeleteQueries(starts[i]);
                if (ends[i] != 0) GL15.glDeleteQueries(ends[i]);
                starts[i] = ends[i] = 0;
                pending[i] = false;
            }
        }
        initialized = false;
        measuring = false;
        cursor = 0;
        lastMs = -1;
    }
}
