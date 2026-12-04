"""Player-facing RealScale branding, canonical presets and legacy compatibility."""
import json
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "neoforge/src/main/resources"
WORLD = RES / "data/realscale/worldgen/world_preset"
TAG_ROOT = RES / "data/minecraft/tags/worldgen/world_preset"

OLD = [
    "tva_sacred_timeline_three_realms",
    "tva_alpine_three_realms",
    "tva_canyon_three_realms",
    "tva_measured_three_realms",
    "tva_cave_ocean_ecology_test_three_realms",
]
NEW = [
    "natural_automate_three_realms",
    "natural_three_realms",
    "alpine_three_realms",
    "canyon_three_realms",
    "measured_three_realms",
    "cave_ocean_ecology_three_realms",
]
CANONICAL = {
    "natural_three_realms": "tva_natural_smoothed",
    "alpine_three_realms": "tva_alpine_fitted",
    "canyon_three_realms": "tva_canyon_fitted",
    "glacial_three_realms": "tva_glacial_fitted",
    "volcanic_three_realms": "tva_volcanic_fitted",
    "karst_three_realms": "tva_karst_fitted",
    "dune_three_realms": "tva_dune_fitted",
}
SHARED_BIOME_CHAIN = [
    "realscale:sky_ocean",
    "realscale:geo_wonders_opt_in",
    "realscale:natural_ecotones",
    "realscale:cave_depth_habitats",
    "minecraft:multi_noise",
]


def read(path):
    return json.loads(path.read_text(encoding="utf-8"))


def source_chain(source):
    chain = []
    while isinstance(source, dict):
        chain.append(source.get("type"))
        if "source" not in source:
            break
        source = source["source"]
    return chain


