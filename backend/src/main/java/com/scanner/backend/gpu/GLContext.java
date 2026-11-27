package com.scanner.backend.gpu;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWErrorCallback;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;

import java.nio.FloatBuffer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Manages an invisible offscreen GLFW window and OpenGL context for GPU accelerated processing.
 * If OpenGL fails to initialize on any platform, gracefully flags unavailability so the pipeline
 * falls back to CPU filtering without crashing.
 */
public class GLContext {
    private static final Logger LOGGER = Logger.getLogger(GLContext.class.getName());

    private long windowHandle = MemoryUtil.NULL;
    private boolean available = false;
    private int quadVao = 0;
    private int quadVbo = 0;

    public GLContext() {
        initContext();
    }

    private void initContext() {
        try {
            GLFWErrorCallback.create((error, description) ->
                    LOGGER.warning(String.format("GLFW warning [%d]: %s", error, GLFWErrorCallback.getDescription(description)))
            ).set();

            if (!GLFW.glfwInit()) {
                LOGGER.warning("GLFW initialization returned false. OpenGL GPU pipeline disabled.");
                available = false;
                return;
            }

            // Hidden window hints
            GLFW.glfwDefaultWindowHints();
            GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
            GLFW.glfwWindowHint(GLFW.GLFW_RESIZABLE, GLFW.GLFW_FALSE);
            GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MAJOR, 3);
            GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MINOR, 3);
            GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_PROFILE, GLFW.GLFW_OPENGL_CORE_PROFILE);
            GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_FORWARD_COMPAT, GLFW.GLFW_TRUE);

            windowHandle = GLFW.glfwCreateWindow(1, 1, "DocScanner_OffscreenGL", MemoryUtil.NULL, MemoryUtil.NULL);

            if (windowHandle == MemoryUtil.NULL) {
                // Fallback attempt: compatibility profile
                LOGGER.info("Core 3.3 offscreen window creation failed; trying compatibility fallback...");
                GLFW.glfwDefaultWindowHints();
                GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
                windowHandle = GLFW.glfwCreateWindow(1, 1, "DocScanner_OffscreenGL_Fallback", MemoryUtil.NULL, MemoryUtil.NULL);
            }

            if (windowHandle == MemoryUtil.NULL) {
                LOGGER.warning("Could not create offscreen OpenGL window. GPU filters disabled, falling back to CPU.");
                available = false;
                return;
            }

            GLFW.glfwMakeContextCurrent(windowHandle);
            GL.createCapabilities();

            initQuadGeometry();
            available = true;
            LOGGER.info("OpenGL GPU acceleration successfully initialized on device: " +
                    GL11.glGetString(GL11.GL_RENDERER) + " (" + GL11.glGetString(GL11.GL_VERSION) + ")");
        } catch (Throwable t) {
            LOGGER.log(Level.WARNING, "OpenGL initialization failed on this platform. Falling back to OpenCV CPU filters.", t);
            available = false;
            cleanup();
        }
    }

    private void initQuadGeometry() {
        // Fullscreen quad:
        // Position (x, y) [-1, 1], TexCoord (u, v) [0, 1]
        // Note: pos y=-1.0 (FBO bottom row 0) maps to v=0.0 (image top row 0) so glReadPixels reads top-to-bottom.
        float[] quadVertices = {
                // Pos        // TexCoord
                -1.0f,  1.0f, 0.0f, 1.0f,
                -1.0f, -1.0f, 0.0f, 0.0f,
                 1.0f, -1.0f, 1.0f, 0.0f,

                -1.0f,  1.0f, 0.0f, 1.0f,
                 1.0f, -1.0f, 1.0f, 0.0f,
                 1.0f,  1.0f, 1.0f, 1.0f
        };

        quadVao = GL30.glGenVertexArrays();
        quadVbo = GL15.glGenBuffers();

        GL30.glBindVertexArray(quadVao);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, quadVbo);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, quadVertices, GL15.GL_STATIC_DRAW);

        // Position attribute (layout location 0)
        GL20.glVertexAttribPointer(0, 2, GL11.GL_FLOAT, false, 4 * Float.BYTES, 0);
        GL20.glEnableVertexAttribArray(0);

        // TexCoord attribute (layout location 1)
        GL20.glVertexAttribPointer(1, 2, GL11.GL_FLOAT, false, 4 * Float.BYTES, 2 * Float.BYTES);
        GL20.glEnableVertexAttribArray(1);

        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
        GL30.glBindVertexArray(0);
    }

    public synchronized void makeCurrent() {
        if (available && windowHandle != MemoryUtil.NULL) {
            GLFW.glfwMakeContextCurrent(windowHandle);
        }
    }

    public void renderQuad() {
        if (!available || quadVao == 0) return;
        GL30.glBindVertexArray(quadVao);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
        GL30.glBindVertexArray(0);
    }

    public boolean isAvailable() {
        return available;
    }

    public synchronized void cleanup() {
        if (quadVbo != 0) {
            GL15.glDeleteBuffers(quadVbo);
            quadVbo = 0;
        }
        if (quadVao != 0) {
            GL30.glDeleteVertexArrays(quadVao);
            quadVao = 0;
        }
        if (windowHandle != MemoryUtil.NULL) {
            GLFW.glfwDestroyWindow(windowHandle);
            windowHandle = MemoryUtil.NULL;
        }
        available = false;
    }
}
