package dev.mcctier.tagger.mixin;

import dev.mcctier.tagger.TierTags;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Same as PlayerDisplayNameMixin, for the case where Player does not declare its own getDisplayName
 * and just inherits Entity's. (TierTags.nametag ignores already-tagged names, so no double tags.)
 */
@Mixin(Entity.class)
public abstract class EntityDisplayNameMixin {

    @Inject(method = "getDisplayName", at = @At("RETURN"), cancellable = true, require = 0)
    private void mcctier$tierTag(CallbackInfoReturnable<Component> cir) {
        Entity entity = (Entity) (Object) this;
        if (!(entity instanceof Player player)) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null || player.level() != mc.level) return;
        cir.setReturnValue(TierTags.nametag(player.getName().getString(), cir.getReturnValue(), player == mc.player));
    }
}
