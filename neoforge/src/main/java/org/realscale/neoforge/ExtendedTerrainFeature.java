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
    private static final TagKey<ConfiguredFeature<?,?>> MOUNTAIN_COMPAT =
            TagKey.create(Registries.CONFIGURED_FEATURE,
                    ResourceLocation.fromNamespaceAndPath("realscale","extended_mountain_ores"));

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
            String id,BlockPos pos) {
        // Reuse registered vanilla configured ore features rather than blindly
        // overwriting blocks. Their replaceable-host/air-exposure rules remain.
        var registry=c.level().registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE);
        var configured=registry.getHolder(ResourceLocation.fromNamespaceAndPath("minecraft",id));
        return configured.isPresent() && configured.get().value().place(c.level(),
                c.chunkGenerator(),c.random(),pos);
    }
    private static boolean taggedOre(FeaturePlaceContext<NoneFeatureConfiguration> c,
            TagKey<ConfiguredFeature<?,?>> tag,BlockPos pos) {
        var registry=c.level().registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE);
        var selected=registry.getRandomElementOf(tag,c.random());
        if(selected.isEmpty()) return false;
        ConfiguredFeature<?,?> configured=selected.get().value();
        Feature<?> feature=configured.feature();
        if(feature!=Feature.ORE && feature!=Feature.SCATTERED_ORE) return false;
        return configured.place(c.level(),c.chunkGenerator(),c.random(),pos);
    }
    private static boolean placeOres(FeaturePlaceContext<NoneFeatureConfiguration> c) {
        boolean placed=false;
        // Standard vanilla and modded anchors are already translated; do
        // not duplicate their old ore bands. Optional tags remain opt-in.
        for(int i=0;i<3;i++) placed |= taggedOre(c,SHALLOW_COMPAT,pick(c,
                ExtendedVerticalMath.translateLegacyY(-60),ExtendedVerticalMath.translateLegacyY(64)));
        for(int i=0;i<1;i++) placed |= taggedOre(c,DEEP_COMPAT,pick(c,
                ExtendedVerticalMath.translateLegacyY(-60),ExtendedVerticalMath.translateLegacyY(-16)));
        // Only additional high mountain rock, never the open sky. Keep
        // rare lowland minerals in their original sea-relative bands.
        int min=ExtendedVerticalMath.SEA_LEVEL+ExtendedVerticalMath.HIGHLAND_START;
        for(int i=0;i<4;i++) {
            BlockPos column=pick(c,min,min);
            int max=Math.min(c.level().getMaxBuildHeight()-4,
                    c.level().getHeight(Heightmap.Types.OCEAN_FLOOR_WG,column.getX(),column.getZ())-25);
            if(max<min)continue;
            BlockPos p=new BlockPos(column.getX(),min+c.random().nextInt(max-min+1),column.getZ());
            if(i==3) placed |= taggedOre(c,MOUNTAIN_COMPAT,p);
            else placed |= ore(c,i==0?"ore_coal":"ore_iron",p);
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
        for(int low=ExtendedVerticalMath.MIN_Y+16;low<ExtendedVerticalMath.MAX_Y_EXCLUSIVE-4;low+=256) {
            for(int attempt=0;attempt<3;attempt++) {
                BlockPos column=pick(c,low,low);
                int high=Math.min(Math.min(low+255,ExtendedVerticalMath.MAX_Y_EXCLUSIVE-4),
                        w.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,column.getX(),column.getZ())-22);
                if(high<low)continue;
                BlockPos probe=new BlockPos(column.getX(),low+c.random().nextInt(high-low+1),column.getZ());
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
