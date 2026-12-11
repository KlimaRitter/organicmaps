#include "map/route_surface.hpp"

#include "indexer/classificator.hpp"

#include "base/assert.hpp"
#include "base/macros.hpp"

#include <utility>
#include <vector>

namespace route_surface
{
namespace
{
template <typename Value>
class TypeTable
{
public:
  TypeTable(std::initializer_list<std::pair<std::vector<std::string_view>, Value>> paths)
  {
    auto const & c = classif();
    for (auto const & [path, value] : paths)
      m_types.emplace_back(c.GetTypeByPath(path), value);
  }

  // Compares the first two classificator levels, so bridges and tunnels match their road.
  bool Find(uint32_t type, Value & value) const
  {
    ftype::TruncValue(type, 2);
    for (auto const & [candidate, v] : m_types)
    {
      if (candidate == type)
      {
        value = v;
        return true;
      }
    }
    return false;
  }

private:
  std::vector<std::pair<uint32_t, Value>> m_types;
};
}  // namespace

Classes Classify(feature::TypesHolder const & types)
{
  static TypeTable<Surface> const surfaces = {
      {{"psurface", "paved_good"}, Surface::PavedGood},
      {{"psurface", "paved_bad"}, Surface::PavedBad},
      {{"psurface", "unpaved_good"}, Surface::UnpavedGood},
      {{"psurface", "unpaved_bad"}, Surface::UnpavedBad},
  };

  static TypeTable<Way> const ways = {
      {{"highway", "path"}, Way::Path},
      {{"highway", "bridleway"}, Way::Path},
      {{"highway", "footway"}, Way::Footway},
      {{"highway", "pedestrian"}, Way::Footway},
      {{"highway", "cycleway"}, Way::Cycleway},
      {{"highway", "track"}, Way::Track},
      {{"highway", "residential"}, Way::MinorRoad},
      {{"highway", "living_street"}, Way::MinorRoad},
      {{"highway", "service"}, Way::MinorRoad},
      {{"highway", "unclassified"}, Way::MinorRoad},
      {{"highway", "road"}, Way::MinorRoad},
      {{"highway", "busway"}, Way::MinorRoad},
      {{"highway", "tertiary"}, Way::MajorRoad},
      {{"highway", "tertiary_link"}, Way::MajorRoad},
      {{"highway", "secondary"}, Way::MajorRoad},
      {{"highway", "secondary_link"}, Way::MajorRoad},
      {{"highway", "primary"}, Way::MajorRoad},
      {{"highway", "primary_link"}, Way::MajorRoad},
      {{"highway", "trunk"}, Way::MajorRoad},
      {{"highway", "trunk_link"}, Way::MajorRoad},
      {{"highway", "motorway"}, Way::MajorRoad},
      {{"highway", "motorway_link"}, Way::MajorRoad},
      {{"highway", "steps"}, Way::Steps},
      {{"highway", "ladder"}, Way::Steps},
      {{"route", "ferry"}, Way::Ferry},
  };

  Classes classes;
  bool hasWay = false;
  for (uint32_t const type : types)
  {
    Surface surface;
    if (classes.m_surface == Surface::Unknown && surfaces.Find(type, surface))
      classes.m_surface = surface;
    Way way;
    if (!hasWay && ways.Find(type, way))
    {
      classes.m_way = way;
      hasWay = true;
    }
  }
  return classes;
}

void Stats::Add(Classes const & classes, double meters)
{
  ASSERT_GREATER_OR_EQUAL(meters, 0.0, ());
  m_surfaceM[static_cast<size_t>(classes.m_surface)] += meters;
  m_wayM[static_cast<size_t>(classes.m_way)] += meters;

  double const startM = m_runs.empty() ? m_leadM : m_runs.back().m_endM;
  if (!m_runs.empty() && m_runs.back().m_classes == classes)
    m_runs.back().m_endM += meters;
  else
    m_runs.push_back({startM + meters, classes});
}

void Stats::AddConnector(double meters)
{
  ASSERT_GREATER_OR_EQUAL(meters, 0.0, ());
  if (m_runs.empty())
    m_leadM += meters;
  else
    m_runs.back().m_endM += meters;
}

std::string DebugPrint(Surface surface)
{
  switch (surface)
  {
  case Surface::PavedGood: return "PavedGood";
  case Surface::PavedBad: return "PavedBad";
  case Surface::UnpavedGood: return "UnpavedGood";
  case Surface::UnpavedBad: return "UnpavedBad";
  case Surface::Unknown: return "Unknown";
  case Surface::Count: return "Count";
  }
  UNREACHABLE();
}

std::string DebugPrint(Way way)
{
  switch (way)
  {
  case Way::Path: return "Path";
  case Way::Footway: return "Footway";
  case Way::Cycleway: return "Cycleway";
  case Way::Track: return "Track";
  case Way::MinorRoad: return "MinorRoad";
  case Way::MajorRoad: return "MajorRoad";
  case Way::Steps: return "Steps";
  case Way::Ferry: return "Ferry";
  case Way::Other: return "Other";
  case Way::Count: return "Count";
  }
  UNREACHABLE();
}
}  // namespace route_surface
