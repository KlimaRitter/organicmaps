#pragma once

#include "terrain/raster_patch.hpp"

#include <cstdint>
#include <optional>
#include <vector>

namespace terrain
{
struct TerrainData
{
  TileMesh m_mesh;
  std::vector<RasterPatch> m_rasterPatches;

  bool IsEmpty() const { return m_mesh.IsEmpty() && m_rasterPatches.empty(); }

  // Interpolates the rendered triangles in meters; empty outside the collected surface. A linear scan.
  std::optional<double> GetElevation(m2::PointD const & point) const;

  // Elevations at cols x rows evenly spaced points spanning the rect, rows from its top (max y) down,
  // NaN outside the collected surface. Rasterizes the mesh once instead of a scan per point.
  std::vector<float> SampleGrid(m2::RectD const & rect, uint32_t cols, uint32_t rows) const;
};
}  // namespace terrain
