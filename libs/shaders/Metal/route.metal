#include <metal_stdlib>
#include <simd/simd.h>
#include "shaders_lib.h"
using namespace metal;

typedef struct
{
  float4x4 u_modelView;
  float4x4 u_projection;
  float4x4 u_pivotTransform;
  float4 u_routeParams;
  float4 u_color;
  float4 u_maskColor;
  float4 u_outlineColor;
  float4 u_fakeColor;
  float4 u_fakeOutlineColor;
  packed_float2 u_fakeBorders;
  packed_float2 u_pattern;
  packed_float2 u_angleCosSin;
  float u_arrowHalfWidth;
  float u_opacity;
} Uniforms_T;

// Route/RouteDash

typedef struct
{
  float3 a_position [[attribute(0)]];
  float2 a_normal [[attribute(1)]];
  float3 a_length [[attribute(2)]];
  float4 a_color [[attribute(3)]];
} RouteVertex_T;

typedef struct
{
  float4 position [[position]];
  float3 lengthParams;
  float4 color;
} RouteFragment_T;

vertex RouteFragment_T vsRoute(const RouteVertex_T in [[stage_in]],
                               constant Uniforms_T & uniforms [[buffer(1)]])
{
  RouteFragment_T out;

  float2 transformedAxisPos = (float4(in.a_position.xy, 0.0, 1.0) * uniforms.u_modelView).xy;
  float2 len = float2(in.a_length.x, in.a_length.z);
  if (dot(in.a_normal, in.a_normal) != 0.0)
  {
    float2 norm = in.a_normal * uniforms.u_routeParams.x;
    transformedAxisPos = CalcLineTransformedAxisPos(transformedAxisPos, in.a_position.xy + norm,
                                                    uniforms.u_modelView, length(norm));
    if (uniforms.u_routeParams.y != 0.0)
      len = float2(in.a_length.x + in.a_length.y * uniforms.u_routeParams.y, in.a_length.z);
  }
  
  out.lengthParams = float3(len, uniforms.u_routeParams.z);
  out.color = in.a_color;
  float4 pos = float4(transformedAxisPos, in.a_position.z, 1.0) * uniforms.u_projection;
  out.position = ApplyPivotTransform(pos, uniforms.u_pivotTransform, 0.0);
  
  return out;
}

// The line is drawn soft: a core, a light rim and a symmetric shadow fading out to the geometry edge.
constant float kRouteRimStart = 0.6;
constant float kRouteLineEdge = 0.8;
constant float kRouteShadowAlpha = 0.3;
// Light chevrons every kRouteArrowPeriod half widths point the way once the line is wide enough to hold them.
constant float kRouteArrowPeriod = 9.0;
constant float3 kRouteArrowColor = float3(0.91, 0.95, 0.89);

float RouteChevron(float along, float across)
{
  float t = (fract(along / kRouteArrowPeriod) - 0.5) * kRouteArrowPeriod;
  float d = abs(t + across * 0.9 - 0.3);
  return (1.0 - smoothstep(0.14, 0.24, d)) * (1.0 - smoothstep(0.36, 0.44, across));
}

float4 SoftRoute(float4 color, float4 rimColor, float r, float arrows)
{
  float3 lineRgb = mix(color.rgb, rimColor.rgb, smoothstep(kRouteRimStart - 0.05, kRouteRimStart, r));
  lineRgb = mix(lineRgb, kRouteArrowColor, arrows * 0.9);
  float body = color.a * (1.0 - smoothstep(kRouteLineEdge - 0.05, kRouteLineEdge, r));
  float shadow = color.a * kRouteShadowAlpha * (1.0 - smoothstep(kRouteLineEdge - 0.15, 1.0, r));
  float alpha = body + shadow * (1.0 - body);
  return float4(lineRgb * (body / max(alpha, 1e-4)), alpha);
}

