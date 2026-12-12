package dev.mcctier.tagger.mixin;

import dev.mcctier.tagger.TierTags;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Adds the [HT1] chip to every chat line (all addMessage overloads; already-tagged lines are skipped). */
@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin {

    @ModifyVariable(method = "addMessage", at = @At("HEAD"), argsOnly = true, require = 0)
    private Component mcctier$tierChip(Component message) {
        return TierTags.chat(message);
    }
}
