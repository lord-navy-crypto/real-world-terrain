package org.realscale.neoforge;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** CI-only bounded, single-column terrain query. Never creates or loads chunks. */
@Mod.EventBusSubscriber(modid = "realscale")
public final class ForgeMacroTerrainProbe {
    private ForgeMacroTerrainProbe() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        if (!Boolean.getBoolean("realscale.lostcities.test")) return;
        event.getDispatcher().register(Commands.literal("realscale_macro_height")
            .requires(source -> source.hasPermission(4))
            .then(Commands.argument("x", IntegerArgumentType.integer(-30000000, 30000000))
                .then(Commands.argument("z", IntegerArgumentType.integer(-30000000, 30000000))
                    .executes(context -> {
                        int x = IntegerArgumentType.getInteger(context, "x");
                        int z = IntegerArgumentType.getInteger(context, "z");
                        var level = context.getSource().getServer().overworld();
                        var chunks = level.getChunkSource();
                        int y = chunks.getGenerator().getBaseHeight(x, z,
                            Heightmap.Types.OCEAN_FLOOR_WG, level, chunks.randomState()) - 1;
                        context.getSource().sendSuccess(() -> Component.literal(
                            "REALSCALE_MACRO_BASE_HEIGHT x=" + x + " z=" + z + " y=" + y), false);
                        return 1;
                    }))));
    }
}
