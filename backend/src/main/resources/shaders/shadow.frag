#version 330 core
in vec2 TexCoord;
out vec4 FragColor;

uniform sampler2D uTexture;
uniform vec2 uTexelSize;

void main() {
    vec3 color = texture(uTexture, TexCoord).rgb;

    // Estimate background with broad sampling
    vec3 bgSum = vec3(0.0);
    int stepSize = 4;
    float count = 0.0;
    for (int y = -2; y <= 2; y++) {
        for (int x = -2; x <= 2; x++) {
            vec2 offset = vec2(float(x * stepSize), float(y * stepSize)) * uTexelSize;
            bgSum += texture(uTexture, TexCoord + offset).rgb;
            count += 1.0;
        }
    }
    vec3 bgMean = bgSum / count;

    // Illumination division
    vec3 normalized = clamp(color / max(bgMean, vec3(0.1)), 0.0, 1.0);
    FragColor = vec4(normalized, 1.0);
}
