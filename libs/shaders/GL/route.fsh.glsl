// Warning! Beware to use this shader. "discard" command may significally reduce performance.
// Unfortunately some CG algorithms cannot be implemented without discarding fragments from depth buffer.

layout (location = 0) in vec3 v_length;
layout (location = 1) in vec4 v_color;

layout (location = 0) out vec4 v_FragColor;

layout (binding = 0) uniform UBO
{
  mat4 u_modelView;
  mat4 u_projection;
  mat4 u_pivotTransform;
  vec4 u_routeParams;
  vec4 u_color;
  vec4 u_maskColor;
  vec4 u_outlineColor;
  vec4 u_fakeColor;
  vec4 u_fakeOutlineColor;
  vec2 u_fakeBorders;
  vec2 u_pattern;
  vec2 u_angleCosSin;
  float u_arrowHalfWidth;
  float u_opacity;
};

// The line is drawn soft: a core, a light rim and a symmetric shadow fading out to the geometry edge.
const float kRimStart = 0.6;
const float kLineEdge = 0.8;
const float kShadowAlpha = 0.3;
// Light chevrons every kArrowPeriod half widths point the way once the line is wide enough to hold them.
const float kArrowPeriod = 9.0;
const vec3 kArrowColor = vec3(0.91, 0.95, 0.89);

float chevron(float along, float across)
{
  float t = (fract(along / kArrowPeriod) - 0.5) * kArrowPeriod;
  float d = abs(t + across * 0.9 - 0.3);
  return (1.0 - smoothstep(0.14, 0.24, d)) * (1.0 - smoothstep(0.36, 0.44, across));
}

void main()
{
  if (v_length.x < v_length.z)
    discard;
  vec2 coefs = step(v_length.xx, u_fakeBorders);
  coefs.y = 1.0 - coefs.y;
  vec4 mainColor = mix(u_color, u_fakeColor, coefs.x);
  mainColor = mix(mainColor, u_fakeColor, coefs.y);
  vec4 mainOutlineColor = mix(u_outlineColor, u_fakeOutlineColor, coefs.x);
  mainOutlineColor = mix(mainOutlineColor, u_fakeOutlineColor, coefs.y);
  vec4 color = mix(mix(mainColor, vec4(v_color.rgb, 1.0), v_color.a), mainColor, step(u_routeParams.w, 0.0));
  color = vec4(mix(color.rgb, u_maskColor.rgb, u_maskColor.a), color.a);

  float r = abs(v_length.y);
  vec3 lineRgb = mix(color.rgb, mainOutlineColor.rgb, smoothstep(kRimStart - 0.05, kRimStart, r));
  // Alternatives and fake segments carry no rim, and no arrows either.
  float arrows = step(0.02, distance(mainColor.rgb, mainOutlineColor.rgb)) * (1.0 - coefs.x) * (1.0 - coefs.y);
  arrows *= smoothstep(5.0, 7.0, u_routeParams.x) * chevron(v_length.x / u_routeParams.y, r);
  lineRgb = mix(lineRgb, kArrowColor, arrows * 0.9);
  float body = color.a * (1.0 - smoothstep(kLineEdge - 0.05, kLineEdge, r));
  float shadow = color.a * kShadowAlpha * (1.0 - smoothstep(kLineEdge - 0.15, 1.0, r));
  float alpha = body + shadow * (1.0 - body);
  v_FragColor = vec4(lineRgb * (body / max(alpha, 1e-4)), alpha);
}