fragment float4 fsRoute(const RouteFragment_T in [[stage_in]],
                        constant Uniforms_T & uniforms [[buffer(1)]])
{
  if (in.lengthParams.x < in.lengthParams.z)
    discard_fragment();

  float2 fb = uniforms.u_fakeBorders;
  float2 coefs = step(in.lengthParams.xx, fb);
  coefs.y = 1.0 - coefs.y;
  float4 mainColor = mix(uniforms.u_color, uniforms.u_fakeColor, coefs.x);
  mainColor = mix(mainColor, uniforms.u_fakeColor, coefs.y);
  float4 mainOutlineColor = mix(uniforms.u_outlineColor, uniforms.u_fakeOutlineColor, coefs.x);
  mainOutlineColor = mix(mainOutlineColor, uniforms.u_fakeOutlineColor, coefs.y);

  float4 color = mix(mix(mainColor, float4(in.color.rgb, 1.0), in.color.a), mainColor,
                     step(uniforms.u_routeParams.w, 0.0));
  color = float4(mix(color.rgb, uniforms.u_maskColor.rgb, uniforms.u_maskColor.a), color.a);
  float r = abs(in.lengthParams.y);
  // Alternatives and fake segments carry no rim, and no arrows either.
  float arrows = step(0.02, distance(mainColor.rgb, mainOutlineColor.rgb)) * (1.0 - coefs.x) * (1.0 - coefs.y);
  arrows *= smoothstep(5.0, 7.0, uniforms.u_routeParams.x) *
            RouteChevron(in.lengthParams.x / uniforms.u_routeParams.y, r);
  return SoftRoute(color, mainOutlineColor, r, arrows);
}

// Distance from the dash capsule's axis in half widths; the round caps have the line's half width.
float CapsuleDistance(float curLen, float across, float halfWidth, float2 pattern)
{
  float len = pattern.x + pattern.y;
  float offset = fract(curLen / len) * len;
  float axisStart = halfWidth;
  float axisEnd = max(pattern.x - halfWidth, axisStart);
  float along = min(max(max(axisStart - offset, offset - axisEnd), 0.0), max(axisStart + len - offset, 0.0));
  return length(float2(along / halfWidth, across));
}

fragment float4 fsRouteDash(const RouteFragment_T in [[stage_in]],
                            constant Uniforms_T & uniforms [[buffer(1)]])
{
  if (in.lengthParams.x < in.lengthParams.z)
    discard_fragment();

  float2 fb = uniforms.u_fakeBorders;
  float2 coefs = step(in.lengthParams.xx, fb);
  coefs.y = 1.0 - coefs.y;
  float4 mainColor = mix(uniforms.u_color, uniforms.u_fakeColor, coefs.x);
  mainColor = mix(mainColor, uniforms.u_fakeColor, coefs.y);

  float4 color = mainColor + in.color;
  color = float4(mix(color.rgb, uniforms.u_maskColor.rgb, uniforms.u_maskColor.a), color.a);
  float r = CapsuleDistance(in.lengthParams.x, abs(in.lengthParams.y), uniforms.u_routeParams.y,
                            uniforms.u_pattern);

  // Elongated pills on a soft shadow band, a darkened core colour, under the whole line.
  constexpr float kPillEdge = 0.7;
  constexpr float kPillShadowAlpha = 0.35;
  float body = color.a * (1.0 - smoothstep(kPillEdge - 0.06, kPillEdge, r));
  float shadow = color.a * kPillShadowAlpha * (1.0 - smoothstep(kPillEdge - 0.2, 1.0, abs(in.lengthParams.y)));
  float alpha = body + shadow * (1.0 - body);
  float3 rgb = (color.rgb * body + color.rgb * 0.3 * shadow * (1.0 - body)) / max(alpha, 1e-4);
  return float4(rgb, alpha);
}

// RouteArrow

typedef struct
{
  float4 a_position [[attribute(0)]];
  float2 a_normal [[attribute(1)]];
  float2 a_texCoords [[attribute(2)]];
} RouteArrowVertex_T;

typedef struct
{
  float4 position [[position]];
  float2 texCoords;
} RouteArrowFragment_T;

typedef struct
{
  float4 color [[color(0)]];
  float depth [[depth(any)]];
} RouteArrowFragment_Output;

