#pragma once

#include "indexer/feature_data.hpp"

#include <array>
#include <cstddef>
#include <cstdint>
#include <string>
#include <vector>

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

  bool operator==(Classes const & rhs) const = default;
};

// The classificator must be loaded.
Classes Classify(feature::TypesHolder const & types);

// Route length in meters per surface and per way type, indexed by the enums above,
// and the route split into runs of equal classes in route order.
struct Stats
{
  struct Run
  {
    double m_endM = 0.0;
    Classes m_classes;
  };

  void Add(Classes const & classes, double meters);
  // Fake connector segments count towards the runs only: they extend the run they touch.
  void AddConnector(double meters);

  std::array<double, static_cast<size_t>(Surface::Count)> m_surfaceM{};
  std::array<double, static_cast<size_t>(Way::Count)> m_wayM{};
  std::vector<Run> m_runs;

private:
  double m_leadM = 0.0;
};

std::string DebugPrint(Surface surface);
std::string DebugPrint(Way way);
}  // namespace route_surface
