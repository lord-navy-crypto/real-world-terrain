# Test 20: RealScale Settings
The title screen, pause menu and mod-list config factory open the same settings
hub. Existing Terrain Lab (YACL), Performance Studio, Climate Inspector and
clipmap toggle/range are reused. Climate Inspector requires an active world.
Terrain Lab's existing next-world datapack/export semantics are unchanged.
No worldgen registry IDs, elevation curves, caves or season rules are altered.

## Spawn Location
Default Random is the existing seed-dependent climate-safe RealScale spawn rather
than an unrestricted random coordinate. Target altitude is measured in mapped
blocks above the selected world's sea level, not raw Y or uncompressed Earth
elevation. 0–3800 input is accepted; normal presets cap the search target at
1840, Extended at 3800 and both obey world build limits. Bounded coarse/fine
search uses up to 1024 inexpensive preliminary-density queries across a wider
region for the two adaptive presets, then at most 24 exact height queries. It
selects nearest estimated dry land, then validates up to three full
generated chunks and nine candidate columns per chunk. 16-block early-stop
tolerance, not a guarantee: terrain availability may return nearest safe
candidate or the previous default if none is safe. The selected world spawn
is persisted; for targeted success the new world's vanilla spawnRadius is set
to 0 so players do not receive extra random horizontal displacement.
Existing worlds and other generators are unchanged. Bonus-chest and debug
worlds retain vanilla creation behavior, including their spawn choice.
Dedicated servers use their own config/realscale-spawn.properties
(mode=random|altitude, altitude=integer); no remote client command/authority.
The preference applies to future new local worlds until changed.

UI launch and visual alignment need a real client test. CI exercises the
dedicated server, checks persisted target spawn and existing terrain presets.
