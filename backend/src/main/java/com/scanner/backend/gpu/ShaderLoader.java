package com.scanner.backend.gpu;

import org.lwjgl.opengl.GL20;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * Utility to load, compile, and link GLSL shader programs from resource files.
 */
public final class ShaderLoader {
    private static final Logger LOGGER = Logger.getLogger(ShaderLoader.class.getName());

    private ShaderLoader() {}

    /**
     * Loads, compiles, and links a vertex and fragment shader into a GL program.
     *
     * @param vertResourcePath Path to vertex shader resource (e.g. "/shaders/passthrough.vert")
     * @param fragResourcePath Path to fragment shader resource (e.g. "/shaders/grayscale.frag")
     * @return Program ID, or 0 if failed
     */
    public static int createProgram(String vertResourcePath, String fragResourcePath) {
        String vertSource = loadResource(vertResourcePath);
        String fragSource = loadResource(fragResourcePath);

        if (vertSource == null || fragSource == null) {
            LOGGER.severe("Failed to read shader sources: " + vertResourcePath + ", " + fragResourcePath);
            return 0;
        }

        int vertShader = compileShader(GL20.GL_VERTEX_SHADER, vertSource, vertResourcePath);
        if (vertShader == 0) return 0;

        int fragShader = compileShader(GL20.GL_FRAGMENT_SHADER, fragSource, fragResourcePath);
        if (fragShader == 0) {
            GL20.glDeleteShader(vertShader);
            return 0;
        }

        int program = GL20.glCreateProgram();
        GL20.glAttachShader(program, vertShader);
        GL20.glAttachShader(program, fragShader);
        GL20.glLinkProgram(program);

        int linked = GL20.glGetProgrami(program, GL20.GL_LINK_STATUS);
        if (linked == 0) {
            String log = GL20.glGetProgramInfoLog(program);
            LOGGER.severe("Shader program link failed for [" + fragResourcePath + "]: " + log);
            GL20.glDeleteProgram(program);
            program = 0;
        }

        // Flag intermediate shaders for deletion once detached
        GL20.glDeleteShader(vertShader);
        GL20.glDeleteShader(fragShader);

        return program;
    }

    private static int compileShader(int type, String source, String name) {
        int shader = GL20.glCreateShader(type);
        GL20.glShaderSource(shader, source);
        GL20.glCompileShader(shader);

        int compiled = GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS);
        if (compiled == 0) {
            String log = GL20.glGetShaderInfoLog(shader);
            LOGGER.severe("Shader compilation failed for [" + name + "]: " + log);
            GL20.glDeleteShader(shader);
            return 0;
        }
        return shader;
    }

    private static String loadResource(String path) {
        try (InputStream in = ShaderLoader.class.getResourceAsStream(path)) {
            if (in == null) {
                // Try without leading slash or with leading slash
                String alt = path.startsWith("/") ? path.substring(1) : "/" + path;
                try (InputStream inAlt = ShaderLoader.class.getResourceAsStream(alt)) {
                    if (inAlt == null) return null;
                    return new BufferedReader(new InputStreamReader(inAlt, StandardCharsets.UTF_8))
                            .lines().collect(Collectors.joining("\n"));
                }
            }
            return new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .lines().collect(Collectors.joining("\n"));
        } catch (Exception e) {
            LOGGER.severe("Exception reading resource " + path + ": " + e.getMessage());
            return null;
        }
    }
}
