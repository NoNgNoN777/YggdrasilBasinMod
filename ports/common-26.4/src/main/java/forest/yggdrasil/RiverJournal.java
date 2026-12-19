package forest.yggdrasil;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.BannerBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.state.properties.RotationSegment;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;

final class RiverJournal {
    static ItemStack book(OldLandingPlan.Result plan, boolean guide) {
        var page=Component.translatable(guide ? "journal.yggdrasil.start" : "journal.yggdrasil.cargo").copy();
        if(guide) {
            for(var sign:plan.signs()) {
                String key=sign.light() ? "lamp" : sign.turn().name().toLowerCase(Locale.ROOT)
                    + (sign.later() && sign.turn()!=OldLandingPlan.Turn.LANDMARK ? "_later" : "");
                page.append("\n").append(Component.translatable("journal.yggdrasil."+key));
            }
            page.append("\n").append(Component.translatable("journal.yggdrasil.end",Integer.toString(plan.landing().x()),Integer.toString(plan.landing().z())));
        }
        var stack=new ItemStack(Items.WRITTEN_BOOK);
        String title=guide ? "River pilot's log" : "Cargo ledger";
        stack.set(DataComponents.WRITTEN_BOOK_CONTENT,new WrittenBookContent(Filterable.passThrough(title),
            "Rootbank",0,List.of(Filterable.passThrough(page)),true));
        stack.set(DataComponents.ITEM_NAME,Component.translatable(guide ? "journal.yggdrasil.title" : "journal.yggdrasil.ledger"));
        return stack;
    }

    /** Chunks a stronghold start must keep clear of an old landing on each axis. */
    static final int LANDING_CHUNKS=12;

    private record ClearKey(long seed,int cx,int cz,int chunks) {}
    private static final Map<ClearKey,Boolean> CLEAR_CACHE=new ConcurrentHashMap<>();

    static void clearCache() {
        CLEAR_CACHE.clear();
    }

    // Avoid directions to a warehouse that the portal-room exclusion could suppress, without loading distant chunks.
    static boolean clearOfStrongholds(ServerLevel level,OldLandingPlan.Landing landing) {
        return clearOfStrongholds(level,landing.x(),landing.z(),LANDING_CHUNKS);
    }

    /**
     * No finite concentric-ring stronghold start within chunks of block (x,z) on either axis; false when rings are unknown.
     * Non-concentric modded strongholds (e.g. YUNG's Better Strongholds) are NOT allowed to suppress Heartwood/Canopy Walk;
     * instead, Worldgen.allowStructure/blockedStart drops modded strongholds that overlap the world tree's trunk core.
     */
    static boolean clearOfStrongholds(ServerLevel level,int x,int z,int chunks) {
        var state=level.getChunkSource().getGeneratorState();
        if(!ExpeditionWorldOrigin.modpack(level)) {
            var stronghold=level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(BuiltinStructures.STRONGHOLD);
            for(var placement:state.getPlacementsForStructure(stronghold)) {
                if(!(placement instanceof ConcentricRingsStructurePlacement rings)) return false;
                var starts=state.getRingPositionsFor(rings);
                if(starts==null) return false;
                if(!clearOfStarts(starts,x,z,chunks)) return false;
            }
            return true;
        }
        ClearKey key=new ClearKey(level.getSeed(),x>>4,z>>4,chunks);
        Boolean cached=CLEAR_CACHE.get(key);
        if(cached!=null) return cached;
        boolean clear=true;
        var structures=level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
        var tag=structures.get(YggdrasilCommon.SINK_UNDER_BASIN_TAG);
        if(tag.isPresent()) {
            for(Holder<Structure> holder:tag.get()) {
                if(holder.is(YggdrasilCommon.BLOCKED_IN_BASIN_TAG)) continue;
                for(var placement:state.getPlacementsForStructure(holder)) {
                    if(!clearOfPlacement(state,placement,x,z,chunks)) {
                        clear=false;
                        break;
                    }
                }
                if(!clear) break;
            }
        }
        if(CLEAR_CACHE.size()>1024) CLEAR_CACHE.clear();
        CLEAR_CACHE.put(key,clear);
        return clear;
    }

