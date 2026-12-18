# GeoMorph 72 integration (experimental)

Both new independent Create World presets call the actual `realscale:geomorph_metric` codec and full 72-profile regional engine. Existing Natural Automate and Extended Terrain settings remain unchanged. Normal GeoMorph uses the existing 2096-block vertical envelope; Extended GeoMorph uses the 4064-block envelope with its original sea-relative highland amplification. Both use 4-block horizontal density sampling, 24m minimum micro wavelength, and the shared season compatibility bridge. The original hidden research preview remains available. All candidate coefficient sets remain unfitted; no claim of empirical geomorphological accuracy or production stability. New worlds only.

## Test 15 — transitional morphology

The two public GeoMorph world presets now select new noise-setting IDs with
`smooth_transitions: true`. Test 14 settings, densities and the legacy
three-anchor behavior remain present, including the hidden research preview.
A four-corner quintic partition removes triangular diagonals and gives zero
first and second weight derivatives at grid edges. Pairwise intermediary
surfaces provide bounded relief reductions for foothills, river/coast
deposition, glacial outwash, wetland margins and dune/pediment mixtures.
The land/sea base slope matches at zero continentalness. Individual shapes
can retain intentional cliffs or terraces. Pair coefficients are authored,
not empirically calibrated. Up to four shape evaluations per sample; actual
performance must be measured in game.

## Test 16 — GeoMorph 100

New worlds now select an expanded catalog of 100 distinct shapes, preserving the first 72 enum slots and all older density/noise IDs. The 28 new variants retain the 12 geological transition families. Pair constants are precomputed, and the four-corner exact weight partition remains unchanged. Calibration reports are evidence for candidate parameters, not a claim that all 100 have been fit.
