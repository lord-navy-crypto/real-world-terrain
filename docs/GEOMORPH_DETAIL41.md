# Test 41 / V9 — cavern detail, pressure outlets, regional sediment and tectonics

V9 adds two noise settings and six density functions, and separate opt-in
underground biome tags. Both public GeoMorph presets select V9. Existing
V1–V8 noise resources, C2 elevation mapping, sea level, old cave paths and
biome delegates are retained. New worlds recommended.

* Large roof pendants and floor spires are analytically attached to the
  cavern envelope, with carbonate strength, mineral bedding and lake-level
  shelves. Sparse cone footprints leave the chamber center navigable.
  V9 surface rules coat eligible exposed underground walls/floors/ceilings
  with vanilla dripstone, calcite, tuff or andesite; they do not replace
  general deep crust or third-party blocks. Geometry is not a literal
  physical speleothem growth simulation. NPS
  https://www.nps.gov/ozar/learn/education/speleothems.htm .
* Narrow pressure outlets where a lower gallery head exceeds dry local
  ground by at least two blocks; only sufficiently carbonate inland
  columns, a sparse spatial mask and gallery interior can open a roof.
  Existing surface-water recharge shafts remain; selected recharge or
  outlet sources request ordinary Minecraft fluid scheduling. Actual
  cascading water behaviour and spring occurrence need real-worldgen
  validation, not guaranteed in every seed. No transient or conservative
  regional flow solver or calibrated water table.
* More varied multiscale uplift belts, crests, asymmetric scarps, transverse
  ridges and dissected uplands before the original C2 map. Inland fade and
  original caps preserved. Static morphology proxy, not plate dynamics.
* V9 uses routed D8 runoff, direct upstream transport supply and downstream
  capacity differential, interpolated terrain shoulders with up to
  96-block incision, 18-block deposition and terraces. Supply is lazily
  cached per immutable plan (one float/node). No global sediment budget or
  dynamic erosion model. Reference: 2024 analytical erosion study,
  DOI 10.1111/cgf.15033.
* Four bounded per-thread chamber macrotiles reduce boundary thrashing.
  Cheap sparse source guard prevents broad dry-roof geological sampling.
  Older modes retain prior geometry. V9 uses optional c:is_cave and
  c:is_underground biome tags in addition to the old explicit fallback
  tags; existing native external biome results still win and external
  holders retain their configured features and structure eligibility.
  Generic fallback is only on native cave anchors, not arbitrary surface
  biomes. This is a tag integration layer, not certification of every
  cave or structure mod; no third-party test JARs installed in these CI jobs.
* Tests: synthetic solid cone attachment/central void, wet shore shelf,
  narrow pressure outlet and groundwater scheduling gate, stronger
  tectonic relief, erosion and supply-linked deposition. Real dual-preset
  random-seed checks independently assert two air, one water and one
  retained-rock target, plus the previous river and lake checks. Historical
  V7 fixed lake regression uses prior settings. Test 40 12/13 server jobs
  passed; one RCON remote chunk force-load exceeded 180s; no performance
  regression victory claimed without matched seed logs.