class RealScaleBrandingAndSaveCompatibility(unittest.TestCase):
    def test_new_world_menu_exposes_only_the_unified_natural_automate_profile(self):
        menu = ["realscale:natural_automate_three_realms"]
        for name in ("normal", "extended"):
            tag = read(TAG_ROOT / (name + ".json"))
            self.assertEqual(tag["values"], menu)
            self.assertEqual(len(set(tag["values"])), 1)
            self.assertNotIn("realscale:usgs_big_sur", tag["values"])

    def test_geomorph_preview_is_packaged_but_hidden_from_both_world_menus(self):
        self.assertTrue((WORLD / "georeal_ultimate_geomorph_preview.json").is_file())
        for menu in ("normal.json", "extended.json"):
            self.assertNotIn("realscale:georeal_ultimate_geomorph_preview", read(TAG_ROOT / menu)["values"])

    def test_natural_baseline_and_six_fitted_presets_remain_packaged_but_hidden(self):
        names = ("natural_three_realms", "alpine_three_realms", "canyon_three_realms",
                 "glacial_three_realms", "volcanic_three_realms", "karst_three_realms",
                 "dune_three_realms")
        for name in names:
            with self.subTest(preset=name):
                self.assertTrue((WORLD / (name + ".json")).is_file(), name)
                for menu in ("normal.json", "extended.json"):
                    self.assertNotIn("realscale:" + name, read(TAG_ROOT / menu)["values"])

    def test_natural_automate_is_the_single_public_composite_over_the_natural_base(self):
        world = read(WORLD / "natural_automate_three_realms.json")
        overworld = world["dimensions"]["minecraft:overworld"]
        self.assertEqual(overworld["generator"]["settings"], "realscale:natural_automate_v2")
        self.assertEqual(
            source_chain(overworld["generator"]["biome_source"]),
            ["realscale:sky_ocean", "realscale:geo_wonders_opt_in",
             "realscale:natural_ecotones", "realscale:cave_depth_habitats",
             "minecraft:multi_noise"],
        )
        noise = read(RES / "data/realscale/worldgen/noise_settings/natural_automate_v2.json")
        self.assertEqual(
            noise["noise_router"]["temperature"]["adjusted"]["height_signal"],
            "realscale:natural_automate/height_signal",
        )
        height=read(RES / "data/realscale/worldgen/density_function/natural_automate/height_signal.json")
        self.assertEqual(height["type"],"realscale:measured_horizontal_memo")
        self.assertEqual(height["input"]["type"],"minecraft:cache_2d")
        morphology=height["input"]["argument"]
        self.assertEqual(morphology["type"],"realscale:terrain_archetype")
        self.assertEqual(morphology["family"],"natural_automate")
        self.assertEqual(morphology["base"],"realscale:tva_natural_smoothed/height_signal")
        environment=morphology["environment"]
        self.assertEqual(environment["region_selector"]["noise"],"minecraft:offset")
        self.assertEqual(environment["temperature"]["noise"],"minecraft:temperature")
        self.assertEqual(environment["humidity"]["noise"],"minecraft:vegetation")

    def test_terrain_lab_exposes_only_the_unified_engine_and_migrates_legacy_drafts(self):
        client=(ROOT/"neoforge/src/main/java/org/realscale/neoforge/RealScaleTerrainLabClient.java").read_text()
        screen=client.split("public static Screen createScreen(Screen parent)",1)[1]
        self.assertNotIn("World Generation Profile",screen)
        self.assertNotIn("familyCategory(",screen)
        self.assertIn("Natural Automate | Unified World Engine",screen)
        self.assertIn('d.profiles.put(d.preset, FamilySettings.fromDraft(d));',client)
        self.assertIn('d.preset = "natural_automate";',client)

    def test_natural_automate_enables_the_expanded_default_cave_network(self):
        noise=read(RES/"data/realscale/worldgen/noise_settings/natural_automate_v2.json")
        final=noise["noise_router"]["final_density"]
        self.assertEqual(final["type"],"realscale:grand_overworld_caverns")
        self.assertIs(final.get("gallery_v2"),True)
        legacy=read(RES/"data/realscale/worldgen/noise_settings/natural_automate.json")
        self.assertFalse(legacy["noise_router"]["final_density"].get("gallery_v2",False))

    def test_natural_automate_has_bilingual_player_facing_name(self):
        for name in ("en_us.json", "zh_cn.json"):
            labels = read(RES / "assets/minecraft/lang" / name)
            self.assertIn("RealScale", labels["generator.realscale.natural_automate_three_realms"])

    def test_six_fitted_presets_share_universal_biome_layers(self):
        for name, settings_id in CANONICAL.items():
            if name == "natural_three_realms":
                continue
            with self.subTest(preset=name):
                world = read(WORLD / (name + ".json"))
                overworld = world["dimensions"]["minecraft:overworld"]
                self.assertEqual(overworld["generator"]["settings"], "realscale:" + settings_id)
                self.assertEqual(
                    source_chain(overworld["generator"]["biome_source"]),
                    SHARED_BIOME_CHAIN,
                )
                self.assertEqual(overworld["type"], "realscale:realism_max_overworld")
                self.assertIn("minecraft:the_nether", world["dimensions"])
                self.assertIn("minecraft:the_end", world["dimensions"])

    def test_unmodified_default_and_usgs_worldgen_resources(self):
        # Git blob identities from the clean Natural + original USGS release
        # candidate. These lock the *bytes*, not just the JSON shape.
        import hashlib

        expected = {
            "data/realscale/worldgen/world_preset/natural_three_realms.json":
                "563ed6ca4b0fd09b6ae1aa05854c834908690f23",
            "data/realscale/worldgen/world_preset/usgs_big_sur.json":
                "97be6c20ed9dfc5d8d51287282df3b516d7cf461",
            "data/realscale/worldgen/noise_settings/tva_natural_smoothed.json":
                "451da951d80f30b50b230e51cf671c98faf923fc",
            "data/realscale/worldgen/noise_settings/usgs_big_sur.json":
                "2a56e3e6dfae35ef165286a814e2277aee4b7ff6",
        }
        for path, sha in expected.items():
            raw = (RES / path).read_bytes()
            git_blob = hashlib.sha1(b"blob " + str(len(raw)).encode() + bytes((0,)) + raw).hexdigest()
            self.assertEqual(git_blob, sha, path)

    def test_restored_fitted_labels_explicitly_say_experimental(self):
        for name in ("en_us.json", "zh_cn.json"):
            labels = read(RES / "assets/minecraft/lang" / name)
            for preset in CANONICAL:
                if preset == "natural_three_realms":
                    continue
                label = labels["generator.realscale." + preset]
                self.assertTrue(("Experimental" in label) or ("实验" in label), (name, preset))

    def test_six_fitted_modes_change_only_overworld_noise_settings(self):
        reference = None
        for name in (
            "alpine_three_realms",
            "canyon_three_realms",
            "glacial_three_realms",
            "volcanic_three_realms",
            "karst_three_realms",
            "dune_three_realms",
        ):
            with self.subTest(preset=name):
                world = read(WORLD / (name + ".json"))
                dimensions = world["dimensions"]
                self.assertEqual(set(dimensions), {
                    "minecraft:overworld", "minecraft:the_nether", "minecraft:the_end"
                })
                self.assertEqual(
                    dimensions["minecraft:overworld"]["generator"]["biome_source"]["type"],
                    "realscale:sky_ocean",
                )
                comparable = json.loads(json.dumps(dimensions))
                comparable["minecraft:overworld"]["generator"]["settings"] = "__FITTED_ARCHETYPE__"
                if reference is None:
                    reference = comparable
                else:
                    self.assertEqual(
                        comparable,
                        reference,
                        "terrain presets must share universal biome/structure and cross-realm wiring",
                    )

    def test_optional_special_presets_are_hidden_not_deleted(self):
        menu = read(TAG_ROOT / "normal.json")["values"]
        for name in ("cave_ocean_ecology_three_realms",):
            self.assertTrue((WORLD / (name + ".json")).is_file(), name)
            self.assertNotIn("realscale:" + name, menu)

    def test_six_fitted_profiles_have_real_source_provenance_and_no_raw_grid(self):
        profile_root = ROOT / "research/v1.1/profiles"
        provenance = read(profile_root / "terrain-profile-provenance.json")
        self.assertEqual(provenance["profile_count"], 6)
        self.assertFalse(provenance["raw_dem_grids_embedded"])
        targets = {
            "everest_himalaya": "alpine",
            "grand_canyon": "canyon",
            "yosemite_glacial_valley": "glacial",
            "hawaii_volcanic": "volcanic",
            "guilin_karst": "karst",
            "namib_dunes": "dune",
        }
        for target, family in targets.items():
            with self.subTest(target=target):
                profile = read(profile_root / (target + ".json"))
                self.assertEqual(profile["family"], family)
                self.assertEqual(profile["source"]["source_dataset"], "Copernicus DEM GLO-90")
                self.assertEqual(profile["source"]["vertical_datum"], "EGM2008")
                self.assertEqual(len(profile["source"]["sha256"]), 64)
                self.assertEqual(len(profile["source"]["source_tile_sha256"]), 64)
                self.assertFalse(profile["generation_contract"]["raw_elevation_samples_embedded"])
                self.assertIn("relief_gain", profile["fit_parameters"])
                self.assertGreater(profile["observed_statistics"]["relief_p95_minus_p05_m"], 0)

    def test_runtime_density_kernels_use_the_fitted_profile_coefficients(self):
        profile_targets = {
            "alpine_three_realms": ("everest_himalaya", "tva_alpine_fitted"),
            "canyon_three_realms": ("grand_canyon", "tva_canyon_fitted"),
            "glacial_three_realms": ("yosemite_glacial_valley", "tva_glacial_fitted"),
            "volcanic_three_realms": ("hawaii_volcanic", "tva_volcanic_fitted"),
            "karst_three_realms": ("guilin_karst", "tva_karst_fitted"),
            "dune_three_realms": ("namib_dunes", "tva_dune_fitted"),
        }
        profiles_root = ROOT / "research/v1.1/profiles"
        density_root = RES / "data/realscale/worldgen/density_function"
        for preset, (target, settings_id) in profile_targets.items():
            with self.subTest(preset=preset):
                profile = read(profiles_root / (target + ".json"))
                density = read(density_root / settings_id / "height_signal.json")
                fit = profile["fit_parameters"]
                self.assertEqual(density["family"], profile["family"])
                self.assertEqual(density["dominant_wavelength_m"], fit["dominant_wavelength_m"])
                self.assertEqual(density["relief_gain"], fit["relief_gain"])
                self.assertAlmostEqual(density["dune_axis_radians"], fit["dune_axis_radians"], places=5)
                self.assertEqual(density["macro_gain"], fit["macro_gain"])
                self.assertEqual(density["cliff_index"], fit["cliff_index"])
                self.assertEqual(density["valley_index"], fit["valley_index"])

    def test_legacy_world_preset_ids_remain_loadable(self):
        for old in OLD:
            self.assertTrue((WORLD / (old + ".json")).is_file(), old)

    def test_player_visible_localizations_exclude_unrelated_brand(self):
        for name in ("en_us.json", "zh_cn.json"):
            labels = read(RES / "assets/minecraft/lang" / name)
            # Legacy labels remain available for saved-world compatibility;
            # canonical fitted presets intentionally add their reference region.
            for old in OLD:
                self.assertIn("RealScale", labels["generator.realscale." + old])
                self.assertNotIn("TVA", labels["generator.realscale." + old])
            for preset in CANONICAL:
                self.assertIn("RealScale", labels["generator.realscale." + preset])
                self.assertNotIn("TVA", labels["generator.realscale." + preset])

    def test_mod_name_and_archive_name_are_realscale_only(self):
        gradle = (ROOT / "neoforge/build.gradle").read_text()
        toml = (RES / "META-INF/neoforge.mods.toml").read_text()
        self.assertIn("2.0.0-preview.2-test.12", gradle)
        self.assertIn('version="2.0.0-preview.2-test.12"', toml)
        self.assertIn("RealScale-NeoForge-1.21.1", gradle)
        self.assertNotIn("TVA", toml)
        self.assertNotIn("RealScale-TVA", gradle)

    def test_dh_chunky_compat_is_embedded_in_realscale(self):
        compat = ROOT / "neoforge/src/main/java/org/realscale/neoforge/compat/dhchunky"
        self.assertTrue((compat / "ChunkyBridgeMetrics.java").is_file())
        self.assertTrue((compat / "DhChunkyGuardCommands.java").is_file())
        self.assertTrue((compat / "mixin/ChunkyLifecycleSetupMixin.java").is_file())
        self.assertTrue((compat / "mixin/DhChunkyMixinConfigPlugin.java").is_file())
        self.assertTrue((RES / "realscale.dhchunky.mixins.json").is_file())

        mod_source = (ROOT / "neoforge/src/main/java/org/realscale/neoforge/RealScaleMod.java").read_text()
        self.assertIn("DhChunkyGuardCommands::registerCommands", mod_source)

        meta = (RES / "META-INF/neoforge.mods.toml").read_text()
        self.assertIn('modId="distanthorizons"', meta)
        self.assertIn('modId="chunky"', meta)
        self.assertIn('modId="dhchunkyguard"', meta)
        self.assertIn('config="realscale.dhchunky.mixins.json"', meta)

        main = read(WORLD / "natural_three_realms.json")
        self.assertEqual(
            main["dimensions"]["minecraft:overworld"]["type"],
            "realscale:realism_max_overworld",
        )

if __name__ == "__main__":
    unittest.main()
