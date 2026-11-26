package ru.gravityforest.terrainmorph.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.texture.GlTexture;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class EditorWorldViewportTarget {
    private static final Logger LOGGER = LoggerFactory.getLogger("TerraIDE viewport");
    private static SimpleFramebuffer worldTarget;
    private static Framebuffer mainTarget;
    // Use the physical size of the middle editor pane from the first rendered frame.
    // Fall back to the vanilla framebuffer if the world renderer bypasses our target.
    private static boolean enabled = false;
    private static boolean rendering;
    private static boolean frameReady;
    private static int renderWidth;
    private static int renderHeight;
    private static double targetAspectCorrection = 1.0;
    private static int routedFramebufferCalls;
    private static int outputX;
    private static int outputY;
    private static int outputWidth;
    private static int outputHeight;
    private static float renderScale = 1.0f;
    private static int copyReadFbo;
    private static int copyDrawFbo;
    private static int attachedSourceId = -1;
    private static int attachedDestinationId = -1;
    private static int loggedWidth;
    private static int loggedHeight;

    private EditorWorldViewportTarget() { }

    public static boolean isEnabled() { return enabled; }

    public static boolean useViewportGeometry() {
        return enabled && (rendering || frameReady);
    }

    public static boolean isRendering() { return rendering; }

    public static Framebuffer currentWorldTarget() {
        if (!rendering || worldTarget == null) return null;
        routedFramebufferCalls++;
        return worldTarget;
    }

    public static int qualityPercent() { return Math.round(renderScale * 100f); }

    // Full-quality by default; lower resolutions are opt-in for profiling
    // or for GPU-limited worlds. The GUI always remains native resolution.
    public static void cycleRenderScale() {
        if (rendering) return;
        renderScale = EditorViewportResolution.nextScale(renderScale);
        frameReady = false;
    }

    public static int width() { return frameReady ? renderWidth : 0; }
    public static int height() { return frameReady ? renderHeight : 0; }
    // The debug overlay reads the allocated color attachment, not an assumed
    // resolution or the dimensions of the GLFW display window.
    public static int actualColorWidth() {
        return frameReady && worldTarget != null && worldTarget.getColorAttachment() != null
                ? worldTarget.getColorAttachment().getWidth(0) : 0;
    }

    public static int actualColorHeight() {
        return frameReady && worldTarget != null && worldTarget.getColorAttachment() != null
                ? worldTarget.getColorAttachment().getHeight(0) : 0;
    }
    // The projection is queried during the world pass as well as between frames.
    public static int renderTargetWidth() { return renderWidth; }
    public static int renderTargetHeight() { return renderHeight; }

    public static String debugDimensions() {
        return renderWidth > 0 && renderHeight > 0
                ? renderWidth + "x" + renderHeight + " (" + qualityPercent() + "%)"
                : "waiting for first GPU frame";
    }

    // During a GPU sub-viewport frame, window framebuffer size queries must match
    // the actual attachment, not the physical window; outside that phase they
    // retain their vanilla values (GUI input and layout remain untouched).
    public static int renderingWidth() { return rendering ? renderWidth : 0; }
    public static int renderingHeight() { return rendering ? renderHeight : 0; }
    public static float aspectCorrection() { return (float) targetAspectCorrection; }

    public static void setEnabled(MinecraftClient client, boolean requested) {
        if (rendering) return;
        enabled = requested;
        frameReady = false;
        if (!enabled) release(client);
    }

    public static boolean begin(MinecraftClient client) {
        if (!enabled || rendering || !(client.currentScreen instanceof TerrainMorphScreen)
                || client.world == null) return false;

        int guiWidth = client.getWindow().getScaledWidth();
        int guiHeight = client.getWindow().getScaledHeight();
        int pixelWidth = client.getWindow().getFramebufferWidth();
        int pixelHeight = client.getWindow().getFramebufferHeight();
        if (guiWidth < 1 || guiHeight < 1 || pixelWidth < 1 || pixelHeight < 1) return false;

        EditorViewport.PixelArea area = EditorViewport.pixelArea(guiWidth, guiHeight, pixelWidth, pixelHeight);
        if (area.width() < 64 || area.height() < 64) return false;
        targetAspectCorrection = EditorViewport.physicalAspectCorrection(
                guiWidth, guiHeight, pixelWidth, pixelHeight);
        Framebuffer original = client.getFramebuffer();
        if (original == null || original.getColorAttachment() == null) return false;

        int requestedWidth = EditorViewportResolution.scaled(area.width(), renderScale);
        int requestedHeight = EditorViewportResolution.scaled(area.height(), renderScale);
        if (worldTarget == null || renderWidth != requestedWidth || renderHeight != requestedHeight) {
            if (worldTarget != null) {
                worldTarget.delete();
                EditorResourceMetrics.targetDeleted();
                worldTarget = null;
            }
            attachedSourceId = -1;
            try {
                worldTarget = new SimpleFramebuffer("terraide_editor_world", requestedWidth, requestedHeight, true);
                EditorResourceMetrics.targetCreated(requestedWidth, requestedHeight);
                renderWidth = requestedWidth;
                renderHeight = requestedHeight;
                if (renderWidth != loggedWidth || renderHeight != loggedHeight) {
                    LOGGER.info("3D viewport render target: {}x{} (window {}x{}, {}% of original pixels)",
                            renderWidth, renderHeight, pixelWidth, pixelHeight,
                            Math.round(100.0 * renderWidth * renderHeight / (pixelWidth * (double) pixelHeight)));
                    loggedWidth = renderWidth;
                    loggedHeight = renderHeight;
                }
            } catch (RuntimeException failure) {
                failClosed("Failed to allocate the viewport framebuffer", failure);
                return false;
            }
        }
        if (worldTarget.getColorAttachment() == null || worldTarget.getDepthAttachment() == null) {
            failClosed("Viewport attachments are missing", new IllegalStateException("Missing GPU attachment"));
            return false;
        }

        mainTarget = original;
        outputX = area.left();
        outputY = pixelHeight - area.bottom();
        outputWidth = area.width();
        outputHeight = area.height();
        routedFramebufferCalls = 0;
        frameReady = false;
        try {
            RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(
                    worldTarget.getColorAttachment(), 0xFF000000, worldTarget.getDepthAttachment(), 1.0);
            rendering = true;
            return true;
        } catch (RuntimeException failure) {
            failClosed("Failed to clear the viewport framebuffer", failure);
            return false;
        }
    }

    public static void finish() {
        if (!rendering) return;
        rendering = false;
        try {
            // Some world passes use explicit frame-graph targets. Do not copy an empty
            // texture over the working viewport if Minecraft never requested ours.
            if (routedFramebufferCalls == 0) {
                enabled = false;
                LOGGER.warn("World rendering did not request the editor framebuffer; using vanilla rendering. Press F8 to retry.");
                return;
            }
            if (mainTarget != null && mainTarget.getColorAttachment() != null
                    && worldTarget != null && worldTarget.getColorAttachment() != null) {
                // Minecraft's OpenGL copyTextureToTexture incorrectly interprets the width
                // and height as absolute destination corner coordinates when destination
                // offsets are nonzero. In a three-pane editor it shrinks the output by
                // exactly the left sidebar width, leaving a large black stripe.
                // Use an explicit, exact rectangle-to-rectangle OpenGL blit instead.
                copyViewportToWindow();
                frameReady = true;
            }
        } catch (RuntimeException failure) {
            failClosed("Failed to composite the viewport framebuffer", failure);
        } finally {
            mainTarget = null;
        }
    }

    private static void copyViewportToWindow() {
        if (!(worldTarget.getColorAttachment() instanceof GlTexture source)
                || !(mainTarget.getColorAttachment() instanceof GlTexture destination)) {
            throw new IllegalStateException("TerraIDE GPU viewport requires the OpenGL renderer");
        }
        if (outputX < 0 || outputY < 0 || renderWidth < 1 || renderHeight < 1
                || outputWidth < 1 || outputHeight < 1
                || outputX + outputWidth > mainTarget.getColorAttachment().getWidth(0)
                || outputY + outputHeight > mainTarget.getColorAttachment().getHeight(0)) {
            throw new IllegalStateException("GPU viewport extends beyond the main framebuffer");
        }
        long copyStartNanos = EditorRenderMetrics.isEnabled() ? System.nanoTime() : 0L;
        int previousReadFbo = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int previousDrawFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        try {
            if (copyReadFbo == 0) {
                copyReadFbo = GL30.glGenFramebuffers();
                EditorResourceMetrics.auxiliaryFboCreated();
            }
            if (copyDrawFbo == 0) {
                copyDrawFbo = GL30.glGenFramebuffers();
                EditorResourceMetrics.auxiliaryFboCreated();
            }

            int sourceId = source.getGlId();
            int destinationId = destination.getGlId();
            boolean sourceChanged = sourceId != attachedSourceId;
            boolean destinationChanged = destinationId != attachedDestinationId;
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, copyReadFbo);
            if (sourceChanged) {
                GL30.glFramebufferTexture2D(GL30.GL_READ_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0,
                        GL11.GL_TEXTURE_2D, sourceId, 0);
                GL11.glReadBuffer(GL30.GL_COLOR_ATTACHMENT0);
                if (GL30.glCheckFramebufferStatus(GL30.GL_READ_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE) {
                    throw new IllegalStateException("Viewport read framebuffer incomplete");
                }
                attachedSourceId = sourceId;
            }
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, copyDrawFbo);
            if (destinationChanged) {
                GL30.glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0,
                        GL11.GL_TEXTURE_2D, destinationId, 0);
                GL11.glDrawBuffer(GL30.GL_COLOR_ATTACHMENT0);
                if (GL30.glCheckFramebufferStatus(GL30.GL_DRAW_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE) {
                    throw new IllegalStateException("Viewport draw framebuffer incomplete");
                }
                attachedDestinationId = destinationId;
            }
            // OpenGL uses bottom-left coordinates. outputY was converted from
            // the editor's top-left physical pixel geometry during begin().
            EditorGpuBlitTimer.begin();
            try {
                GL30.glBlitFramebuffer(0, 0, renderWidth, renderHeight,
                        outputX, outputY, outputX + outputWidth, outputY + outputHeight,
                        GL11.GL_COLOR_BUFFER_BIT,
                        renderScale >= 0.99f ? GL11.GL_NEAREST : GL11.GL_LINEAR);
            } finally {
                EditorGpuBlitTimer.end();
            }
        } finally {
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, previousReadFbo);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, previousDrawFbo);
            if (copyStartNanos != 0L) EditorRenderMetrics.recordCopy(System.nanoTime() - copyStartNanos);
        }
    }

    private static void failClosed(String message, RuntimeException failure) {
        LOGGER.error(message + "; switching to vanilla rendering", failure);
        enabled = false;
        rendering = false;
        frameReady = false;
        mainTarget = null;
        // A failed composite must not leave colour/depth textures and auxiliary
        // OpenGL FBOs resident until the player closes the editor.
        release(null);
    }

    public static void release(MinecraftClient client) {
        rendering = false;
        frameReady = false;
        routedFramebufferCalls = 0;
        mainTarget = null;
        if (worldTarget != null) {
            try { worldTarget.delete(); }
            finally { EditorResourceMetrics.targetDeleted(); worldTarget = null; }
        }
        if (copyReadFbo != 0) {
            GL30.glDeleteFramebuffers(copyReadFbo);
            EditorResourceMetrics.auxiliaryFboDeleted();
            copyReadFbo = 0;
        }
        if (copyDrawFbo != 0) {
            GL30.glDeleteFramebuffers(copyDrawFbo);
            EditorResourceMetrics.auxiliaryFboDeleted();
            copyDrawFbo = 0;
        }
        EditorGpuBlitTimer.close();
        attachedSourceId = -1;
        attachedDestinationId = -1;
        renderWidth = 0;
        renderHeight = 0;
        targetAspectCorrection = 1.0;
    }
}
