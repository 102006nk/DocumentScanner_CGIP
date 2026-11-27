package com.scanner.backend.gpu;

import com.scanner.backend.filters.BlackWhiteFilter;
import com.scanner.backend.filters.Filter;
import com.scanner.backend.filters.GrayscaleFilter;
import com.scanner.backend.filters.MagicColorFilter;
import com.scanner.backend.filters.NoiseStainRemovalFilter;
import com.scanner.backend.filters.ShadowRemovalFilter;
import com.scanner.backend.model.FilterMode;
import com.scanner.backend.util.OpenCvLoader;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.opencv.core.CvType;
import org.opencv.core.Mat;
import org.opencv.imgproc.Imgproc;

import java.nio.ByteBuffer;
import java.util.EnumMap;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Offscreen GPU filter engine executing GLSL shaders inside an FBO.
 * Renders filtered output to texture, reads pixels back into an OpenCV Mat,
 * and transparently falls back to CPU OpenCV filters if GPU processing is unavailable.
 */
public class GLFilterEngine {
    private static final Logger LOGGER = Logger.getLogger(GLFilterEngine.class.getName());

    static {
        OpenCvLoader.init();
    }

    private final GLContext glContext;
    private final Map<FilterMode, Filter> cpuFallbackMap = new EnumMap<>(FilterMode.class);
    private final Map<FilterMode, Integer> programMap = new EnumMap<>(FilterMode.class);

    private int fboId = 0;
    private boolean initialized = false;

    public GLFilterEngine() {
        this(new GLContext());
    }

    public GLFilterEngine(GLContext glContext) {
        this.glContext = glContext;
        initCpuFallbacks();
        if (glContext.isAvailable()) {
            initGpuPrograms();
        }
    }

    private void initCpuFallbacks() {
        cpuFallbackMap.put(FilterMode.GRAYSCALE, new GrayscaleFilter());
        cpuFallbackMap.put(FilterMode.BLACK_WHITE, new BlackWhiteFilter());
        cpuFallbackMap.put(FilterMode.MAGIC_COLOR, new MagicColorFilter());
        cpuFallbackMap.put(FilterMode.SHADOW_REMOVAL, new ShadowRemovalFilter());
        cpuFallbackMap.put(FilterMode.NOISE_REMOVAL, new NoiseStainRemovalFilter());
    }

    private void initGpuPrograms() {
        try {
            glContext.makeCurrent();

            // Load and compile shaders
            int grayProg = ShaderLoader.createProgram("/shaders/passthrough.vert", "/shaders/grayscale.frag");
            int threshProg = ShaderLoader.createProgram("/shaders/passthrough.vert", "/shaders/threshold.frag");
            int magicProg = ShaderLoader.createProgram("/shaders/passthrough.vert", "/shaders/magic.frag");
            int shadowProg = ShaderLoader.createProgram("/shaders/passthrough.vert", "/shaders/shadow.frag");

            if (grayProg != 0) programMap.put(FilterMode.GRAYSCALE, grayProg);
            if (threshProg != 0) programMap.put(FilterMode.BLACK_WHITE, threshProg);
            if (magicProg != 0) programMap.put(FilterMode.MAGIC_COLOR, magicProg);
            if (shadowProg != 0) programMap.put(FilterMode.SHADOW_REMOVAL, shadowProg);

            fboId = GL30.glGenFramebuffers();
            initialized = true;
            LOGGER.info("GLFilterEngine successfully compiled and linked all shader programs.");
        } catch (Throwable t) {
            LOGGER.log(Level.WARNING, "GPU shader initialization encountered an error; falling back to CPU filters.", t);
            initialized = false;
        }
    }

    /**
     * Checks whether GPU acceleration is available for the given filter mode.
     */
    public boolean isGpuAvailableFor(FilterMode mode) {
        return initialized && glContext.isAvailable() && programMap.containsKey(mode);
    }

    public boolean isGpuAvailable() {
        return initialized && glContext.isAvailable();
    }

