# Test 40 / V8 — Mega Caves, regional tectonics and static sediment relief

New worlds: the two public GeoMorph presets select new V8 settings and six
new density files. Earlier V1–V7 noise IDs and resources are retained. Normal
and extended sea levels, C2 elevation cap, coastal cap, season integration,
biome delegation and vanilla/legacy cave paths stay in place.

- Seed-fingerprinted 256-block chamber lattice; each center is jittered,
  elliptical footprint radii 72–110 blocks before shape modifiers, vertical
  radii 38–75 blocks before low-altitude scaling. Domes, elongated halls,
  tall/narrow canyon rooms and sparse rock columns. Two levels of connecting
  galleries with canonical shared endpoints. The near-sea and roof guard
  prevents the new network from cutting shallow offshore crust. Depth
  follows local relief and is capped at 384 blocks. No claim that every
  chamber remains accessible in extreme terrain; native caves are retained.
- Absolute hydraulic heads sampled at chamber centers from the uncarved
  mapped surface, with interpolated grade on the common gallery edges.
  Lower passages and chamber floors can be wet while upper vaults remain
  dry; sparse recharge shafts only under existing routed surface water and
  a suitable carbonate proxy. Same geometry governs density and aquifer.
  This is a static connected regional head/geometry approximation, NOT
  mass-conserving transient groundwater flow, regional spring routing,
  watertable calibration, or a guarantee of accessible air in every cavern.
- Static inland uplift belts, smoothly warped fold axes and foreland
  subsidence precede existing nonlinear altitude mapping. Bounds and coast
  fade preserve the existing vertical contract. Not a plate-motion solver.
- Existing D8 runoff and lake routing feed bounded stream-power valley
  incision (42 blocks max) and low-gradient terrace fill (8 blocks max).
  No changes to positive water bands in the overlay itself; no physical
  sediment budget or erosion timescale claimed.
- Cache: existing geology column memo and 4x4 canonical room metadata
  per active thread/tile; no asynchronous executor or unbounded global
  state. Actual CPU, heap, generation time and visuals require server/client
  verification; small model tests alone do not establish performance.

References: NPS Mammoth Cave formation and passage levels,
https://www.nps.gov/maca/learn/nature/how-mammoth-cave-formed.htm ;
UNESCO Phong Nha-Ke Bang and Hin Nam No,
https://whc.unesco.org/en/list/951/ ; USGS Karst Aquifers,
https://www.usgs.gov/mission-areas/water-resources/science/karst-aquifers ;
Cordonnier et al. (2016) DOI 10.1111/cgf.12820. Fantasy design inspiration:
generic cavern composition, monumental shapes, visual landmarks and
navigation, not any specific existing game's level or assets.

Tests: synthetic chamber footprint, signed-cell connector, wet floor,
sea/roof protection in both profiles, uplift and sediment bounds. New
seeded air/water target assertions in two genuine server jobs. Historical
V7 fixed lake points tested with independently selected preserved V7 graph
(two structure controls); V8 has independent dynamic lake audits. Test 39
had ten of eleven server jobs pass with a normal-altitude 300 job failing
after the saved-route audit; do not claim full regression success.
