#include "testing/testing.hpp"

#include "map/route_surface.hpp"

#include "indexer/classificator.hpp"
#include "indexer/classificator_loader.hpp"
#include "indexer/feature_data.hpp"

#include <string_view>
#include <vector>

namespace route_surface_tests
{
using route_surface::Classify;
using route_surface::Surface;
using route_surface::Way;

feature::TypesHolder Types(std::vector<std::vector<std::string_view>> const & paths)
{
  feature::TypesHolder types(feature::GeomType::Line);
  for (auto const & path : paths)
    types.Add(classif().GetTypeByPath(path));
  return types;
}

UNIT_TEST(RouteSurface_Classify)
{
  classificator::Load();

  auto classes = Classify(Types({{"highway", "path"}, {"psurface", "unpaved_bad"}}));
  TEST_EQUAL(classes.m_way, Way::Path, ());
  TEST_EQUAL(classes.m_surface, Surface::UnpavedBad, ());

  classes = Classify(Types({{"highway", "residential"}, {"psurface", "paved_good"}}));
  TEST_EQUAL(classes.m_way, Way::MinorRoad, ());
  TEST_EQUAL(classes.m_surface, Surface::PavedGood, ());

  // Bridges and tunnels count as their road; untagged surfaces stay unknown.
  classes = Classify(Types({{"highway", "primary", "bridge"}}));
  TEST_EQUAL(classes.m_way, Way::MajorRoad, ());
  TEST_EQUAL(classes.m_surface, Surface::Unknown, ());

  TEST_EQUAL(Classify(Types({{"highway", "track"}, {"psurface", "unpaved_good"}})).m_way, Way::Track, ());
  TEST_EQUAL(Classify(Types({{"highway", "footway"}})).m_way, Way::Footway, ());
  TEST_EQUAL(Classify(Types({{"highway", "cycleway"}})).m_way, Way::Cycleway, ());
  TEST_EQUAL(Classify(Types({{"highway", "steps"}})).m_way, Way::Steps, ());
  TEST_EQUAL(Classify(Types({{"route", "ferry"}})).m_way, Way::Ferry, ());
  TEST_EQUAL(Classify(Types({{"building"}})).m_way, Way::Other, ());
}

UNIT_TEST(RouteSurface_Stats)
{
  route_surface::Stats stats;
  stats.Add({Surface::PavedGood, Way::MinorRoad}, 100.0);
  stats.Add({Surface::UnpavedBad, Way::Path}, 40.0);
  stats.Add({Surface::PavedGood, Way::Footway}, 10.0);

  TEST_ALMOST_EQUAL_ABS(stats.m_surfaceM[static_cast<size_t>(Surface::PavedGood)], 110.0, 1e-9, ());
  TEST_ALMOST_EQUAL_ABS(stats.m_surfaceM[static_cast<size_t>(Surface::UnpavedBad)], 40.0, 1e-9, ());
  TEST_ALMOST_EQUAL_ABS(stats.m_wayM[static_cast<size_t>(Way::Path)], 40.0, 1e-9, ());
  TEST_ALMOST_EQUAL_ABS(stats.m_wayM[static_cast<size_t>(Way::MinorRoad)], 100.0, 1e-9, ());
  TEST_ALMOST_EQUAL_ABS(stats.m_wayM[static_cast<size_t>(Way::Cycleway)], 0.0, 1e-9, ());
}

UNIT_TEST(RouteSurface_Runs)
{
  route_surface::Stats stats;
  stats.AddConnector(5.0);
  stats.Add({Surface::PavedGood, Way::MinorRoad}, 100.0);
  stats.Add({Surface::PavedGood, Way::MinorRoad}, 20.0);
  stats.AddConnector(3.0);
  stats.Add({Surface::UnpavedBad, Way::Path}, 40.0);
  stats.AddConnector(2.0);

  // Connectors join the runs they touch but not the per-class totals.
  TEST_EQUAL(stats.m_runs.size(), 2, ());
  TEST_ALMOST_EQUAL_ABS(stats.m_runs[0].m_endM, 128.0, 1e-9, ());
  TEST(stats.m_runs[0].m_classes == (route_surface::Classes{Surface::PavedGood, Way::MinorRoad}), ());
  TEST_ALMOST_EQUAL_ABS(stats.m_runs[1].m_endM, 170.0, 1e-9, ());
  TEST_EQUAL(stats.m_runs[1].m_classes.m_way, Way::Path, ());
  TEST_ALMOST_EQUAL_ABS(stats.m_surfaceM[static_cast<size_t>(Surface::PavedGood)], 120.0, 1e-9, ());
}
}  // namespace route_surface_tests
