# Hydrology V5: static fluvial relief
Two active presets opt into version 5; versioned V1–V4 resources remain available.
The existing runoff graph, channels, lake footprints and spill corridors are unchanged.
Dry valley shoulders use a dimensionless stream-power-inspired proxy sqrt(Q / UNIT) * slope,
bounded to 24 blocks of incision relative to original relief; low-grade near-stage dry shelves
may receive up to 3 blocks of fill, never above the segment's interpolated conditioned height
(stage + 2). The compact smoothstep window is zero at the bank and its outer support, which
is less than one 128-block lattice step. Overlapping segments choose the strongest cut, else
the strongest fill. Water-positive samples, ocean, lake interiors and spill corridors retain
the previous version's calculation. No new flow graph, random state or per-column object
allocation is required for the relief calculation itself.
This is a static, gameplay-scaled morphological proxy, not a physical rate, time-evolving
erosion, dynamic overbank flooding or mass-conserving sediment model. No claim of measured
erosion rate calibration or client FPS improvement.
