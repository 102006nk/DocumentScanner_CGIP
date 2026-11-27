#version 330 core
in vec2 TexCoord;
out vec4 FragColor;

uniform sampler2D uTexture;
uniform vec2 uTexelSize;

vec3 rgb2hsv(vec3 c) {
    vec4 K = vec4(0.0, -1.0 / 3.0, 2.0 / 3.0, -1.0);
    vec4 p = mix(vec4(c.bg, K.wz), vec4(c.gb, K.xy), step(c.b, c.g));
    vec4 q = mix(vec4(p.xyw, c.r), vec4(c.r, p.yzx), step(p.x, c.r));
    float d = q.x - min(q.w, q.y);
    float e = 1.0e-10;
    return vec3(abs(q.z + (q.w - q.y) / (6.0 * d + e)), d / (q.x + e), q.x);
}

vec3 hsv2rgb(vec3 c) {
    vec4 K = vec4(1.0, 2.0 / 3.0, 1.0 / 3.0, 3.0);
    vec3 p = abs(fract(c.xxx + K.xyz) * 6.0 - K.www);
    return c.z * mix(K.xxx, clamp(p - K.xxx, 0.0, 1.0), c.y);
}

void main() {
    // Unsharp mask using 4 neighboring samples
    vec3 center = texture(uTexture, TexCoord).rgb;
    vec3 blur = (
        texture(uTexture, TexCoord + vec2(-uTexelSize.x, 0.0)).rgb +
        texture(uTexture, TexCoord + vec2(uTexelSize.x, 0.0)).rgb +
        texture(uTexture, TexCoord + vec2(0.0, -uTexelSize.y)).rgb +
        texture(uTexture, TexCoord + vec2(0.0, uTexelSize.y)).rgb
    ) * 0.25;

    // Sharpen edges
    vec3 sharpened = clamp(center * 1.5 - blur * 0.5, 0.0, 1.0);

    // Boost saturation in HSV color space
    vec3 hsv = rgb2hsv(sharpened);
    hsv.y = clamp(hsv.y * 1.3, 0.0, 1.0);

    // White point curve
    if (hsv.z > 0.65) {
        hsv.z = clamp(0.65 + (hsv.z - 0.65) * 1.6, 0.0, 1.0);
    } else {
        hsv.z = clamp(hsv.z * 0.9, 0.0, 1.0);
    }

    vec3 result = hsv2rgb(hsv);
    FragColor = vec4(result, 1.0);
}
