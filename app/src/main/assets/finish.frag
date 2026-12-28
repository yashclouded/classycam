precision highp float;
precision highp int;
uniform sampler2D scene;
uniform sampler2D digits;
uniform vec2 stampOrigin;
uniform vec2 stampSize;
uniform vec4 lens;    // vignette, bloom, fringe, light leak
uniform float halation;
uniform vec3 sensor;  // luma noise, chroma noise, sharpening
uniform float darkness;
in vec2 uv;
out vec4 pixel;

float luminance(vec3 c) { return dot(c, vec3(0.2126, 0.7152, 0.0722)); }

float noise(vec2 cell) {
    uvec2 p = uvec2(cell);
    uint h = (p.x * 1664525u + p.y * 1013904223u);
    h = (h ^ (h >> 16)) * 2246822519u;
    return float(h ^ (h >> 13)) / 4294967296.0 - 0.5;
}

void main() {
    vec2 frame = uv;
    vec2 size = vec2(textureSize(scene, 0));
    float shortSide = min(size.x, size.y);
    vec2 stepUV = 1.0 / size;
    vec2 center = frame * 2.0 - 1.0;
    float radius = dot(center, center) * 0.5;
    // The graded texture and destination have identical dimensions.
    vec4 sample0 = texelFetch(scene, ivec2(frame * size), 0);
    vec3 rgb = sample0.rgb;
    if (lens.z != 0.0) {
        vec2 offset = center * radius * lens.z * shortSide * stepUV / 1080.0;
        rgb.r = textureLod(scene, frame + offset, 0.0).r;
        rgb.b = textureLod(scene, frame - offset, 0.0).b;
    }

    // Scatter highlights at two radii, with a warmer rim on the dark side of bright edges.
    float level = max(log2(shortSide * 0.007), 0.0);
    vec3 closeLight = textureLod(scene, frame, level).rgb;
    vec3 soft = textureLod(scene, frame, level + 2.25).rgb;
    float local = luminance(closeLight);
    float wide = luminance(soft);
    vec3 haze = closeLight * smoothstep(0.35, 0.96, local) * 0.58
              + soft * smoothstep(0.30, 0.89, wide) * 0.42;
    float rim = max(local * 0.72 + wide * 0.28 - luminance(rgb), 0.0);
    rgb += (lens.y * haze + halation * rim * smoothstep(0.32, 0.72, max(local, wide))
            * vec3(1.0, 0.36, 0.12)) * (1.0 - rgb);
    rgb += rgb * sample0.a * luminance(soft) * 0.16 * (1.0 - rgb);
    float shadow = 1.0 - smoothstep(0.24, 0.68, max(rgb.r, max(rgb.g, rgb.b)));
    float vignette = lens.x * (1.0 - 0.32 * darkness * shadow);
    rgb *= 1.0 - vignette * smoothstep(0.015, 0.96, radius);
    if (lens.w > 0.0) {
        float edge = frame.x + 0.035 * sin(frame.y * 4.5);
        float flare = exp(-6.8 * max(edge, 0.0) - 3.2 * abs(frame.y - 0.78));
        flare += 0.38 * exp(-46.0 * abs(edge - 0.06) - 3.2 * abs(frame.y - 0.78));
        flare += 0.55 * exp(-11.0 * length((frame - vec2(0.99, 0.16)) * vec2(1.0, 0.48)));
        rgb += lens.w * flare * vec3(1.2, 0.18 + 0.36 * flare, 0.07) * (1.0 - rgb);
    }

    float dark = 1.0 - smoothstep(0.05, 0.68, luminance(rgb));
    if (darkness > 0.0) {
        // Suppress colored speckles using the existing mip pyramid, retaining luma detail.
        vec3 delta = textureLod(scene, frame, 1.5).rgb - sample0.rgb;
        float dy = luminance(delta);
        float flatness = 1.0 - smoothstep(0.018, 0.10, abs(dy));
        rgb += (delta - vec3(dy)) * (0.64 * darkness * dark * flatness);
    }
    if (sensor.x > 0.0 || sensor.y > 0.0) {
        vec2 pos = frame * size;
        float fine = noise(pos) + noise(pos + vec2(133.0, 21.0));
        fine += 0.48 * noise(pos / max(1.7, shortSide / 840.0));
        rgb += fine * (1.45 + 2.1 * dark) * sensor.x / 255.0;
        vec2 cell = pos / max(4.0, shortSide / 200.0);
        vec2 chroma = vec2(noise(cell), noise(cell + vec2(42.0, 96.0)));
        rgb += vec3(chroma.x, -0.35 * (chroma.x + chroma.y), chroma.y) * sensor.y * dark / 128.0;
    }
    // Use the original luma edge to avoid amplifying the newly added grain.
    vec3 near = textureLod(scene, frame + vec2(stepUV.x, 0.0), 0.0).rgb
              + textureLod(scene, frame - vec2(stepUV.x, 0.0), 0.0).rgb
              + textureLod(scene, frame + vec2(0.0, stepUV.y), 0.0).rgb
              + textureLod(scene, frame - vec2(0.0, stepUV.y), 0.0).rgb;
    rgb += clamp(luminance(sample0.rgb - near * 0.25), -0.14, 0.14) * sensor.z;

    vec2 p = (frame - stampOrigin) / stampSize;
    if (all(greaterThanEqual(p, vec2(0))) && all(lessThanEqual(p, vec2(1)))) {
        vec4 ink = texture(digits, p);
        rgb = ink.rgb + rgb * (1.0 - ink.a);
    }
    pixel = vec4(rgb, 1.0);
}
