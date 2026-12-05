from pathlib import Path
import ast
import importlib.util
import re
import unittest


ROOT = Path(__file__).resolve().parents[1]
BUILD_GRADLE = (ROOT / "neoforge" / "build.gradle").read_text(encoding="utf-8")
SMOKE = (ROOT / "qa" / "neoforge" / "iris_clipmap_client_smoke.py").read_text(encoding="utf-8")

SMOKE_SPEC = importlib.util.spec_from_file_location(
    "iris_clipmap_client_smoke", ROOT / "qa" / "neoforge" / "iris_clipmap_client_smoke.py"
)
SMOKE_MODULE = importlib.util.module_from_spec(SMOKE_SPEC)
SMOKE_SPEC.loader.exec_module(SMOKE_MODULE)
WORKFLOW = (ROOT / ".github" / "workflows" / "clipmap-iris-render-smoke.yml").read_text(encoding="utf-8")
IRIS_MIXIN = (ROOT / "neoforge" / "src" / "main" / "java" / "org" / "realscale" / "neoforge" / "mixin" / "IrisGeometryClipmapMixin.java").read_text(encoding="utf-8")
IRIS_FAR_MIXIN = (ROOT / "neoforge" / "src" / "main" / "java" / "org" / "realscale" / "neoforge" / "mixin" / "IrisCameraFarUniformMixin.java").read_text(encoding="utf-8")
GEOMETRY_CLIENT = (ROOT / "neoforge" / "src" / "main" / "java" / "org" / "realscale" / "neoforge" / "client" / "clipmap" / "GeometryClipmapClient.java").read_text(encoding="utf-8")
STUDIO_CLIENT = (ROOT / "neoforge" / "src" / "main" / "java" / "org" / "realscale" / "neoforge" / "RealScaleStudioClient.java").read_text(encoding="utf-8")
IRIS_RENDERER = (ROOT / "neoforge" / "src" / "main" / "java" / "org" / "realscale" / "neoforge" / "client" / "clipmap" / "IrisNativeClipmapRenderer.java").read_text(encoding="utf-8")
IRIS_COMPAT = (ROOT / "neoforge" / "src" / "main" / "java" / "org" / "realscale" / "neoforge" / "client" / "clipmap" / "IrisRenderCompatibility.java").read_text(encoding="utf-8")


