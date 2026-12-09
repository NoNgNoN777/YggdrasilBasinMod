package forest.yggdrasil;

import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;

final class RiverJournal {
    static ItemStack book(OldLandingPlan.Result plan, boolean guide) {
        var page=Component.translatable(guide ? "journal.yggdrasil.start" : "journal.yggdrasil.cargo").copy();
        if(guide) {
            for(var sign:plan.signs()) {
                String key=sign.light() ? "lamp" : sign.turn().name().toLowerCase(Locale.ROOT);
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

    // Avoid directions to a warehouse that the portal-room exclusion could suppress, without loading distant chunks.
    static boolean clearOfStrongholds(ServerLevel level,OldLandingPlan.Landing landing) {
        var state=level.getChunkSource().getGeneratorState();
        var stronghold=level.registryAccess().registryOrThrow(Registries.STRUCTURE).getHolderOrThrow(BuiltinStructures.STRONGHOLD);
        for(var placement:state.getPlacementsForStructure(stronghold)) {
            if(!(placement instanceof ConcentricRingsStructurePlacement rings)) return false;
            var starts=state.getRingPositionsFor(rings);
            if(starts==null) return false;
            if(!clearOfStarts(starts,landing)) return false;
        }
        return true;
    }

    // All chunks of the warehouse and the upstream book must make the same decision.
    static boolean clearOfStarts(List<ChunkPos> starts,OldLandingPlan.Landing landing) {
        for(var start:starts)
            if(Math.abs(start.x-(landing.x()>>4))<=12 && Math.abs(start.z-(landing.z()>>4))<=12) return false;
        return true;
    }

    static void draw(WorldGenLevel level,ChunkPos chunk,OldLandingPlan.Result plan) {
        var stand=plan.lectern();
        if(stand==null) return;
        boolean podium=owns(chunk,stand.x(),stand.z());
        if(!podium && plan.signs().stream().noneMatch(s -> owns(chunk,s.bank().x(),s.bank().z())
            || !s.light() && owns(chunk,s.bank().x()+1,s.bank().z()))) return;
        boolean guide=plan.landing()!=null && ExpeditionWorldOrigin.journalEligible(level.getLevel())
            && clearOfStrongholds(level.getLevel(),plan.landing());
        if(podium) {
            var pos=new BlockPos(stand.x(),stand.y(),stand.z());
            // An existing empty lectern is player state: never replace a book the player took.
            if(!level.getBlockState(pos).is(Blocks.LECTERN)) {
                level.setBlock(pos,Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.HAS_BOOK,true),2);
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
                level.setBlock(pos.above(2),(sign.light()?Blocks.LANTERN:Blocks.LIME_BANNER).defaultBlockState(),2);
            }
        }
    }

    private static boolean owns(ChunkPos chunk,int x,int z) {
        return chunk.x==(x>>4) && chunk.z==(z>>4);
    }
}