    /**
     * Applies the requested filter mode to the input image.
     * Uses GPU acceleration if available, otherwise seamlessly falls back to CPU OpenCV filter.
     *
     * @param input Input BGR Mat
     * @param mode  Filter mode to apply
     * @return Filtered BGR Mat
     */
    public Mat applyFilter(Mat input, FilterMode mode) {
        if (input == null || input.empty() || mode == FilterMode.ORIGINAL) {
            Mat copy = new Mat();
            if (input != null && !input.empty()) {
                input.copyTo(copy);
            }
            return copy;
        }

        // Check if GPU can execute this filter
        if (isGpuAvailableFor(mode)) {
            try {
                return applyFilterGpu(input, mode);
            } catch (Throwable t) {
                LOGGER.log(Level.WARNING, "GPU execution failed for " + mode + "; using CPU fallback.", t);
            }
        }

        // CPU Fallback
        Filter cpuFilter = cpuFallbackMap.get(mode);
        if (cpuFilter != null) {
            return cpuFilter.apply(input);
        }

        Mat copy = new Mat();
        input.copyTo(copy);
        return copy;
    }

    private synchronized Mat applyFilterGpu(Mat input, FilterMode mode) {
        glContext.makeCurrent();

        int width = input.cols();
        int height = input.rows();

        // 1. Convert BGR to RGBA for OpenGL upload
        Mat rgba = new Mat();
        if (input.channels() == 3) {
            Imgproc.cvtColor(input, rgba, Imgproc.COLOR_BGR2RGBA);
        } else if (input.channels() == 1) {
            Imgproc.cvtColor(input, rgba, Imgproc.COLOR_GRAY2RGBA);
        } else {
            input.copyTo(rgba);
        }

        byte[] pixelData = new byte[width * height * 4];
        rgba.get(0, 0, pixelData);
        rgba.release();

        ByteBuffer uploadBuffer = BufferUtils.createByteBuffer(pixelData.length);
        uploadBuffer.put(pixelData);
        uploadBuffer.flip();

        // 2. Create input texture
        int inTexId = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, inTexId);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12_CLAMP_TO_EDGE());
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12_CLAMP_TO_EDGE());
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, width, height, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, uploadBuffer);

        // 3. Create output texture
        int outTexId = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, outTexId);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, width, height, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);

        // 4. Bind FBO and attach output texture
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fboId);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, outTexId, 0);

        if (GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE) {
            throw new RuntimeException("FBO incomplete status: " + GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER));
        }

        // 5. Render through shader
        int program = programMap.get(mode);
        GL20.glUseProgram(program);
        GL11.glViewport(0, 0, width, height);

        // Bind input texture unit 0
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, inTexId);
        int texUniform = GL20.glGetUniformLocation(program, "uTexture");
        if (texUniform >= 0) GL20.glUniform1i(texUniform, 0);

        int sizeUniform = GL20.glGetUniformLocation(program, "uTexelSize");
        if (sizeUniform >= 0) {
            GL20.glUniform2f(sizeUniform, 1.0f / width, 1.0f / height);
        }

        int cUniform = GL20.glGetUniformLocation(program, "uCConstant");
        if (cUniform >= 0) {
            GL20.glUniform1f(cUniform, 0.04f);
        }

        glContext.renderQuad();

        // 6. Read pixels back
        ByteBuffer readBuffer = BufferUtils.createByteBuffer(width * height * 4);
        GL11.glReadPixels(0, 0, width, height, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, readBuffer);

        byte[] outPixels = new byte[width * height * 4];
        readBuffer.get(outPixels);

        // 7. Unbind and clean up GPU resources
        GL20.glUseProgram(0);
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        GL11.glDeleteTextures(inTexId);
        GL11.glDeleteTextures(outTexId);

        // 8. Convert RGBA pixels back to BGR Mat
        Mat outRgba = new Mat(height, width, CvType.CV_8UC4);
        outRgba.put(0, 0, outPixels);

        Mat outBgr = new Mat();
        Imgproc.cvtColor(outRgba, outBgr, Imgproc.COLOR_RGBA2BGR);
        outRgba.release();

        return outBgr;
    }

    private static int GL12_CLAMP_TO_EDGE() {
        return 0x812F; // GL_CLAMP_TO_EDGE constant
    }

    public synchronized void cleanup() {
        if (fboId != 0) {
            GL30.glDeleteFramebuffers(fboId);
            fboId = 0;
        }
        for (int prog : programMap.values()) {
            if (prog != 0) GL20.glDeleteProgram(prog);
        }
        programMap.clear();
        glContext.cleanup();
        initialized = false;
    }
}
