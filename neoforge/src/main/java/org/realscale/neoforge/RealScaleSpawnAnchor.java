package org.realscale.neoforge;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.SavedData;

/** Opt-in durable anchor for new targeted worlds; never overrides a changed world spawn. */
public final class RealScaleSpawnAnchor extends SavedData {
    private static final String NAME="realscale_target_spawn";
    private static final Factory<RealScaleSpawnAnchor> FACTORY=new Factory<>(RealScaleSpawnAnchor::new,RealScaleSpawnAnchor::load);
    private BlockPos pos;
    private int requested,target;
    private static RealScaleSpawnAnchor load(CompoundTag t,HolderLookup.Provider provider){
        var a=new RealScaleSpawnAnchor();
        if(t.contains("pos")){a.pos=BlockPos.of(t.getLong("pos"));a.requested=t.getInt("requested");a.target=t.getInt("target");}
        return a;
    }
    @Override public CompoundTag save(CompoundTag t,HolderLookup.Provider provider){
        if(pos!=null){t.putLong("pos",pos.asLong());t.putInt("requested",requested);t.putInt("target",target);}
        return t;
    }
    public static void record(ServerLevel level,BlockPos pos,int requested,int target){
        var a=level.getDataStorage().computeIfAbsent(FACTORY,NAME);
        a.pos=pos.immutable();a.requested=requested;a.target=target;a.setDirty();
    }
    public static RealScaleSpawnAnchor active(ServerLevel level){
        if(!level.dimension().equals(Level.OVERWORLD)||level.getGameRules().getInt(GameRules.RULE_SPAWN_RADIUS)!=0)return null;
        var a=level.getDataStorage().get(FACTORY,NAME);
        return a!=null&&a.pos!=null&&a.pos.equals(level.getSharedSpawnPos())?a:null;
    }
    public BlockPos pos(){return pos;}
    public int requested(){return requested;}
    public int target(){return target;}
    public static boolean safe(ServerLevel level,BlockPos pos){
        int y=pos.getY();
        if(y<=level.getSeaLevel()||y>=level.getMaxBuildHeight()-1||!level.getWorldBorder().isWithinBounds(pos))return false;
        var foot=level.getBlockState(pos);var head=level.getBlockState(pos.above());var floor=level.getBlockState(pos.below());
        return foot.getFluidState().isEmpty()&&head.getFluidState().isEmpty()&&floor.getFluidState().isEmpty()
            &&foot.getCollisionShape(level,pos).isEmpty()&&head.getCollisionShape(level,pos.above()).isEmpty()
            &&floor.isFaceSturdy(level,pos.below(),Direction.UP)
            &&!floor.is(Blocks.MAGMA_BLOCK)&&!floor.is(Blocks.POWDER_SNOW)&&!floor.is(Blocks.CACTUS)
            &&!floor.is(Blocks.CAMPFIRE)&&!floor.is(Blocks.SOUL_CAMPFIRE)
            &&!foot.is(Blocks.POWDER_SNOW)&&!head.is(Blocks.POWDER_SNOW);
    }
}
