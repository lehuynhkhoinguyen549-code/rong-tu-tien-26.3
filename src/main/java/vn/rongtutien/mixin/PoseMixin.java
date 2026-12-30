package vn.rongtutien.mixin;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vn.rongtutien.RongClient;

// dang ngoi xep bang thien dinh, hai tay dat truoc bung, tho nhe
@Mixin(HumanoidModel.class)
public class PoseMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
    private void rongtutien$lotus(HumanoidRenderState state, CallbackInfo ci) {
        if (state != RongClient.riderState || !RongClient.isRiding()) return;
        HumanoidModel<?> m = (HumanoidModel<?>) (Object) this;
        float breath = (float) Math.sin(state.ageInTicks * 0.08f) * 0.04f;
        m.rightLeg.xRot = -1.50f;
        m.rightLeg.yRot = -0.95f;
        m.rightLeg.zRot = 0.0f;
        m.leftLeg.xRot = -1.36f;
        m.leftLeg.yRot = 0.95f;
        m.leftLeg.zRot = 0.0f;
        m.rightArm.xRot = -0.70f + breath;
        m.rightArm.yRot = -0.55f;
        m.rightArm.zRot = 0.12f;
        m.leftArm.xRot = -0.70f + breath;
        m.leftArm.yRot = 0.55f;
        m.leftArm.zRot = -0.12f;
    }
}
