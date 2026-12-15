package qouteall.q_misc_util.platform.command;

import net.minecraft.network.chat.Component;
import qouteall.imm_ptl.core.CHelper;

/**
 * The command source of the client commands.
 * Feedback goes to the chat.
 */
public final class ClientCommandSource {
    public static final ClientCommandSource INSTANCE = new ClientCommandSource();
    
    private ClientCommandSource() {
    }
    
    public void sendFeedback(Component message) {
        CHelper.printChat(message);
    }
}
