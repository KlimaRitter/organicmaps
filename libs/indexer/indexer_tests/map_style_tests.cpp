#include "testing/testing.hpp"

#include "indexer/map_style.hpp"

namespace map_style_tests
{
UNIT_TEST(WinterStyleVariants)
{
  TEST_EQUAL(MapStyleWinterLight, 7, ());
  TEST_EQUAL(MapStyleWinterDark, 8, ());
  TEST(!MapStyleIsDark(MapStyleWinterLight), ());
  TEST(MapStyleIsDark(MapStyleWinterDark), ());
  TEST_EQUAL(GetDarkMapStyleVariant(MapStyleWinterLight), MapStyleWinterDark, ());
  TEST_EQUAL(GetLightMapStyleVariant(MapStyleWinterDark), MapStyleWinterLight, ());
  TEST_EQUAL(MapStyleFromSettings("MapStyleWinterLight"), MapStyleWinterLight, ());
  TEST_EQUAL(MapStyleFromSettings("MapStyleWinterDark"), MapStyleWinterDark, ());
  TEST_EQUAL(MapStyleToString(MapStyleWinterLight), "MapStyleWinterLight", ());
  TEST_EQUAL(MapStyleToString(MapStyleWinterDark), "MapStyleWinterDark", ());
}

UNIT_TEST(ExistingStyleIdsRemainStable)
{
  TEST_EQUAL(MapStyleDefaultLight, 0, ());
  TEST_EQUAL(MapStyleDefaultDark, 1, ());
  TEST_EQUAL(MapStyleMerged, 2, ());
  TEST_EQUAL(MapStyleVehicleLight, 3, ());
  TEST_EQUAL(MapStyleVehicleDark, 4, ());
  TEST_EQUAL(MapStyleOutdoorsLight, 5, ());
  TEST_EQUAL(MapStyleOutdoorsDark, 6, ());
}
}  // namespace map_style_tests
