package vn.rongtutien.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vn.rongtutien.RongClient;

// danh dau hinh ve cua nguoi dang cuoi rong
@Mixin(HumanoidMobRenderer.class)
public class SitMixin {
    @Inject(method = "extractHumanoidRenderState", at = @At("TAIL"))
    private static void rongtutien$mark(LivingEntity entity, HumanoidRenderState state, float partialTick,
                                        ItemModelResolver resolver, CallbackInfo ci) {
        if (entity == Minecraft.getInstance().player && RongClient.isRiding()) RongClient.riderState = state;
        else if (RongClient.riderState == state) RongClient.riderState = null;
    }
}
