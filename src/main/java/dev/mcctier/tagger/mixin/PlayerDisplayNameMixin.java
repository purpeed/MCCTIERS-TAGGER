package dev.mcctier.tagger.mixin;

import dev.mcctier.tagger.TierTags;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Player#getDisplayName feeds the nametag above the head. We only touch players that live in the
 * client's world, so the integrated server's chat/death messages stay untouched.
 */
@Mixin(Player.class)
public abstract class PlayerDisplayNameMixin {

    @Inject(method = "getDisplayName", at = @At("RETURN"), cancellable = true, require = 0)
    private void mcctier$tierTag(CallbackInfoReturnable<Component> cir) {
        Player self = (Player) (Object) this;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null || self.level() != mc.level) return;
        cir.setReturnValue(TierTags.nametag(self.getName().getString(), cir.getReturnValue(), self == mc.player));
    }
}
