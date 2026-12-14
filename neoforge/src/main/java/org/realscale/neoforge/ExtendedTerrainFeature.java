package org.realscale.neoforge;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/** Additive, generator-scoped compatibility features. Never replace a biome or structure. */
public final class ExtendedTerrainFeature extends Feature<NoneFeatureConfiguration> {
    private final boolean ores;
    public ExtendedTerrainFeature(boolean ores) {
        super(NoneFeatureConfiguration.CODEC);
        this.ores=ores;
    }
    // Modpacks may append their own registered ore configurations via these
    // datapack tags. The configured feature stays responsible for its host
    // blocks and ore geometry; non-ore/recursive feature types are refused.
    private static final TagKey<ConfiguredFeature<?,?>> DEEP_COMPAT =
            TagKey.create(Registries.CONFIGURED_FEATURE,
                    ResourceLocation.fromNamespaceAndPath("realscale","extended_deep_ores"));
    private static final TagKey<ConfiguredFeature<?,?>> SHALLOW_COMPAT =
            TagKey.create(Registries.CONFIGURED_FEATURE,
                    ResourceLocation.fromNamespaceAndPath("realscale","extended_shallow_ores"));
    private record OreBand(String key,int min,int max,int attempts) {}
    // The shallow supplement preserves usable mining around the original Y
    // levels even when vanilla bottom-relative diamond/redstone move down.
    // One deeper set per ~256-block stratum keeps the expanded rock useful.
    private static final OreBand[] SHALLOW = {
        new OreBand("ore_diamond_small",-60,16,5),
        new OreBand("ore_redstone",-60,15,4),
        new OreBand("ore_iron",-60,64,4),
        new OreBand("ore_lapis",-48,48,2),
        new OreBand("ore_gold",-60,32,2)
    };
    private static final String[] DEEP = {
        "ore_iron","ore_gold","ore_redstone","ore_diamond_small","ore_lapis"
    };

    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        if (!TVAWorldGuard.hasExtendedTerrain(context)) return false;
        return ores?placeOres(context):placeHabitats(context);
    }
    private static BlockPos pick(FeaturePlaceContext<NoneFeatureConfiguration> c,int min,int max) {
        int x=Math.floorDiv(c.origin().getX(),16)*16;
        int z=Math.floorDiv(c.origin().getZ(),16)*16;
        return new BlockPos(x+c.random().nextInt(16),min+c.random().nextInt(max-min+1),
            z+c.random().nextInt(16));
    }
    private static boolean ore(FeaturePlaceContext<NoneFeatureConfiguration> c,
            String id,int min,int max) {
        // Reuse registered vanilla configured ore features rather than blindly
        // overwriting blocks. Their replaceable-host/air-exposure rules remain.
        var registry=c.level().registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE);
        var configured=registry.getHolder(ResourceLocation.fromNamespaceAndPath("minecraft",id));
        return configured.isPresent() && configured.get().value().place(c.level(),
                c.chunkGenerator(),c.random(),pick(c,min,max));
    }
    private static boolean taggedOre(FeaturePlaceContext<NoneFeatureConfiguration> c,
            TagKey<ConfiguredFeature<?,?>> tag,int min,int max) {
        var registry=c.level().registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE);
        var selected=registry.getRandomElementOf(tag,c.random());
        if(selected.isEmpty()) return false;
        ConfiguredFeature<?,?> configured=selected.get().value();
        Feature<?> feature=configured.feature();
        if(feature!=Feature.ORE && feature!=Feature.SCATTERED_ORE) return false;
        return configured.place(c.level(),c.chunkGenerator(),c.random(),pick(c,min,max));
    }
    private static boolean placeOres(FeaturePlaceContext<NoneFeatureConfiguration> c) {
        boolean placed=false;
        for(OreBand band:SHALLOW)
            for(int i=0;i<band.attempts();i++) placed |= ore(c,band.key(),band.min(),band.max());
        for(int i=0;i<3;i++) placed |= taggedOre(c,SHALLOW_COMPAT,-60,64);
        for(int low=ExtendedVerticalMath.MIN_Y+24;low<-80;low+=256) {
            int high=Math.min(-81,low+255);
            for(int i=0;i<5;i++) {
                String key=DEEP[c.random().nextInt(DEEP.length)];
                placed |= ore(c,key,low,high);
            }
            placed |= taggedOre(c,DEEP_COMPAT,low,high);
        }
        return placed;
    }
    private static boolean habitatFloor(WorldGenLevel w,BlockPos p) {
        if (!ExtendedVerticalMath.underground(p.getY(),w.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,
                p.getX(),p.getZ())-1-20)) return false;
        if (!w.getBlockState(p).isAir() || !w.getBlockState(p.above()).isAir()
                || !w.getFluidState(p).isEmpty() || !w.getFluidState(p.above()).isEmpty())
            return false;
        BlockState floor=w.getBlockState(p.below());
        return floor.is(Blocks.STONE)||floor.is(Blocks.DEEPSLATE)||floor.is(Blocks.TUFF)
                ||floor.is(Blocks.DRIPSTONE_BLOCK)||floor.is(Blocks.CALCITE);
    }
    private static boolean placeHabitats(FeaturePlaceContext<NoneFeatureConfiguration> c) {
        WorldGenLevel w=c.level(); boolean placed=false;
        // Bounded per-stratum sampling: no chunk loads or 4k vertical scans.
        // The choice is local decoration, not a forced biome identity.
        for(int low=ExtendedVerticalMath.DEEP_LAVA_LEVEL+4;low<-64;low+=256) {
            int high=Math.min(-65,low+255);
            for(int attempt=0;attempt<3;attempt++) {
                BlockPos probe=pick(c,low,high);
                int found=HabitatFloorSearch.nearest(probe.getY(),low,high,24,
                    y -> habitatFloor(w,new BlockPos(probe.getX(),y,probe.getZ())));
                if(found==HabitatFloorSearch.NOT_FOUND) continue;
                BlockPos p=new BlockPos(probe.getX(),found,probe.getZ());
                BlockState plant=switch(c.random().nextInt(4)) {
                    case 0 -> Blocks.RED_MUSHROOM.defaultBlockState();
                    case 1 -> Blocks.BROWN_MUSHROOM.defaultBlockState();
                    case 2 -> Blocks.POINTED_DRIPSTONE.defaultBlockState();
                    default -> Blocks.MOSS_CARPET.defaultBlockState();
                };
                if(plant.canSurvive(w,p)) { w.setBlock(p,plant,2); placed=true; }
            }
        }
        return placed;
    }
}
