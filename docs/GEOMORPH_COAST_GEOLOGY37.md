# Test 37: coastal and cave-geology integration (V6)

Both public GeoMorph presets now point at new V6 noise settings; all V1–V5
settings remain intact for existing worlds. Existing 120 kernels, C2 height
map and independent 111-block ocean cap are retained. New worlds only.

* Coastal relief is a smooth, signed continentalness-windowed overlay:
  shared glacial/temperate valley axis across coast (fjord/ria proxy), rock
  cliff, delta apron, sand barrier and lagoon, shelf-to-slope incision and
  abyssal basin relief. A second bounded depositional fan is driven by the
  actual D8 land-to-ocean edge and upstream count, outside the main channel.
  These are proxies, not reconstructed coastlines or calibrated sediment transport.
* Four blended existing geomorph anchors supply carbonate/volcanic/fracture
  weights. Existing cave density codecs optionally use the seeded height
  signal to add curved carbonate channels, aligned lava tubes and
  highland fracture passages in the 32–240-block local-depth band.
  Cave density and groundwater use the same passage equation; perched head
  is linked to the surface-water band when present. This is local static
  groundwater coupling, not connected spring routing or conservation of water.
* The fast spawn screen uses raw mapped altitude before evaluating exact
  candidates and generates up to six finalist chunks; if no exact safe
  match, falls back to the previous water-aware screen. Worst-case probes
  and full-chunk count can rise; normal path must be measured on server.
* Geology memo shares the exact terrain/water cache, bounded and thread
  confined. Aquifer per-chunk column metadata avoids repeated expensive
  geology sampling in high sky; existing single-flight computation still
  coalesces hydro misses without new threads. Compact profile reduces raw
  tiles 256→64, completed routed/lake plans 8→4, geology columns 256→64.
  This is work coalescing, not a new scheduler; end-to-end heap/CPU/tick
  improvement must be measured, including the added geology cost.
* Test 36 failure retained: extended seed 314159 requested 300, lake
  (23296,-1652,-82176) had water below but two netherrack blocks on top.
  The persisted-block gate stays strict. This change does not claim a root
  cause or fix for that placed-block obstruction.

Reference principles: NPS Caves and Aquifers
https://www.nps.gov/articles/caves-and-aquifers.htm ; NPS Karst Hydrology
https://home.nps.gov/seki/learn/nature/caves_karsthydro.htm ; NOAA canyon
formation https://oceanexplorer.noaa.gov/expedition-feature/okeanos-ex1905-background-canyons-seamounts/ .
No new bathymetric/groundwater dataset fit has been performed.
