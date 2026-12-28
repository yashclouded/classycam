precision highp float;
precision highp sampler3D;
#ifdef EXTERNAL_SOURCE
uniform highp samplerExternalOES source;
#else
uniform sampler2D source;
#endif
uniform sampler3D lut;
uniform sampler2D skin;
uniform int scan;  // 1 = original for metering, 2 = face detector
uniform float intensity;
uniform float glowEV;
uniform vec4 lighting; // midtone lift, warmth, green correction, contrast
uniform vec2 lowLight; // dark area weight, flash fired
in vec2 uv;
in vec2 frame;
out vec4 pixel;

vec3 linearize(vec3 v) {
    return mix(pow((v + 0.055) / 1.055, vec3(2.4)), v / 12.92, lessThanEqual(v, vec3(0.04045)));
}

vec3 encode(vec3 v) {
    return mix(1.055 * pow(v, vec3(1.0 / 2.4)) - 0.055, v * 12.92, lessThanEqual(v, vec3(0.0031308)));
}

void main() {
    vec3 rgb = texture(source, uv).rgb;
    if (scan != 0) {
        // Give the detector more contrast in dim faces without lifting the whole photograph.
        if (scan == 2) rgb = mix(rgb, sqrt(rgb), 0.68 * lowLight.x);
        pixel = vec4(rgb, 1.0);
        return;
    }
    vec3 inputRGB = rgb;
    float luma = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
    // Blue neon can have low luminance even when a channel is nearly clipped.
    float brightest = max(rgb.r, max(rgb.g, rgb.b));
    float toe = smoothstep(0.008, 0.08, luma) * (1.0 - smoothstep(0.08, 0.55, luma));
    toe *= 1.0 - smoothstep(0.30, 0.63, brightest);
    rgb *= 1.0 + toe * mix(0.74 * lowLight.x, 0.23 + 0.24 * lowLight.x, lowLight.y);
    // Ease bright skin and reflective highlights into the LUT before its hard shoulder.
    float shoulder = lowLight.y * smoothstep(0.48, 0.98, brightest);
    rgb *= 1.0 - 0.13 * shoulder;
    float side = float(textureSize(lut, 0).x);
    vec3 graded = texture(lut, (rgb * (side - 1.0) + 0.5) / side).rgb;
    if (any(notEqual(lighting, vec4(0.0)))) {
        float y = dot(graded, vec3(0.2126, 0.7152, 0.0722));
        float mids = 4.0 * y * (1.0 - y);
        vec3 tint = vec3(lighting.y, lighting.z, -lighting.y);
        float warm = smoothstep(0.02, 0.12, rgb.r - rgb.g) * smoothstep(-0.03, 0.05, rgb.g - rgb.b);
        float lift = lighting.x + (y - 0.5) * lighting.w;
        // Keep the black point and let highlights roll off without hard clipping.
        vec3 delta = lift + tint * (0.80 - 0.60 * warm);
        vec3 room = mix(graded, 1.0 - graded, greaterThan(delta, vec3(0.0)));
        graded += delta * mids * min(room * 3.0, 1.0);
    }
    graded = mix(graded, inputRGB * 0.94, 0.48 * shoulder);
    rgb = mix(inputRGB, graded, intensity);
    // The scan readback and mask share framebuffer row order, even on a live surface.
    vec2 maskUV = frame;
#ifdef LIVE
    maskUV.y = 1.0 - maskUV.y;
#endif
    float fill = max(lowLight.x, lowLight.y) * (1.0 - smoothstep(0.12, 0.58, luma));
    float lift = glowEV > 0.0 ? texture(skin, maskUV).r * min(0.35, glowEV * (1.0 + 0.60 * fill)) : 0.0;
    if (lift > 0.0) {
        vec3 light = linearize(rgb);
        float peak = max(light.r, max(light.g, light.b));
        // Limit all three channels together to avoid shifting saturated skin highlights.
        rgb = encode(light * exp2(lift * (1.0 - smoothstep(0.67, 1.0, peak))));
    }
    pixel = vec4(rgb, lift);
}