class IrisClipmapSmokeHarnessTest(unittest.TestCase):
    def test_client_smoke_script_is_valid_python(self):
        ast.parse(SMOKE, filename="iris_clipmap_client_smoke.py")

    def test_moddev_run_owns_quick_play_arguments(self):
        match = re.search(r"irisClipmapSmoke\s*\{(.*?)\n\s*\}", BUILD_GRADLE, re.S)
        self.assertIsNotNone(match, "Dedicated irisClipmapSmoke run configuration is missing")
        run = match.group(1)
        self.assertIn("client()", run)
        self.assertIn("gameDirectory = project.file('run/iris-clipmap-client')", run)
        self.assertIn("programArgument '--quickPlaySingleplayer'", run)
        self.assertIn("programArgument 'iris-clipmap-smoke'", run)

    def test_client_invokes_named_run_without_overriding_devlaunch_arguments(self):
        self.assertIn('"runIrisClipmapSmoke"', SMOKE)
        self.assertNotIn("--args=--quickPlaySingleplayer", SMOKE)

    def test_server_and_client_use_separate_game_directories(self):
        self.assertIn('SERVER = RUN', SMOKE)
        self.assertIn('CLIENT_RUN = RUN / "iris-clipmap-client"', SMOKE)
        self.assertIn('CLIENT_SAVES = CLIENT_RUN / "saves"', SMOKE)
        self.assertIn("gameDirectory = project.file('run/iris-clipmap-client')", BUILD_GRADLE)

    def test_render_gate_requires_six_levels_and_nonblank_screenshot(self):
        self.assertIn("nativeMeshesBuilt=", SMOKE)
        self.assertIn("heightRanges=", IRIS_RENDERER)
        self.assertIn('detailRingState = detailPlan == null ? "off" : "2-block"', IRIS_RENDERER)
        self.assertIn("detailRing=%s", IRIS_RENDERER)
        self.assertIn('"detailRing=2-block" in output', SMOKE)
        self.assertIn(r"levels=6", SMOKE)
        self.assertIn('["identify", "-format"', SMOKE)
        self.assertIn("validate_screenshot(first)", SMOKE)
        self.assertIn("validate_screenshot(stable)", SMOKE)

    def test_continuous_movement_requires_verified_travel_and_new_windows(self):
        self.assertIn('["xdotool", "keydown", "Control_L"]', SMOKE)
        self.assertIn('["xdotool", "keydown", "d"]', SMOKE)
        self.assertIn("def move_camera_until_horizontal_distance", SMOKE)
        self.assertIn("target_distance: float = 320.0", SMOKE)
        self.assertIn("CLIENT_CAMERA_MOVEMENT_VERIFIED", SMOKE)
        self.assertIn("def wait_for_new_complete_center", SMOKE)
        self.assertIn("moving_centres = settled_centres", SMOKE)
        self.assertIn("settled_centre in old_centres", SMOKE)
        self.assertIn("settled_centre not in settled_centres", SMOKE)
        self.assertIn("CLIENT_MOVEMENT_SETTLED_CENTER", SMOKE)
        self.assertNotIn("settled_centre != new_centre", SMOKE)
        self.assertNotIn("during 30s continuous movement", SMOKE)
        self.assertIn("IRIS_CLIPMAP_MOVEMENT_REFRESH_PASS", SMOKE)

    def test_settlement_and_color_gate_require_final_client_viewport(self):
        self.assertIn("wait_for_settled_window", SMOKE)
        self.assertIn("CLIENT_PROXY_RECEIVED", SMOKE)
        self.assertIn("nativeProxyMeshesBuilt", SMOKE)
        self.assertIn("minimum_seconds=90", SMOKE)
        self.assertIn("iris-clipmap-after-motion-final", SMOKE)
        self.assertIn("1280x360+0+0", SMOKE)
        self.assertIn("def move_camera_to_baseline", SMOKE)
        self.assertIn('["xdotool", "keydown", "a"]', SMOKE)
        self.assertIn("pulse_seconds = 0.35", SMOKE)
        self.assertIn("pulse_seconds = 0.16", SMOKE)
        self.assertIn("time.sleep(1.15)", SMOKE)
        self.assertIn("Return pulse moved away from the reference viewport", SMOKE)
        self.assertIn("CLIENT_CAMERA_RETURN_NO_MOVEMENT", SMOKE)
        self.assertIn("CLIENT_CAMERA_RETURN_STALE_TELEMETRY", SMOKE)
        self.assertIn("no_progress_count >= 4", SMOKE)
        self.assertIn("CLIENT_CAMERA_RETURN_PROGRESS", SMOKE)
        self.assertIn("tolerance: float = 8.0", SMOKE)
        self.assertIn("CLIENT_CAMERA_RETURNED_TO_BASELINE", SMOKE)
        self.assertIn("CLIENT_CAMERA_RETURN_TEST_PASS", SMOKE)
        self.assertIn("returned_center != baseline_center", SMOKE)
        self.assertIn("\"IRIS_TERRAIN_RETURN_CONTRAST_GATE\"", SMOKE)
        self.assertIn("\"IRIS_TERRAIN_MOVED_REGION_DETAIL_GATE\"", SMOKE)
        self.assertIn("terrain_color_count(moving)", SMOKE)
        self.assertIn("terrain_color_count(final_frame)", SMOKE)
        self.assertIn("minimum_seconds=90", SMOKE)
        self.assertIn("iris-clipmap-returned-to-baseline", SMOKE)

    def test_visual_quality_gates_are_deferred_until_camera_return(self):
        run_client = SMOKE[SMOKE.index("def run_client"):SMOKE.index("\ndef main")]
        self.assertIn("quality_failures: list[str] = []", run_client)
        self.assertIn("capture_natural_surface_view(", run_client)
        self.assertIn("record_quality_gate(", run_client)
        return_call = run_client.index("move_camera_to_baseline(")
        return_pass = run_client.index("CLIENT_CAMERA_RETURN_TEST_PASS")
        returned_frame = run_client.index('capture_screenshot("iris-clipmap-returned-to-baseline")')
        summary = run_client.index("IRIS_VISUAL_QUALITY_SUMMARY")
        self.assertLess(return_call, return_pass)
        self.assertLess(return_pass, returned_frame)
        self.assertLess(returned_frame, summary)
        self.assertIn(
            "Visual quality acceptance failed after camera movement and return completed",
            run_client,
        )
        self.assertNotIn("raise RuntimeError(\"Distant terrain still has excessive high-frequency texture aliasing", run_client)
        self.assertNotIn("raise RuntimeError(\"Fixed-camera terrain retains excessive mid-frequency periodic texture", run_client)
        self.assertNotIn("raise RuntimeError(\"Original terrain viewport lost contrast after movement and return", run_client)
        self.assertNotIn("raise RuntimeError(\"Original terrain viewport texture/detail changed after movement and return", run_client)
        self.assertNotIn("raise RuntimeError(\"Returned terrain viewport retains excessive mid-frequency periodic texture", run_client)
        self.assertNotIn("raise RuntimeError(\"Natural eye-level terrain lacks visible surface detail", SMOKE)

    def test_native_proxy_meshes_are_independent_and_seams_use_valid_fine_samples(self):
        self.assertIn("proxySolidBuffer", IRIS_RENDERER)
        self.assertIn("rebuildProxies(safeProxies, centerX, centerZ)", IRIS_RENDERER)
        self.assertNotIn("proxies != cachedProxies || cachedTiles", IRIS_RENDERER)
        self.assertIn("parentX = (x / parentStepCells) * parentStepCells", IRIS_RENDERER)
        self.assertIn("x, z, parentStepCells, h00, h10, h01, h11", IRIS_RENDERER)
        self.assertIn("Math.floorMod(x, parentStepCells)", (ROOT / "neoforge/src/main/java/org/realscale/neoforge/client/clipmap/ClipmapMorphMath.java").read_text(encoding="utf-8"))
        self.assertIn("detailPlan.parentStepCells()", IRIS_RENDERER)
        self.assertIn("ClipmapNearDetailRing.PAYLOAD_LEVEL_INDEX", GEOMETRY_CLIENT)
        self.assertIn("ClipmapMorphMath.parentHeight(", IRIS_RENDERER)
        self.assertIn("parentStepCells, h00, h10, h01, h11", IRIS_RENDERER)
        self.assertNotIn("parentTile.heights()", IRIS_RENDERER)
        self.assertIn("emitTriangle(water, sprites.neutral()", IRIS_RENDERER)
        self.assertIn("ClipmapSurfacePalette.waterColor()", IRIS_RENDERER)
        self.assertNotIn("sprites.water()", IRIS_RENDERER)
        self.assertIn("activeIrisExtendedFogStart", GEOMETRY_CLIENT)

    def test_modrinth_downloads_retry_transient_network_errors(self):
        self.assertIn("RETRYABLE_HTTP_CODES = {408, 425, 429, 500, 502, 503, 504, 522, 524}", SMOKE)
        self.assertIn("def open_url_with_retry(", SMOKE)
        self.assertIn("urllib.error.HTTPError", SMOKE)
        self.assertIn('error.headers.get("Retry-After")', SMOKE)
        self.assertIn("attempt={attempt + 1}/{max_attempts}", SMOKE)
        self.assertIn("time.sleep(delay)", SMOKE)
        self.assertIn("open_url_with_retry(request, timeout=60, context=url)", SMOKE)
        self.assertIn("open_url_with_retry(request, timeout=180, context=file_info[", SMOKE)

    def test_far_field_render_smoke_measures_absolute_and_normalized_texture_energy(self):
        self.assertIn("def terrain_high_frequency_metrics(", SMOKE)
        self.assertIn("def terrain_mid_frequency_metrics(", SMOKE)
        self.assertIn("TERRAIN_MID_FREQUENCY_RMS", SMOKE)
        self.assertIn("TERRAIN_MID_FREQUENCY_RATIO", SMOKE)
        self.assertIn("\"IRIS_TERRAIN_MID_FREQUENCY_PATTERN_GATE\"", SMOKE)
        self.assertIn("record_quality_gate(", SMOKE)
        self.assertIn("\"IRIS_TERRAIN_MID_FREQUENCY_RETURN_GATE\"", SMOKE)
        self.assertIn('"0x12"', SMOKE)
        self.assertIn("TERRAIN_HIGH_FREQUENCY_RMS", SMOKE)
        self.assertIn("TERRAIN_HIGH_FREQUENCY_RATIO", SMOKE)
        self.assertIn("initial_high_frequency_rms <= 0.030", SMOKE)
        self.assertIn("\"IRIS_TERRAIN_ABSOLUTE_TEXTURE_ENERGY_GATE\"", SMOKE)
        self.assertIn("\"IRIS_TERRAIN_TEXTURE_ALIASING_GATE\"", SMOKE)
        self.assertIn("max(settled_high_frequency, final_high_frequency) <= 0.18", SMOKE)
        self.assertIn('"-blur", "0x3"', SMOKE)
        self.assertIn('"1280x720+0+0"', SMOKE)
        self.assertIn('"fullscreen:false\\n"', SMOKE)
        self.assertIn('programArgument', (ROOT / "neoforge/build.gradle").read_text(encoding="utf-8"))
        self.assertIn("focus_minecraft_window()", SMOKE)

    def test_pause_menu_toggle_uses_real_window_geometry_and_upscaled_ocr(self):
        self.assertIn("def active_game_window_geometry(", SMOKE)
        self.assertIn("getactivewindow", SMOKE)
        self.assertIn('"--onlyvisible"', SMOKE)
        self.assertIn("CLIENT_WINDOW_GEOMETRY_FALLBACK", SMOKE)
        self.assertIn("OCR_USING_FULL_DISPLAY_FALLBACK", SMOKE)
        self.assertIn("def focus_minecraft_window(", SMOKE)
        self.assertIn('"windowfocus", "--sync"', SMOKE)
        self.assertIn("CLIENT_WINDOW_FOCUSED", SMOKE)
        self.assertIn("def ocr_game_window(", SMOKE)
        self.assertIn('"-resize", "200%"', SMOKE)
        self.assertIn("logical_width = window_width // gui_scale", SMOKE)
        self.assertIn("click_y = window_y + (button_y + 10) * gui_scale", SMOKE)

    def test_pause_title_ocr_uses_binary_inverted_pixel_font_crop(self):
        start = SMOKE.index("def ocr_minecraft_screenshot(")
        end = SMOKE.index("\ndef _read_window_geometry(", start)
        pause_ocr = SMOKE[start:end]
        self.assertIn('" -threshold"', pause_ocr.replace('" -threshold"', '"-threshold"'))
        self.assertIn('"-threshold", "50%"', pause_ocr)
        self.assertIn('"-negate"', pause_ocr)
        self.assertIn('"--psm", "6"', pause_ocr)

    def test_pause_menu_toggle_waits_for_actual_world_render(self):
        self.assertNotIn("CLIENT_WORLD_RENDER_READY:", GEOMETRY_CLIENT)
        self.assertIn("def ocr_loading_overlay(", SMOKE)
        self.assertIn('"-contrast-stretch", "1%x1%"', SMOKE)
        self.assertIn('["tesseract", str(crop), "stdout", "--psm", "7"]', SMOKE)
        self.assertIn('if "loading terrain" in latest:', SMOKE)
        self.assertIn("consecutive_clear >= 3", SMOKE)
        self.assertIn("def wait_until_world_rendered(", SMOKE)
        self.assertIn("wait_until_world_rendered()", SMOKE)

    def test_real_client_exercises_pause_menu_geometry_clipmap_toggle(self):
        self.assertIn("CLIENT_PAUSE_MENU_UI_INITIALIZED:", STUDIO_CLIENT)
        self.assertIn("CLIENT_PAUSE_MENU_TOGGLE_UPDATED:", STUDIO_CLIENT)
        self.assertIn("def wait_for_pause_screen(lines:", SMOKE)
        self.assertIn("def capture_minecraft_screenshot(", SMOKE)
        self.assertIn('["xdotool", "key", "--clearmodifiers", "F2"]', SMOKE)
        self.assertIn("PAUSE_SCREEN_OCR_VERIFIED:", SMOKE)
        self.assertIn('"-crop",', SMOKE)
        self.assertIn('"--psm", "6"', SMOKE)
        self.assertIn("crop_width = int(width * 0.28)", SMOKE)
        self.assertIn("crop_height = int(height * 0.14)", SMOKE)
        self.assertIn("crop_y = int(height * 0.055)", SMOKE)
        self.assertIn("def pause_title_ocr_matches(", SMOKE)
        self.assertIn('_ocr_edit_distance(words[0], "game") <= 2', SMOKE)
        self.assertIn('_ocr_edit_distance(words[1], "menu") <= 3', SMOKE)
        self.assertIn("recognized_title = pause_title_ocr_matches(visible_text)", SMOKE)
        self.assertIn("validate_screenshot(image, min_width=640, min_height=360)", SMOKE)
        self.assertIn("def click_pause_menu_toggle(", SMOKE)
        self.assertIn('["xdotool", "click", "1"]', SMOKE)
        self.assertIn("position_pointer=True", SMOKE)
        self.assertIn("CLIENT_PAUSE_MENU_UI_INITIALIZED:", SMOKE)
        self.assertIn("CLIENT_PAUSE_MENU_TOGGLE_UPDATED:", SMOKE)
        self.assertIn("def test_pause_menu_geometry_clipmap_toggle(", SMOKE)
        self.assertIn("CLIPMAP_PAUSE_MENU_TOGGLE_PASS", SMOKE)
        self.assertIn('"OFF"', SMOKE)
        self.assertIn('"ON"', SMOKE)
        self.assertIn("[RealScale] Clipmap: OFF", SMOKE)
        self.assertIn("[RealScale] Clipmap: ON", SMOKE)
        self.assertEqual(
            SMOKE.count('["xdotool", "mousemove", str(click_x), str(click_y)]'), 2
        )
        self.assertNotIn('["xdotool", "mousemove", "--sync", str(click_x), str(click_y)]', SMOKE)
        self.assertEqual(SMOKE.count('click_pause_menu_toggle(click_x, click_y)'), 2)

    def test_eye_level_capture_waits_for_complete_lods_and_proxies(self):
        self.assertIn("capture_natural_surface_view(", SMOKE)
        self.assertIn("iris-clipmap-natural-eye-level", SMOKE)
        self.assertIn("wait_for_complete_surface_assets", SMOKE)
        self.assertIn("NATURAL_VIEW_ASSETS_SETTLED", SMOKE)
        self.assertIn("nativeProxyMeshesBuilt", SMOKE)
        self.assertIn("terrain_color_count", SMOKE)
        self.assertIn("TERRAIN_VIEWPORT_COLOR_COUNT", SMOKE)
        self.assertIn("\"IRIS_NATURAL_EYE_LEVEL_DETAIL_GATE\"", SMOKE)
        self.assertIn("contrast >= 0.055 and colors >= 16", SMOKE)
        self.assertIn("\"IRIS_TERRAIN_INITIAL_CONTRAST_GATE\"", SMOKE)
        self.assertIn("initial_contrast >= 0.055", SMOKE)
        self.assertIn("minimum_seconds=60", SMOKE)

    def test_all_lods_use_stable_neutral_uv_patch_and_procedural_materials(self):
        self.assertNotIn("MAX_TEXTURED_DETAIL_LEVEL", IRIS_RENDERER)
        self.assertNotIn("sprites.forMaterial(", IRIS_RENDERER)
        self.assertNotIn("ClipmapSurfacePalette.materialAt(", IRIS_RENDERER)
        self.assertIn("ClipmapSurfacePalette.terrainColorAt(", IRIS_RENDERER)
        self.assertIn("worldX, worldZ, spacing", IRIS_RENDERER)
        self.assertIn("sprites.neutral()", IRIS_RENDERER)
        self.assertIn("Blocks.WHITE_CONCRETE.defaultBlockState()", IRIS_RENDERER)
        self.assertEqual(2, IRIS_RENDERER.count("ClipmapTriangleUv.computeNeutralTriangleWorldAlignedInto("))
        self.assertNotIn("computeTerrainUvs", IRIS_RENDERER)
        self.assertNotIn("ClipmapTriangleUv.computeWorldAlignedInto(", IRIS_RENDERER)
        self.assertNotIn("ClipmapTriangleUv.computeCellAlignedInto(", IRIS_RENDERER)
        self.assertNotIn("worldHalfExtent", IRIS_RENDERER)
        self.assertNotIn("triangleUvs[0] = 8.0f", IRIS_RENDERER)
        self.assertIn("emitTriangle(water, sprites.neutral()", IRIS_RENDERER)
        palette = (ROOT / "neoforge/src/main/java/org/realscale/neoforge/client/clipmap/ClipmapSurfacePalette.java").read_text(
            encoding="utf-8"
        )
        self.assertIn("complete terrain colors", palette)
        self.assertIn("actual grass, dry-ground, rock, sand and snow material", palette)
        self.assertNotIn("near-neutral multipliers", palette)

    def test_native_terrain_uses_compact_neutral_uv_patch_and_procedural_palette(self):
        self.assertIn("ClipmapRingMesh.surfaceIndices(cells, holeRadius)", IRIS_RENDERER)
        self.assertIn("ClipmapTriangleUv.computeNeutralTriangleWorldAlignedInto(", IRIS_RENDERER)
        self.assertIn("int spacing = tile.cellSpacingBlocks()", IRIS_RENDERER)
        self.assertIn("x, z, spacing, triangleUvs", IRIS_RENDERER)
        self.assertNotIn("computeTerrainUvs", IRIS_RENDERER)
        self.assertNotIn("ClipmapTriangleUv.computeWorldAlignedInto(", IRIS_RENDERER)
        self.assertIn("ClipmapSurfacePalette.terrainColorAt(", IRIS_RENDERER)
        self.assertIn("worldX, worldZ, spacing", IRIS_RENDERER)
        self.assertIn("sprites.neutral()", IRIS_RENDERER)
        self.assertNotIn("sprites.forMaterial(", IRIS_RENDERER)
        self.assertNotIn("ClipmapSurfacePalette.materialAt(", IRIS_RENDERER)
        self.assertNotIn("sprites.white()", IRIS_RENDERER)
        uv = (ROOT / "neoforge/src/main/java/org/realscale/neoforge/client/clipmap/ClipmapTriangleUv.java").read_text(
            encoding="utf-8"
        )
        self.assertIn("NEUTRAL_UV_CENTER = 7.5f", uv)
        self.assertIn("NEUTRAL_UV_HALF_RANGE = 0.0625f", uv)
        self.assertIn("computeCellAlignedPatchInto", uv)
        self.assertIn("sprite.getU(u), sprite.getV(v)", IRIS_RENDERER)

    def test_iris_native_terrain_populates_shaderpack_block_metadata(self):
        self.assertIn("IrisRenderCompatibility.blockStateId(", IRIS_RENDERER)
        self.assertIn("IrisRenderCompatibility.beginBlock(", IRIS_RENDERER)
        self.assertIn("IrisRenderCompatibility.endBlock(", IRIS_RENDERER)
        self.assertIn("Blocks.WHITE_CONCRETE.defaultBlockState()", IRIS_RENDERER)
        self.assertIn("Blocks.WATER.defaultBlockState()", IRIS_RENDERER)
        self.assertIn("BlockSensitiveBufferBuilder", IRIS_COMPAT)
        self.assertIn("WorldRenderingSettings", IRIS_COMPAT)
        self.assertIn("getBlockStateIds", IRIS_COMPAT)

    def test_shadow_disabled_diagnostic_changes_only_clipmap_shadow_pass(self):
        self.assertIn("IRIS_SHADOW_PASS_ENABLED", GEOMETRY_CLIENT)
        self.assertIn('System.getProperty("realscale.experimental.geometryclipmap.irisShadowPass", "true")', GEOMETRY_CLIENT)
        self.assertIn("iris.shadowPass() && !IRIS_SHADOW_PASS_ENABLED", GEOMETRY_CLIENT)
        self.assertIn('systemProperty \'realscale.experimental.geometryclipmap.irisShadowPass\'', BUILD_GRADLE)
        self.assertIn('"-PrealscaleIrisShadowPass=false"', SMOKE)
        self.assertIn("IRIS_CLIPMAP_SHADOW_PASS_SKIPPED_DIAGNOSTIC", GEOMETRY_CLIENT)

    def test_iris_native_draw_uses_portable_terrain_stage_events(self):
        self.assertIn("prepareIrisFrameFog", IRIS_MIXIN)
        self.assertNotIn("ShaderInstance;clear()V", IRIS_MIXIN)
        self.assertIn("RenderLevelStageEvent.Stage.AFTER_SOLID_BLOCKS", GEOMETRY_CLIENT)
        self.assertIn("RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS", GEOMETRY_CLIENT)
        self.assertIn("RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS", GEOMETRY_CLIENT)
        self.assertIn("event.getModelViewMatrix(), event.getProjectionMatrix()", GEOMETRY_CLIENT)
        self.assertIn("submitted && !iris.shadowPass() && !firstIrisRenderSubmitted", GEOMETRY_CLIENT)

    def test_iris_native_draw_rebinds_iris_shader_and_vertex_format(self):
        self.assertIn("terrainVertexFormat()", IRIS_COMPAT)
        self.assertIn('IrisVertexFormats', IRIS_COMPAT)
        self.assertIn("IrisRenderCompatibility.terrainVertexFormat()", IRIS_RENDERER)
        self.assertIn("renderType.setupRenderState()", IRIS_RENDERER)
        self.assertIn("shader.setDefaultUniforms(VertexFormat.Mode.TRIANGLES,", IRIS_RENDERER)
        self.assertEqual(5, IRIS_RENDERER.count("VertexFormat.Mode.TRIANGLES, irisTerrainFormat"))
        self.assertNotIn("VertexFormat.Mode.QUADS, irisTerrainFormat", IRIS_RENDERER)
        self.assertLess(IRIS_RENDERER.index("shader.setDefaultUniforms("),
                        IRIS_RENDERER.index("shader.apply()"))
        self.assertIn("drawProjection = activeIrisProjectionTarget;", GEOMETRY_CLIENT)
        self.assertIn("GL15.GL_SAMPLES_PASSED", IRIS_RENDERER)
        self.assertIn("FAR_SOLID_VISIBLE_SAMPLES=", IRIS_RENDERER)
        self.assertIn("FAR_WATER_VISIBLE_SAMPLES=", IRIS_RENDERER)
        self.assertIn("FAR_(?:SOLID|WATER)_VISIBLE_SAMPLES=", SMOKE)
        self.assertIn("IRIS_CAMERA_FAR_MIXIN_HIT", IRIS_FAR_MIXIN)
        self.assertIn("IRIS_CAMERA_FAR_EXTENDED", IRIS_FAR_MIXIN)
        self.assertIn("IRIS_FOG_RANGE original=", GEOMETRY_CLIENT)
        self.assertIn("IRIS_FOG_RANGE original=", SMOKE)
        self.assertIn("cameraY=", IRIS_RENDERER)
        self.assertIn("2200.0 <= float(m.group(2)) <= 2500.0", SMOKE)
        self.assertIn("drawWithVisibilityProbe(farSolidBuffer", IRIS_RENDERER)
        self.assertIn("BufferBuilder target = detailPlan == null && level == 0", IRIS_RENDERER)
        self.assertIn("appendTerrain(detailTile, 0", IRIS_RENDERER)
        self.assertIn("cachedDetailTile", IRIS_RENDERER)
        self.assertIn("ClipmapNearDetailRing.mainHoleRadiusCells(", IRIS_RENDERER)
        self.assertIn("irisFarDistanceBlocks(int vanillaFar)", GEOMETRY_CLIENT)
        self.assertIn("not camera_prepared or not visible_samples_ready()", SMOKE)
        self.assertIn("shader.apply()", IRIS_RENDERER)
        self.assertIn("shader.clear()", IRIS_RENDERER)
        self.assertIn("renderType.clearRenderState()", IRIS_RENDERER)
        self.assertNotIn(".setOverlay(NO_OVERLAY)", IRIS_RENDERER)
        self.assertIn("GL_INVALID_OPERATION in glUniform(program not linked)", SMOKE)

    def test_camera_telemetry_regexes_parse_actual_markers(self):
        self.assertIn(r'logged in with entity id \d+', SMOKE)
        self.assertIn(r'CLIENT_CAMERA_VANTAGE_READY:\s*x=', SMOKE)
        self.assertIn(r'pitch=([-+0-9.]+)\s+yaw=([-+0-9.]+)', SMOKE)

        self.assertIn("CLIENT_CAMERA_POSE_VERIFIED", SMOKE)
        self.assertIn("expected_pose = (0.5, 2304.9, 1.5, 35.0, 45.0)", SMOKE)
        self.assertIn("CLIENT_CAMERA_PIN_RELEASED_FOR_MOVEMENT", SMOKE)
        self.assertIn("smokeCameraMovementStarted", GEOMETRY_CLIENT)
        self.assertIn("minecraft.options.keyRight.isDown()", GEOMETRY_CLIENT)
        self.assertIn("minecraft.player.setDeltaMovement(0.0, 0.0, 0.0)", GEOMETRY_CLIENT)
        self.assertIn(r'CLIENT_CAMERA_POSITION:\s*x=', SMOKE)
        self.assertIn("def latest_camera_sample(", SMOKE)
        self.assertIn(r"sampleNanos=(\d+)", SMOKE)
        self.assertIn("def wait_for_camera_sample_after(", SMOKE)
        self.assertIn("sample[1] > previous_sample_nanos", SMOKE)
        self.assertIn("CLIENT_CAMERA_POSITION:", GEOMETRY_CLIENT)
        self.assertIn("sampleNanos=%d", GEOMETRY_CLIENT)
        self.assertIn("lastSmokeCameraTelemetryNanos", GEOMETRY_CLIENT)
        self.assertIn("stableSamples={stable_samples}", SMOKE)

    def test_client_moves_camera_above_spawn_terrain_before_visual_capture(self):
        self.assertIn("def prepare_open_rendering_view", SMOKE)
        self.assertNotIn("def read_debug_camera_y()", SMOKE)
        self.assertIn("Loaded 2 advancements", SMOKE)
        self.assertIn("CLIENT_CAMERA_VANTAGE_READY", SMOKE)
        self.assertIn("CLIENT_CAMERA_VERIFIED", SMOKE)
        self.assertIn("ascent_deadline", SMOKE)
        self.assertIn("CLIENT_CAMERA_TARGET_REACHED", SMOKE)
        self.assertNotIn("time.sleep(25)", SMOKE)
        self.assertIn('["xdotool", "click", "--repeat", "24", "--delay", "20", "4"]', SMOKE)
        self.assertIn('["xdotool", "keydown", "space"]', SMOKE)
        self.assertIn('["xdotool", "keydown", "Control_L"]', SMOKE)
        self.assertIn("SMOKE_CAMERA ? 2300.0 : 1100.0", GEOMETRY_CLIENT)
        self.assertIn("realscale.experimental.geometryclipmap.smokeCamera", GEOMETRY_CLIENT)
        self.assertRegex(GEOMETRY_CLIENT, r"minecraft\.player\.setXRot\([0-9.]+f\)")
        self.assertIn("SMOKE_CAMERA_X = 0.5d", GEOMETRY_CLIENT)
        self.assertIn("SMOKE_CAMERA_Y = 2304.9d", GEOMETRY_CLIENT)
        self.assertIn("SMOKE_CAMERA_Z = 1.5d", GEOMETRY_CLIENT)
        self.assertIn("minecraft.player.setPos(", GEOMETRY_CLIENT)
        self.assertIn("realscale.experimental.geometryclipmap.smokeCamera=true", SMOKE)
        self.assertIn('rcon.send("setworldspawn 0 1200 0")', SMOKE)
        self.assertIn('"gamemode=spectator\\n"', SMOKE)
        self.assertIn('"force-gamemode=true\\n"', SMOKE)
        run_client = SMOKE[SMOKE.index("def run_client"):SMOKE.index("def main")]
        self.assertLess(
            run_client.index("prepare_open_rendering_view(client_latest, lines)"),
            run_client.index("capture_natural_surface_view("),
            "The camera must be moved to the terrain viewing position before the visual capture gate",
        )

    def test_client_dismisses_experimental_world_warning_before_draw_gate(self):
        self.assertIn("def inspect_experimental_warning()", SMOKE)
        self.assertIn("def parse_experimental_warning_button_point(", SMOKE)
        self.assertIn('crop_x = window_x + round(window_width * 0.484375)', SMOKE)
        self.assertIn('"-threshold", threshold', SMOKE)
        self.assertIn('"-resize", "400%"', SMOKE)
        self.assertIn('button_crop = BUILD / "experimental-warning-button-crop.png"', SMOKE)
        self.assertIn('["tesseract", str(enlarged), "stdout", "--psm", psm, "tsv"]', SMOKE)
        self.assertIn("focus_minecraft_window()", SMOKE[SMOKE.index("def dismiss_experimental_warning"):SMOKE.index("def validate_screenshot")])
        self.assertIn('["xdotool", "mousemove", str(click_x), str(click_y)]', SMOKE)
        self.assertNotIn("window_width // 2", SMOKE[SMOKE.index("def dismiss_experimental_warning"):SMOKE.index("def validate_screenshot")])
        self.assertIn("EXPERIMENTAL_WARNING_SCREEN_CAPTURED", SMOKE)
        self.assertIn("EXPERIMENTAL_SETTINGS_WARNING_DISMISSED", SMOKE)
        self.assertIn("experimental-warning-screen.png", SMOKE)
        self.assertIn("xdotool", WORKFLOW)
        self.assertIn("tesseract-ocr", WORKFLOW)

    def test_confirmation_button_ocr_parses_tesseract_tsv_bounds(self):
        rows = [
            "level\tpage_num\tblock_num\tpar_num\tline_num\tword_num\tleft\ttop\twidth\theight\tconf\ttext",
            "5\t1\t1\t1\t1\t1\t800\t900\t12\t20\t96.0\tI",
            "5\t1\t1\t1\t1\t2\t820\t900\t42\t20\t96.0\tknow",
            "5\t1\t1\t1\t1\t3\t870\t900\t38\t20\t96.0\twhat",
            "5\t1\t1\t1\t1\t4\t914\t900\t24\t20\t96.0\tI'm",
            "5\t1\t1\t1\t1\t5\t944\t900\t32\t20\t96.0\tdoing!",
        ]
        point = SMOKE_MODULE.parse_experimental_warning_button_point(
            "\n".join(rows), scale=2.0
        )
        self.assertEqual(point, (444, 455))

    def test_confirmation_button_ocr_rejects_unrelated_screen_text(self):
        rows = [
            "level\tpage_num\tblock_num\tpar_num\tline_num\tword_num\tleft\ttop\twidth\theight\tconf\ttext",
            "5\t1\t1\t1\t1\t1\t800\t900\t30\t20\t96.0\tBack",
            "5\t1\t1\t1\t1\t2\t840\t900\t30\t20\t96.0\tto",
            "5\t1\t1\t1\t1\t3\t880\t900\t60\t20\t96.0\tsafety",
        ]
        self.assertIsNone(
            SMOKE_MODULE.parse_experimental_warning_button_point(
                "\n".join(rows), scale=2.0
            )
        )

    def test_surface_asset_wait_includes_snapshot_from_final_pause_menu_enable(self):
        toggle_start = SMOKE.index("def test_pause_menu_geometry_clipmap_toggle")
        toggle_end = SMOKE.index("def parse_experimental_warning_button_point", toggle_start)
        toggle = SMOKE[toggle_start:toggle_end]
        self.assertIn("before_on_again = len(lines)", toggle)
        self.assertIn("return before_on_again", toggle)

        capture_start = SMOKE.index("def capture_natural_surface_view")
        capture_end = SMOKE.index("def prepare_open_rendering_view", capture_start)
        capture = SMOKE[capture_start:capture_end]
        self.assertIn("wait_for_complete_surface_assets(proc, lines, start", capture)
        self.assertNotIn("start = len(lines)", capture)

        run_start = SMOKE.index("def run_client")
        run_client = SMOKE[run_start:]
        self.assertIn(
            "surface_assets_start = test_pause_menu_geometry_clipmap_toggle(lines)",
            run_client,
        )
        self.assertIn(
            "capture_natural_surface_view(",
            run_client,
        )
        self.assertIn("quality_failures, surface_assets_start)", run_client)
        self.assertLess(
            run_client.index("surface_assets_start ="),
            run_client.index("prepare_open_rendering_view(client_latest, lines)"),
        )

    def test_renderer_diagnostics_are_opt_in_outside_the_smoke_run(self):
        self.assertRegex(
            IRIS_RENDERER,
            r'Boolean\.getBoolean\(\s*"realscale\.experimental\.geometryclipmap\.debug"\s*\)',
        )
        self.assertNotIn(
            'realscale.experimental.geometryclipmap.debug", "true"',
            IRIS_RENDERER,
        )
        self.assertIn(
            "systemProperty 'realscale.experimental.geometryclipmap.debug', 'true'",
            BUILD_GRADLE,
        )

    def test_workflow_archives_client_and_server_logs(self):
        self.assertIn("neoforge/run/logs/latest.log", WORKFLOW)
        self.assertIn("neoforge/run/iris-clipmap-client/logs/latest.log", WORKFLOW)
        self.assertIn("test_iris_clipmap_smoke_harness.py", WORKFLOW)


if __name__ == "__main__":
    unittest.main()