vertex RouteArrowFragment_T vsRouteArrow(const RouteArrowVertex_T in [[stage_in]],
                                         constant Uniforms_T & uniforms [[buffer(1)]])
{
  RouteArrowFragment_T out;
  
  float2 transformedAxisPos = (float4(in.a_position.xy, 0.0, 1.0) * uniforms.u_modelView).xy;
  if (dot(in.a_normal, in.a_normal) != 0.0)
  {
    float2 norm = in.a_normal * uniforms.u_arrowHalfWidth;
    transformedAxisPos = CalcLineTransformedAxisPos(transformedAxisPos, in.a_position.xy + norm,
                                                    uniforms.u_modelView, length(norm));
  }
  
  out.texCoords = in.a_texCoords;
  float4 pos = float4(transformedAxisPos, in.a_position.z, 1.0) * uniforms.u_projection;
  out.position = ApplyPivotTransform(pos, uniforms.u_pivotTransform, 0.0);
  
  return out;
}

fragment RouteArrowFragment_Output fsRouteArrow(const RouteArrowFragment_T in [[stage_in]],
                                                constant Uniforms_T & uniforms [[buffer(1)]],
                                                texture2d<float> u_colorTex [[texture(0)]],
                                                sampler u_colorTexSampler [[sampler(0)]])
{
  RouteArrowFragment_Output output;
  float4 color = u_colorTex.sample(u_colorTexSampler, in.texCoords);
  color.a *= uniforms.u_opacity;
  output.depth = in.position.z;
  if (color.a < 0.001)
    output.depth = 1.0;
  output.color = float4(mix(color.rgb, uniforms.u_maskColor.rgb, uniforms.u_maskColor.a), color.a);
  return output;
}

// RouteMarker

typedef struct
{
  float4 a_position [[attribute(0)]];
  float3 a_normal [[attribute(1)]];
  float4 a_color [[attribute(2)]];
} RouteMarkerVertex_T;

typedef struct
{
  float4 position [[position]];
  float4 radius;
  float4 color;
} RouteMarkerFragment_T;

typedef struct
{
  float4 color [[color(0)]];
  float depth [[depth(any)]];
} RouteMarkerFragment_Output;

vertex RouteMarkerFragment_T vsRouteMarker(const RouteMarkerVertex_T in [[stage_in]],
                                           constant Uniforms_T & uniforms [[buffer(1)]])
{
  RouteMarkerFragment_T out;
  
  float r = uniforms.u_routeParams.x * in.a_normal.z;
  float2 cs = uniforms.u_angleCosSin;
  float2 normal = float2(in.a_normal.x * cs.x - in.a_normal.y * cs.y,
                         in.a_normal.x * cs.y + in.a_normal.y * cs.x);
  float4 radius = float4(normal * r, r, in.a_position.w);
  float4 pos = float4(in.a_position.xy, 0.0, 1.0) * uniforms.u_modelView;
  float2 shiftedPos = radius.xy + pos.xy;
  pos = float4(shiftedPos, in.a_position.z, 1.0) * uniforms.u_projection;
  out.radius = radius;
  out.color = in.a_color;
  out.position = ApplyPivotTransform(pos, uniforms.u_pivotTransform, 0.0);

  return out;
}

fragment RouteMarkerFragment_Output fsRouteMarker(const RouteMarkerFragment_T in [[stage_in]],
                                                  constant Uniforms_T & uniforms [[buffer(1)]])
{
  if (uniforms.u_routeParams.y > in.radius.w)
    discard_fragment();
  
  RouteMarkerFragment_Output output;
  
  constexpr float kAntialiasingPixelsCount = 2.5;
  float4 color = in.color;
  
  float aaRadius = max(in.radius.z - kAntialiasingPixelsCount, 0.0);
  float stepValue = smoothstep(aaRadius * aaRadius, in.radius.z * in.radius.z,
                               dot(in.radius.xy, in.radius.xy));
  color.a = color.a * uniforms.u_opacity * (1.0 - stepValue);
  
  output.depth = in.position.z;
  if (color.a < 0.001)
    output.depth = 1.0;
  output.color = float4(mix(color.rgb, uniforms.u_maskColor.rgb, uniforms.u_maskColor.a), color.a);
  
  return output;
}
