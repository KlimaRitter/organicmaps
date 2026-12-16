#include "terrain/terrain_data.hpp"

#include "geometry/mercator.hpp"
#include "geometry/robust_orientation.hpp"
#include "geometry/triangle2d.hpp"

#include <algorithm>
#include <iterator>
#include <limits>
#include <vector>

namespace terrain
{
std::optional<double> TerrainData::GetElevation(m2::PointD const & point) const
{
  for (auto const & patch : m_rasterPatches)
  {
    if (!patch.GetRect().IsPointInside(point))
      continue;

    // Pick a cell without quantizing the query: the returned altitude follows the
    // same continuous surface as the rendered mesh, including its outer edges.
    auto const cell = [&](std::vector<uint32_t> const & axis, double coordinate, double minC, double maxC)
    {
      auto const it = std::lower_bound(axis.begin() + 1, axis.end(), coordinate, [&](uint32_t value, double c)
      { return Uint32ToDouble(value, minC, maxC, kTerrainCoordBits) < c; });
      return static_cast<size_t>(it - axis.begin() - 1);
    };
    size_t const x = cell(patch.m_columns, point.x, mercator::Bounds::kMinX, mercator::Bounds::kMaxX);
    size_t const y = cell(patch.m_rows, point.y, mercator::Bounds::kMinY, mercator::Bounds::kMaxY);
    size_t const sw = y * patch.m_columns.size() + x;
    size_t const ne = sw + patch.m_columns.size() + 1;
    auto const a = patch.Point(static_cast<uint32_t>(sw)), b = patch.Point(static_cast<uint32_t>(ne));
    double const u = (point.x - a.x) / (b.x - a.x), v = (point.y - a.y) / (b.y - a.y);
    auto const & h = patch.m_heights;
    // RasterPatch::Triangle uses a fixed SW-NE diagonal, not bilinear interpolation.
    if (u >= v)
      return (1.0 - u) * h[sw] + (u - v) * h[sw + 1] + v * h[ne];
    return (1.0 - v) * h[sw] + u * h[ne] + (v - u) * h[ne - 1];
  }

  auto const & points = m_mesh.GetPoints();
  auto const & triangles = m_mesh.GetTriangles();
  auto const & heights = m_mesh.GetAltitudes();
  for (size_t i = 0; i < triangles.size(); i += 3)
  {
    auto const a = triangles[i], b = triangles[i + 1], c = triangles[i + 2];
    if (!m2::IsPointInsideTriangle(point, points[a], points[b], points[c]))
      continue;
    double const area = m2::robust::OrientedS(points[a], points[b], points[c]);
    ASSERT_NOT_EQUAL(area, 0.0, ());
    double const wa = m2::robust::OrientedS(point, points[b], points[c]) / area;
    double const wb = m2::robust::OrientedS(points[a], point, points[c]) / area;
    return wa * heights[a] + wb * heights[b] + (1.0 - wa - wb) * heights[c];
  }
  return std::nullopt;
}

std::vector<float> TerrainData::SampleGrid(m2::RectD const & rect, uint32_t cols, uint32_t rows) const
{
  ASSERT_GREATER(cols, 1, ());
  ASSERT_GREATER(rows, 1, ());
  std::vector<float> out(size_t{cols} * rows, std::numeric_limits<float>::quiet_NaN());
  // Tracked apart: -ffast-math folds std::isnan away.
  std::vector<bool> filled(out.size(), false);
  double const dx = rect.SizeX() / (cols - 1), dy = rect.SizeY() / (rows - 1);
  auto const at = [&](uint32_t c, uint32_t r) { return m2::PointD(rect.minX() + c * dx, rect.maxY() - r * dy); };

  if (!m_rasterPatches.empty())
  {
    for (uint32_t r = 0; r < rows; ++r)
      for (uint32_t c = 0; c < cols; ++c)
        if (auto const p = at(c, r);
            std::any_of(m_rasterPatches.begin(), m_rasterPatches.end(),
                        [&](RasterPatch const & patch) { return patch.GetRect().IsPointInside(p); }))
          if (auto const h = GetElevation(p))
          {
            out[size_t{r} * cols + c] = static_cast<float>(*h);
            filled[size_t{r} * cols + c] = true;
          }
  }

  auto const & points = m_mesh.GetPoints();
  auto const & triangles = m_mesh.GetTriangles();
  auto const & heights = m_mesh.GetAltitudes();
  for (size_t i = 0; i < triangles.size(); i += 3)
  {
    auto const & a = points[triangles[i]];
    auto const & b = points[triangles[i + 1]];
    auto const & c = points[triangles[i + 2]];
    double const area = m2::robust::OrientedS(a, b, c);
    if (area == 0.0)
      continue;
    auto const col = [&](double x) { return (x - rect.minX()) / dx; };
    auto const row = [&](double y) { return (rect.maxY() - y) / dy; };
    int const c0 = std::max(0, static_cast<int>(std::ceil(col(std::min({a.x, b.x, c.x})))));
    int const c1 = std::min(static_cast<int>(cols) - 1, static_cast<int>(std::floor(col(std::max({a.x, b.x, c.x})))));
    int const r0 = std::max(0, static_cast<int>(std::ceil(row(std::max({a.y, b.y, c.y})))));
    int const r1 = std::min(static_cast<int>(rows) - 1, static_cast<int>(std::floor(row(std::min({a.y, b.y, c.y})))));
    for (int r = r0; r <= r1; ++r)
    {
      for (int cc = c0; cc <= c1; ++cc)
      {
        size_t const cell = static_cast<size_t>(r) * cols + cc;
        if (filled[cell])
          continue;
        auto const p = at(cc, r);
        double const wa = m2::robust::OrientedS(p, b, c) / area;
        double const wb = m2::robust::OrientedS(a, p, c) / area;
        double const wc = 1.0 - wa - wb;
        if (wa < 0 || wb < 0 || wc < 0)
          continue;
        filled[cell] = true;
        out[cell] = static_cast<float>(wa * heights[triangles[i]] + wb * heights[triangles[i + 1]] +
                                       wc * heights[triangles[i + 2]]);
      }
    }
  }
  return out;
}
}  // namespace terrain
