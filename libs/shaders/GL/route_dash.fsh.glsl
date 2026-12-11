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

// Dashes are drawn as elongated pills on a soft shadow band under the whole line, fading out to its edge.
const float kPillEdge = 0.7;
const float kShadowAlpha = 0.35;

// Distance from the dash capsule's axis in half widths; the round caps have the line's half width.
float capsuleDistance(float curLen, float across, float halfWidth, vec2 pattern)
{
  float len = pattern.x + pattern.y;
  float offset = fract(curLen / len) * len;
  float axisStart = halfWidth;
  float axisEnd = max(pattern.x - halfWidth, axisStart);
  float along = min(max(max(axisStart - offset, offset - axisEnd), 0.0), max(axisStart + len - offset, 0.0));
  return length(vec2(along / halfWidth, across));
}

void main()
{
  if (v_length.x < v_length.z)
    discard;
  vec2 coefs = step(v_length.xx, u_fakeBorders);
  coefs.y = 1.0 - coefs.y;
  vec4 mainColor = mix(u_color, u_fakeColor, coefs.x);
  mainColor = mix(mainColor, u_fakeColor, coefs.y);
  vec4 color = mainColor + v_color;
  color = vec4(mix(color.rgb, u_maskColor.rgb, u_maskColor.a), color.a);

  float r = capsuleDistance(v_length.x, abs(v_length.y), u_routeParams.y, u_pattern);
  float body = color.a * (1.0 - smoothstep(kPillEdge - 0.06, kPillEdge, r));
  float shadow = color.a * kShadowAlpha * (1.0 - smoothstep(kPillEdge - 0.2, 1.0, abs(v_length.y)));
  float alpha = body + shadow * (1.0 - body);
  // The pill over its shadow, a darkened core colour that stays soft on any map background.
  vec3 rgb = (color.rgb * body + color.rgb * 0.3 * shadow * (1.0 - body)) / max(alpha, 1e-4);
  v_FragColor = vec4(rgb, alpha);
}