    /**
     * Checks a single stronghold placement around (x,z). Concentric rings are finite (128 in vanilla), so the tree steps
     * aside; non-concentric placements (infinite modded strongholds) defer to the world tree via Worldgen.allowStructure.
     */
    static boolean clearOfPlacement(ChunkGeneratorStructureState state,StructurePlacement placement,int x,int z,int chunks) {
        if(placement instanceof ConcentricRingsStructurePlacement rings) {
            var starts=state.getRingPositionsFor(rings);
            return starts!=null && clearOfStarts(starts,x,z,chunks);
        }
        return true;
    }

    // All chunks of the warehouse and the upstream book must make the same decision.
    static boolean clearOfStarts(List<ChunkPos> starts,OldLandingPlan.Landing landing) {
        return clearOfStarts(starts,landing.x(),landing.z(),LANDING_CHUNKS);
    }

    static boolean clearOfStarts(List<ChunkPos> starts,int x,int z,int chunks) {
        for(var start:starts)
            if(Math.abs(start.x()-(x>>4))<=chunks && Math.abs(start.z()-(z>>4))<=chunks) return false;
        return true;
    }

    static void draw(WorldGenLevel level,ChunkPos chunk,OldLandingPlan.Result plan) {
        var stand=plan.lectern();
        if(stand==null) return;
        boolean podium=owns(chunk,stand.x(),stand.z());
        if(!podium && plan.signs().stream().noneMatch(s -> owns(chunk,s.bank().x(),s.bank().z())
            || !s.light() && owns(chunk,s.bank().x()+1,s.bank().z()))) return;
        boolean guide=plan.landing()!=null && ExpeditionWorldOrigin.journals(level.getLevel())
            && clearOfStrongholds(level.getLevel(),plan.landing());
        if(podium) {
            var pos=new BlockPos(stand.x(),stand.y(),stand.z());
            // An existing empty lectern is player state: never replace a book the player took.
            if(!level.getBlockState(pos).is(Blocks.LECTERN)) {
                level.setBlock(pos,Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.HAS_BOOK,true)
                    .setValue(LecternBlock.FACING,facing(stand)),2);
                if(level.getBlockEntity(pos) instanceof LecternBlockEntity lectern) {
                    lectern.setBook(book(plan,guide));
                    lectern.setChanged();
                }
            }
        }
        if(!guide) return;
        for(var sign:plan.signs()) {
            var b=sign.bank();
            int posts=sign.light()?1:2;
            for(int i=0;i<posts;i++) {
                if(!owns(chunk,b.x()+i,b.z())) continue;
                var pos=new BlockPos(b.x()+i,b.y(),b.z());
                level.setBlock(pos,Blocks.DARK_OAK_LOG.defaultBlockState(),2);
                level.setBlock(pos.above(),Blocks.DARK_OAK_FENCE.defaultBlockState(),2);
                level.setBlock(pos.above(2),sign.light() ? Blocks.LANTERN.defaultBlockState()
                    : Blocks.BANNER.lime().defaultBlockState().setValue(BannerBlock.ROTATION,RotationSegment.convertToSegment(facing(b))),2);
            }
        }
    }

    /** The way a bank's front faces; banks always carry a horizontal unit vector. */
    static Direction facing(OldLandingPlan.Bank bank) {
        if (bank.fx() > 0) return Direction.EAST;
        if (bank.fx() < 0) return Direction.WEST;
        if (bank.fz() > 0) return Direction.SOUTH;
        return Direction.NORTH;
    }

    private static boolean owns(ChunkPos chunk,int x,int z) {
        return chunk.x()==(x>>4) && chunk.z()==(z>>4);
    }
}
