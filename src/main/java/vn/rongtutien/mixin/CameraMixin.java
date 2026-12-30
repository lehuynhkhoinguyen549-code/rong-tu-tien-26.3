package vn.rongtutien.mixin;

import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import vn.rongtutien.RongClient;

// F5 lui xa hon khi dang cuoi rong
@Mixin(Camera.class)
public class CameraMixin {
    @ModifyVariable(method = "getMaxZoom", at = @At("HEAD"), argsOnly = true)
    private float rongtutien$farther(float distance) {
        return RongClient.isRiding() ? distance * 4.0f : distance;
    }
}
