package org.realscale.neoforge;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;

/**
 * Shared opt-in biome interoperability for the two public presets.
 * Native modded results always win. Only vanilla climate anchors may select
 * from explicit same-domain biome tags. No registry-wide random selection.
 * The original registered holders keep their own features, climate and spawns.
 */
public final class CompatibilityBiomeSource extends BiomeSource {
    public static final MapCodec<CompatibilityBiomeSource> CODEC =
        RecordCodecBuilder.<CompatibilityBiomeSource>mapCodec(i -> i.group(
            BiomeSource.CODEC.fieldOf("source").forGetter(CompatibilityBiomeSource::source),
            Codec.unboundedMap(Codec.STRING,Biome.LIST_CODEC).fieldOf("fallback_biomes").forGetter(CompatibilityBiomeSource::fallbackBiomes),
            // Legacy missing-field defaults preserve previously serialized sources.
            // New public presets explicitly request the 40/30/30 policy.
            Codec.intRange(0,100).optionalFieldOf("external_chance",65).forGetter(CompatibilityBiomeSource::externalChance),
            Codec.intRange(0,100).optionalFieldOf("realscale_chance",5).forGetter(CompatibilityBiomeSource::realscaleChance),
            Codec.intRange(64,512).optionalFieldOf("patch_quarts",128).forGetter(CompatibilityBiomeSource::patchQuarts),
            Codec.INT.optionalFieldOf("sea_level",63).forGetter(CompatibilityBiomeSource::seaLevel)
        ).apply(i,CompatibilityBiomeSource::new))
        .flatXmap(CompatibilityBiomeSource::validateWeights,CompatibilityBiomeSource::validateWeights);

    private static DataResult<CompatibilityBiomeSource> validateWeights(CompatibilityBiomeSource source) {
        return BiomeCompatibilityMath.validWeights(source.externalChance,source.ownChance)
            ? DataResult.success(source)
            : DataResult.error(() -> "external_chance + realscale_chance must be at most 100");
    }

    private static final TagKey<Biome> CAVE=TagKey.create(Registries.BIOME,
        ResourceLocation.fromNamespaceAndPath("c","is_cave"));
    private static final TagKey<Biome> UNDERGROUND=TagKey.create(Registries.BIOME,
        ResourceLocation.fromNamespaceAndPath("c","is_underground"));
    private final BiomeSource source;
    private final Map<String,HolderSet<Biome>> fallbacks;
    private final int externalChance, ownChance, patchQuarts, seaLevel;
    // Built lazily after worldgen tags bind; immutable per world registry.
    private final Map<String,Pool> pools=new ConcurrentHashMap<>();
    private final ThreadLocal<PatchCache> cache=ThreadLocal.withInitial(PatchCache::new);

    private CompatibilityBiomeSource(BiomeSource source,Map<String,HolderSet<Biome>> fallbacks,
            int externalChance,int ownChance,int patchQuarts,int seaLevel) {
        this.source=source; this.fallbacks=Map.copyOf(fallbacks);
        this.externalChance=externalChance;this.ownChance=ownChance;
        this.patchQuarts=patchQuarts;this.seaLevel=seaLevel;
    }
    private BiomeSource source(){return source;}
    private Map<String,HolderSet<Biome>> fallbackBiomes(){return fallbacks;}
    private int externalChance(){return externalChance;}
    private int realscaleChance(){return ownChance;}
    private int patchQuarts(){return patchQuarts;}
    private int seaLevel(){return seaLevel;}
    public boolean containsGeoWonders(){return source instanceof GeoWondersBiomeSource;}
    @Override protected MapCodec<? extends BiomeSource> codec(){return CODEC;}

    // Advertise every eligible tag holder to the vanilla feature sorter and
    // structure biome selection. Do not alter the underlying biome registry.
    @Override protected Stream<Holder<Biome>> collectPossibleBiomes() {
        return Stream.concat(source.possibleBiomes().stream(),
            fallbacks.values().stream().flatMap(HolderSet::stream)
                .filter(CompatibilityBiomeSource::allowedOverworld)).distinct();
    }

