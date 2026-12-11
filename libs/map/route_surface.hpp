#pragma once

#include "indexer/feature_data.hpp"

#include <array>
#include <cstddef>
#include <cstdint>
#include <string>

namespace route_surface
{
// Mirrors psurface types; roads without surface or smoothness tags have none.
enum class Surface : uint8_t
{
  PavedGood,
  PavedBad,
  UnpavedGood,
  UnpavedBad,
  Unknown,
  Count
};

enum class Way : uint8_t
{
  Path,
  Footway,
  Cycleway,
  Track,
  MinorRoad,
  MajorRoad,
  Steps,
  Ferry,
  Other,
  Count
};

struct Classes
{
  Surface m_surface = Surface::Unknown;
  Way m_way = Way::Other;
};

// The classificator must be loaded.
Classes Classify(feature::TypesHolder const & types);

// Route length in meters per surface and per way type, indexed by the enums above.
struct Stats
{
  void Add(Classes const & classes, double meters);

  std::array<double, static_cast<size_t>(Surface::Count)> m_surfaceM{};
  std::array<double, static_cast<size_t>(Way::Count)> m_wayM{};
};

std::string DebugPrint(Surface surface);
std::string DebugPrint(Way way);
}  // namespace route_surface
