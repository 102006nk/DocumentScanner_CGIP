#version 330 core
in vec2 TexCoord;
out vec4 FragColor;

uniform sampler2D uTexture;
uniform vec2 uTexelSize;
uniform float uCConstant;

void main() {
    float sum = 0.0;
    int radius = 2;
    for (int y = -radius; y <= radius; y++) {
        for (int x = -radius; x <= radius; x++) {
            vec2 offset = vec2(float(x), float(y)) * uTexelSize;
            vec3 c = texture(uTexture, TexCoord + offset).rgb;
            sum += dot(c, vec3(0.299, 0.587, 0.114));
        }
    }
    float localMean = sum / 25.0;

    vec3 current = texture(uTexture, TexCoord).rgb;
    float currentLuma = dot(current, vec3(0.299, 0.587, 0.114));

    float c = (uCConstant > 0.0) ? uCConstant : 0.04;
    float val = (currentLuma > (localMean - c)) ? 1.0 : 0.0;
    FragColor = vec4(vec3(val), 1.0);
}