    private static boolean allowedOverworld(Holder<Biome> biome) {
        return biome.unwrapKey().map(key -> {
            var id=key.location();
            return !id.getNamespace().equals("minecraft")
                && !(id.getNamespace().equals("realscale") && id.getPath().equals("sky_blossom_isles"))
                && biome.is(BiomeTags.IS_OVERWORLD)
                && !biome.is(BiomeTags.IS_NETHER) && !biome.is(BiomeTags.IS_END);
        }).orElse(false);
    }
    private static boolean caveAnchor(String id) {
        return id.equals("lush_caves") || id.equals("dripstone_caves");
    }
    private static boolean protectedAnchor(String id) {
        return id.endsWith("river")||id.endsWith("beach")
            ||id.equals("stony_shore")||id.equals("deep_dark")||id.equals("mushroom_fields");
    }
    private static boolean climateMatches(Holder<Biome> origin,Holder<Biome> candidate,boolean cave) {
        boolean ocean=origin.is(BiomeTags.IS_OCEAN);
        if(ocean!=candidate.is(BiomeTags.IS_OCEAN))return false;
        if(ocean && origin.is(BiomeTags.IS_DEEP_OCEAN)!=candidate.is(BiomeTags.IS_DEEP_OCEAN))return false;
        if(candidate.is(BiomeTags.IS_RIVER)||candidate.is(BiomeTags.IS_BEACH))return false;
        // Cave groups require explicit same-domain tag entries; no surface
        // temperature heuristic can classify underground cave ecosystems.
        if(cave)return true;
        if(candidate.is(CAVE)||candidate.is(UNDERGROUND))return false;
        Biome a=origin.value(),b=candidate.value();
        float x=a.getBaseTemperature(),y=b.getBaseTemperature();
        return Math.abs(x-y)<=0.35f && (x<0.15f)==(y<0.15f)
            && a.hasPrecipitation()==b.hasPrecipitation();
    }

    private record Pool(List<List<Holder<Biome>>> external,List<Holder<Biome>> own) {
        boolean empty(){return external.isEmpty()&&own.isEmpty();}
        Holder<Biome> chooseExternal(long h) {
            var group=external.get(BiomeCompatibilityMath.index(h,external.size()));
            return group.get(BiomeCompatibilityMath.index(BiomeCompatibilityMath.mix(h),group.size()));
        }
        Holder<Biome> chooseOwn(long h){return own.get(BiomeCompatibilityMath.index(h,own.size()));}
    }
    private static Pool buildPool(Holder<Biome> origin,HolderSet<Biome> set,boolean cave) {
        Map<String,List<Holder<Biome>>> byMod=new TreeMap<>();
        List<Holder<Biome>> own=new ArrayList<>();
        set.stream().filter(CompatibilityBiomeSource::allowedOverworld)
            .filter(b->climateMatches(origin,b,cave))
            .sorted(Comparator.comparing(b->b.unwrapKey().orElseThrow().location().toString()))
            .distinct().forEach(b->{
                String namespace=b.unwrapKey().orElseThrow().location().getNamespace();
                if(namespace.equals("realscale"))own.add(b);
                else byMod.computeIfAbsent(namespace,k->new ArrayList<>()).add(b);
            });
        System.err.println("REALSCALE_COMPAT_POOL anchor="+origin.unwrapKey().orElseThrow().location()
            +" external="+byMod.keySet()+" external_candidates="+byMod.values().stream().mapToInt(List::size).sum()
            +" own_candidates="+own.size());
        return new Pool(byMod.values().stream().map(List::copyOf).toList(),List.copyOf(own));
    }

    private static final class PatchCache {
        Climate.Sampler sampler;
        long seed;
        final long[] keys=new long[4096], values=new long[4096];
        final boolean[] used=new boolean[4096];
        void prepare(Climate.Sampler next) {
            if(sampler==next)return;
            sampler=next;
            // Climate target point consists solely of deterministic quantized climate data.
            seed=BiomeCompatibilityMath.mix(next.sample(0,0,0).hashCode());
            Arrays.fill(used,false);
        }
        long patch(int x,int z,int size) {
            long key=((long)x<<32)|(z&0xffffffffL);
            int slot=(int)BiomeCompatibilityMath.mix(key)&(keys.length-1);
            if(used[slot]&&keys[slot]==key)return values[slot];
            long result=BiomeCompatibilityMath.patch(x,z,size,seed);
            keys[slot]=key;values[slot]=result;used[slot]=true;
            return result;
        }
    }
    @Override public Holder<Biome> getNoiseBiome(int x,int y,int z,Climate.Sampler sampler) {
        Holder<Biome> original=source.getNoiseBiome(x,y,z,sampler);
        var key=original.unwrapKey();
        if(key.isEmpty()||!key.get().location().getNamespace().equals("minecraft"))return original;
        String id=key.get().location().getPath();
        if(protectedAnchor(id))return original;
        HolderSet<Biome> set=fallbacks.get(id);
        if(set==null)return original;
        boolean cave=caveAnchor(id);
        Pool pool=pools.get(id);
        if(pool==null)pool=pools.computeIfAbsent(id,k->buildPool(original,set,cave));
        if(pool.empty())return original;
        PatchCache state=cache.get();state.prepare(sampler);
        long patch=state.patch(x,z,patchQuarts);
        if(cave)patch=BiomeCompatibilityMath.cavePatch(patch,y,seaLevel);
        int roll=BiomeCompatibilityMath.index(patch,100);
        long choice=BiomeCompatibilityMath.mix(patch^0x632be59bd9b4e019L^id.hashCode());
        return switch(BiomeCompatibilityMath.tier(roll,externalChance,ownChance,
                    !pool.external().isEmpty(),!pool.own().isEmpty())) {
            case EXTERNAL -> pool.chooseExternal(choice);
            case REALSCALE -> pool.chooseOwn(choice);
            case VANILLA -> original;
        };
    }
}
