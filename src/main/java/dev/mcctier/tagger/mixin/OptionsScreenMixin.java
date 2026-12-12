package dev.mcctier.tagger.mixin;

import dev.mcctier.tagger.gui.ScreenUtil;
import dev.mcctier.tagger.gui.TierScreen;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Adds an "MCCTIERS Menu" button (top-left) to Minecraft's Options screen. */
@Mixin(targets = {
        "net.minecraft.client.gui.screens.options.OptionsScreen",
        "net.minecraft.client.gui.screens.OptionsScreen"
})
public abstract class OptionsScreenMixin extends Screen {

    protected OptionsScreenMixin(Component title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"), require = 0)
    private void mcctier$addMenuButton(CallbackInfo ci) {
        Screen self = this;

        // Put the button right under "Accessibility Settings" (same column, same width).
        AbstractWidget anchor = null, lowest = null;
        for (Object o : this.children()) {
            if (!(o instanceof AbstractWidget w) || w.getHeight() != 20 || w.getY() > this.height - 40) continue;
            if (w.getMessage().getString().contains("Accessibility")) anchor = w;
            if (lowest == null || w.getY() > lowest.getY()) lowest = w;
        }
        if (anchor == null) anchor = lowest;

        int x = 6, y = 6, w = 110;
        if (anchor != null) {
            x = anchor.getX();
            y = anchor.getY() + anchor.getHeight() + 4;
            w = anchor.getWidth();
        }
        this.addRenderableWidget(Button.builder(Component.literal("MCCTIERS Menu"),
                b -> ScreenUtil.open(new TierScreen(self)))
                .bounds(x, y, w, 20).build());
    }
}
