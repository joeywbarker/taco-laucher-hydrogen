#version 450

/*
   Taco Launcher screen color (public domain).
   Makes a modern, perfect picture look like an old handheld's LCD: weaker colors,
   a grey "black" (an LCD never goes fully dark), a little less brightness, and the
   panel's own tint. Used before the LCD grid and border passes.
*/

layout(push_constant) uniform Push
{
   float ts_saturation;
   float ts_brightness;
   float ts_black;
   float ts_gamma;
   float ts_tint_r;
   float ts_tint_g;
   float ts_tint_b;
} params;

#pragma parameter ts_saturation "Screen color strength" 0.85 0.0 1.5 0.01
#pragma parameter ts_brightness "Screen brightness" 1.0 0.3 1.3 0.01
#pragma parameter ts_black "Screen black level" 0.05 0.0 0.4 0.01
#pragma parameter ts_gamma "Screen gamma" 1.0 0.5 2.0 0.01
#pragma parameter ts_tint_r "Screen tint red" 1.0 0.0 1.2 0.01
#pragma parameter ts_tint_g "Screen tint green" 1.0 0.0 1.2 0.01
#pragma parameter ts_tint_b "Screen tint blue" 1.0 0.0 1.2 0.01

layout(std140, set = 0, binding = 0) uniform UBO
{
   mat4 MVP;
   vec4 OutputSize;
   vec4 OriginalSize;
   vec4 SourceSize;
} global;

#pragma stage vertex
layout(location = 0) in vec4 Position;
layout(location = 1) in vec2 TexCoord;
layout(location = 0) out vec2 vTexCoord;

void main()
{
   gl_Position = global.MVP * Position;
   vTexCoord = TexCoord;
}

#pragma stage fragment
layout(location = 0) in vec2 vTexCoord;
layout(location = 0) out vec4 FragColor;
layout(set = 0, binding = 2) uniform sampler2D Source;

void main()
{
   vec3 c = texture(Source, vTexCoord).rgb;
   c = pow(c, vec3(params.ts_gamma));
   float grey = dot(c, vec3(0.299, 0.587, 0.114));
   c = mix(vec3(grey), c, params.ts_saturation);
   c = c * params.ts_brightness;
   c = params.ts_black + c * (1.0 - params.ts_black);
   c = c * vec3(params.ts_tint_r, params.ts_tint_g, params.ts_tint_b);
   FragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
}
