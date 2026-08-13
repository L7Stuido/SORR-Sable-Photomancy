package dev.rew1nd.sableschematicapi.mixin.synaxis;

import com.verr1.synaxis.compat.sableblueprint.weld.WeldConstraintDefinition;
import com.verr1.synaxis.compat.sableblueprint.weld.WeldConstraintService;
import com.verr1.synaxis.compat.sableblueprint.weld.WeldSelectionPoint;
import com.verr1.synaxis.foundation.network.WeldConstraintApplyPayload;
import dev.rew1nd.sableschematicapi.compat.synaxis.welddoor.WeldDoorService;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.verr1.synaxis.compat.sableblueprint.weld.WeldConstraintService", remap = false)
public abstract class WeldConstraintServiceMixin {
    @Inject(method = "apply", at = @At("HEAD"), require = 0)
    private static void sablePhotomancy$captureDoorControlPosition(final ServerLevel level,
                                                                     final WeldSelectionPoint pointA,
                                                                     final WeldSelectionPoint pointB,
                                                                     final WeldConstraintService.EditBaseline baseline,
                                                                     final WeldConstraintApplyPayload payload,
                                                                     final CallbackInfoReturnable<WeldConstraintService.OperationResult> cir) {
        WeldDoorService.captureWeldSelection(level, pointB, payload);
    }

    @Inject(method = "restore", at = @At("RETURN"), require = 0)
    private static void sablePhotomancy$registerDoor(final ServerLevel level,
                                                      final WeldConstraintDefinition definition,
                                                      final CallbackInfoReturnable<WeldConstraintService.OperationResult> cir) {
        WeldDoorService.onWeldRestored(level, definition, cir.getReturnValue());
    }
}
