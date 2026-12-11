package forest.yggdrasil;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import java.util.Locale;
import java.util.function.Supplier;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

/** Minecraft 26.4 loader-neutral entry points and registry bindings. */
public final class YggdrasilCommon {
    public static final String MOD_ID = "yggdrasil";
    public static final String VERSION = ModVersion.VALUE;

    private static volatile Supplier<? extends Block> leaves;

    private YggdrasilCommon() {}

    public static void bindLeaves(Supplier<? extends Block> leavesSupplier) {
        leaves = leavesSupplier;
    }

    public static Block leaves() {
        return leaves.get();
    }

    public static void onLevelLoaded(ServerLevel level) {
        if (level.dimension() != Level.OVERWORLD) return;
        ExpeditionWorldOrigin.loaded(level);
        Worldgen.overworldSeed = level.getSeed();
        Worldgen.overworldRegistries = level.registryAccess();
        Worldgen.overworld = level.getChunkSource().getGenerator();
        BasinLayout.useVillages(level.structureManager().shouldGenerateStructures());
        BasinLayout.useBiomes(level.getSeed(), Worldgen.biomes(Worldgen.overworld.getBiomeSource(), level.getChunkSource().randomState()));
    }

    public static void onLevelUnloaded(ServerLevel level) {
        if (level.dimension() != Level.OVERWORLD) return;
        ExpeditionWorldOrigin.unloaded(level);
        if (Worldgen.overworld == level.getChunkSource().getGenerator()) {
            Worldgen.overworld = null;
            Worldgen.overworldRegistries = null;
        }
        BasinLayout.clearWorldContext();
        CanopyWalk.clearCache();
    }

    public static void onInitialSpawn(ServerLevel level) {
        if (level.dimension() != Level.OVERWORLD) return;
        ExpeditionWorldOrigin.initialSpawn(level);
    }

    public static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("yggdrasil")
            .requires(source -> source.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
            .then(Commands.literal("locate").executes(ctx -> {
                var source = ctx.getSource();
                if (source.getLevel().dimension() != Level.OVERWORLD) {
                    source.sendFailure(Component.literal("Yggdrasil grows in the Overworld."));
                    return 0;
                }
                var pos = source.getPosition();
                long seed = source.getLevel().getSeed();
                var layout = Basin.nearest(seed, (int) Math.floor(pos.x), (int) Math.floor(pos.z)).layout(seed);
                String tp = String.format(Locale.ROOT, "/tp @s %.1f %d %.1f %.0f %.0f",
                    layout.viewX, layout.viewY, layout.viewZ, layout.viewYaw, layout.viewPitch);
                Component view = Component.literal(tp).withStyle(style -> style.withUnderlined(true)
                    .withClickEvent(new ClickEvent.SuggestCommand(tp))
                    .withHoverEvent(new HoverEvent.ShowText(Component.literal("Click to put this in chat"))));
                source.sendSuccess(() -> Component.literal("Yggdrasil (" + layout.typeName() + "): X " + Math.round(layout.treeX)
                    + "  Z " + Math.round(layout.treeZ) + "   |   View: ").append(view), false);
                VillageSite village = layout.village();
                if (village != null)
                    source.sendSuccess(() -> Component.literal("Rootbank " + village.size.name().toLowerCase(Locale.ROOT)
                        + " town: X " + (int) village.x + "  Y " + (village.padY + 1)
                        + "  Z " + (int) village.z + (village.dock == null ? "" : "   |   Dock: X " + village.dock.x() + "  Z " + village.dock.z())), false);
                int[] bridge = layout.bridgeAt();
                if (bridge != null)
                    source.sendSuccess(() -> Component.literal("Fallen limb across the creek: X " + bridge[0] + "  Z " + bridge[1]), false);
                return Command.SINGLE_SUCCESS;
            })));
    }
}
