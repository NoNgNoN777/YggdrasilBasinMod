package forest.yggdrasil;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SuggestionBox;
import org.junit.jupiter.api.Test;

/**
 * Minecraft 26.4 validates every registered command node's permission predicate via SuggestionBox.fromFullTree.
 * Raw lambdas crash server startup with UnsupportedOperationException; only PermissionProviderCheck is accepted.
 */
final class CommandTreeTest {
    @Test
    void registeredCommandsPassSuggestionBoxValidation() {
        TestWorld.registries();
        var dispatcher = new CommandDispatcher<CommandSourceStack>();
        YggdrasilCommon.registerCommands(dispatcher);
        assertNotNull(SuggestionBox.fromFullTree(dispatcher));
        var root = dispatcher.getRoot().getChild("yggdrasil");
        assertNotNull(root);
        assertNotNull(root.getChild("locate"));
        assertNotNull(root.getChild("info"));
    }
}
