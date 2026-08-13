package dev.rew1nd.sableschematicapi.mixin.synaxis;

import com.verr1.synaxis.foundation.network.WeldConstraintApplyPayload;
import dev.rew1nd.sableschematicapi.compat.synaxis.welddoor.WeldDoorService;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.verr1.synaxis.foundation.gizmo.server.EngageGizmoServerSessions", remap = false)
public abstract class EngageGizmoServerSessionsMixin {
    @Inject(method = "applyWeld", at = @At("HEAD"), require = 0)
    private static void sablePhotomancy$beginDoorWeld(final ServerPlayer player,
                                                       final WeldConstraintApplyPayload payload,
                                                       final CallbackInfo ci) {
        WeldDoorService.beginWeldApply(player, payload);
    }

    @Inject(method = "applyWeld", at = @At("RETURN"), require = 0)
    private static void sablePhotomancy$finishDoorWeld(final ServerPlayer player,
                                                        final WeldConstraintApplyPayload payload,
                                                        final CallbackInfo ci) {
        WeldDoorService.endWeldApply(player);
    }
}
