# Test 34: extended height and spawn guard

The extended settings-ID guard omitted hydrology V2–V5. Restore all four exact IDs; the height-context, fluid-picker, and feature-guard callers now recognize these saved settings. This does not change noise graphs or density curves. It does restore previously bypassed behavior on future generation of affected worlds, so back up existing worlds and check borders between old and new chunks.

Altitude is sea-relative mapped game blocks: normal sea Y=63, cap 1840; extended sea Y=-1905, cap 3800. The actual Y is sea + altitude. Input above the preset cap is clamped and logged; nearest safe land remains a bounded search. No automatic change to an existing world spawn. Bonus chest still bypasses fast targeted spawn, now clearly noted in the editor. The editor shows intended F3 Y, not the guaranteed spawn result.

Test all thirteen extended settings IDs against shipped dimension shapes, verify runtime fluid-picker guard, and test real server spawns at 300, 1000 (normal), and 1500 (extended).
