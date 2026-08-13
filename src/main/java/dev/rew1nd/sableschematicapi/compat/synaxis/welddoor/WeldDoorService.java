package dev.rew1nd.sableschematicapi.compat.synaxis.welddoor;

import com.verr1.synaxis.compat.sableblueprint.weld.WeldConstraintDefinition;
import com.verr1.synaxis.compat.sableblueprint.weld.WeldConstraintMode;
import com.verr1.synaxis.compat.sableblueprint.weld.WeldConstraintService;
import com.verr1.synaxis.compat.sableblueprint.weld.WeldSelectionPoint;
import com.verr1.synaxis.foundation.network.WeldConstraintApplyPayload;
import com.verr1.synaxis.foundation.physics.BodyId;
import com.verr1.synaxis.foundation.physics.PhysicsSnapshot;
import com.verr1.synaxis.foundation.physics.SynaxisPhysics;
import dev.rew1nd.sableschematicapi.SableSchematicApi;
import dev.rew1nd.sableschematicapi.api.blueprint.BlueprintPlaceSession;
import dev.rew1nd.sableschematicapi.api.blueprint.SableBlueprintEventRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Quaterniond;
import org.joml.Quaterniondc;
import org.joml.Vector3d;
import org.joml.Vector3dc;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Bridges Synaxis weld limits to a simple server-authoritative door control. */
public final class WeldDoorService {
    private static final int BLUEPRINT_RESTORE_TIMEOUT_TICKS = 100;
    private static final Map<UUID, Boolean> PENDING_MODE = new HashMap<>();
    private static final Map<UUID, PendingSettings> PENDING_SETTINGS = new HashMap<>();
    private static final Map<UUID, PendingBlueprintDoor> PENDING_BLUEPRINT_DOORS = new ConcurrentHashMap<>();
    private static final ThreadLocal<ApplyContext> CURRENT_APPLY = new ThreadLocal<>();
    private static boolean registered;

    private WeldDoorService() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        NeoForge.EVENT_BUS.addListener(WeldDoorService::onRightClickBlock);
        NeoForge.EVENT_BUS.addListener(WeldDoorService::onServerTick);
        NeoForge.EVENT_BUS.addListener(WeldDoorService::onServerStopped);
        SableBlueprintEventRegistry.register(new WeldDoorBlueprintEvent());
    }

    public static void setPendingMode(final ServerPlayer player, final boolean enabled) {
        if (player == null) {
            return;
        }
        if (enabled) {
            PENDING_MODE.put(player.getUUID(), true);
        } else {
            PENDING_MODE.remove(player.getUUID());
        }
    }

    public static void setPendingSettings(final ServerPlayer player,
                                          final WeldDoorCurve curve,
                                          final double curveX1, final double curveY1,
                                          final double curveX2, final double curveY2) {
        if (player != null) {
            PENDING_SETTINGS.put(player.getUUID(), new PendingSettings(curve, curveX1, curveY1, curveX2, curveY2));
        }
    }

    public static void clearPendingMode(final ServerPlayer player) {
        if (player != null) {
            PENDING_MODE.remove(player.getUUID());
            PENDING_SETTINGS.remove(player.getUUID());
        }
    }

    public static void beginWeldApply(final ServerPlayer player, final WeldConstraintApplyPayload payload) {
        if (player == null || payload == null || !PENDING_MODE.getOrDefault(player.getUUID(), false)) {
            CURRENT_APPLY.remove();
            return;
        }
        if (!supportsDoorMode(payload)) {
            CURRENT_APPLY.remove();
            return;
        }
        CURRENT_APPLY.set(new ApplyContext(player.getUUID(), null));
    }

    public static void captureWeldSelection(final ServerLevel level,
                                            final WeldSelectionPoint pointB,
                                            final WeldConstraintApplyPayload payload) {
        final ApplyContext context = CURRENT_APPLY.get();
        if (context == null || level == null || pointB == null || !supportsDoorMode(payload)) {
            return;
        }
        CURRENT_APPLY.set(context.withControlPos(pointB.blockPos()));
    }

    public static void onWeldRestored(final ServerLevel level,
                                      final WeldConstraintDefinition definition,
                                      final WeldConstraintService.OperationResult result) {
        final ApplyContext context = CURRENT_APPLY.get();
        if (context == null || level == null || definition == null || result == null || !result.success()
                || context.controlPos() == null || !supportsDoorMode(definition)) {
            return;
        }

        final boolean powered = level.hasNeighborSignal(context.controlPos());
        final PendingSettings settings = PENDING_SETTINGS.getOrDefault(context.playerId(), PendingSettings.DEFAULT);
        final WeldDoorSavedData.Entry entry = new WeldDoorSavedData.Entry(
                definition.weldId(), context.controlPos(), powered, powered,
                settings.curve(), settings.curveX1(), settings.curveY1(), settings.curveX2(), settings.curveY2()
        );
        WeldDoorSavedData.get(level).put(entry);
        moveToEndpoint(level, definition, entry.open());
    }

    static void queueBlueprintRestore(final BlueprintPlaceSession session,
                                     final UUID sourceWeldId,
                                     final BlockPos controlPos,
                                     final boolean open,
                                     final WeldDoorCurve curve,
                                     final double curveX1, final double curveY1,
                                     final double curveX2, final double curveY2) {
        if (session == null || sourceWeldId == null || controlPos == null) {
            return;
        }
        final UUID placedWeldId = session.allocateMappedUuid(sourceWeldId);
        PENDING_BLUEPRINT_DOORS.put(placedWeldId, new PendingBlueprintDoor(
                session.level().dimension(), placedWeldId, controlPos.immutable(), open,
                curve, curveX1, curveY1, curveX2, curveY2, BLUEPRINT_RESTORE_TIMEOUT_TICKS
        ));
    }

    public static void endWeldApply(final ServerPlayer player) {
        CURRENT_APPLY.remove();
        clearPendingMode(player);
    }

    private static void onRightClickBlock(final PlayerInteractEvent.RightClickBlock event) {
        if (event.getSide().isClient() || event.getHand() != InteractionHand.MAIN_HAND
                || !(event.getEntity() instanceof final ServerPlayer player)) {
            return;
        }

        final ServerLevel level = player.serverLevel();
        final BodyId clickedBody = SynaxisPhysics.bodyAt(level, event.getPos()).orElse(null);
        if (clickedBody == null || clickedBody.isGround()) {
            return;
        }

        final WeldDoorSavedData data = WeldDoorSavedData.get(level);
        for (final WeldConstraintDefinition definition : WeldConstraintService.definitions(level)) {
            if (!definition.bodyB().equals(clickedBody)) {
                continue;
            }
            final WeldDoorSavedData.Entry entry = data.get(definition.weldId());
            if (entry == null || level.hasNeighborSignal(entry.controlPos())) {
                continue;
            }
            final boolean open = !entry.open();
            if (moveToEndpoint(level, definition, open)) {
                data.put(entry.withState(false, open));
            }
        }
    }

    private static void onServerTick(final ServerTickEvent.Post event) {
        for (final ServerLevel level : event.getServer().getAllLevels()) {
            tickLevel(level);
        }
    }

    private static void tickLevel(final ServerLevel level) {
        restoreBlueprintDoors(level);
        final WeldDoorSavedData data = WeldDoorSavedData.get(level);
        if (data.entries().isEmpty()) {
            return;
        }

        final Map<UUID, WeldConstraintDefinition> definitions = new HashMap<>();
        for (final WeldConstraintDefinition definition : WeldConstraintService.definitions(level)) {
            definitions.put(definition.weldId(), definition);
        }

        for (final WeldDoorSavedData.Entry entry : data.entries()) {
            final WeldConstraintDefinition definition = definitions.get(entry.weldId());
            if (definition == null || !supportsDoorMode(definition)) {
                data.remove(entry.weldId());
                continue;
            }

            final boolean powered = level.hasNeighborSignal(entry.controlPos());
            if (powered != entry.powered()) {
                if (moveToEndpoint(level, definition, powered)) {
                    data.put(entry.withState(powered, powered));
                }
            } else {
                // The 1.0.8 locking model is deliberately server-tick based.
                // It leaves Synaxis' own constraint solver untouched while B is idle.
                moveToEndpoint(level, definition, entry.open());
            }
        }
    }

    private static boolean moveToEndpoint(final ServerLevel level,
                                          final WeldConstraintDefinition definition,
                                          final boolean open) {
        final PhysicsSnapshot bodyA = SynaxisPhysics.editor().snapshot(level, definition.bodyA()).orElse(null);
        final PhysicsSnapshot bodyB = SynaxisPhysics.editor().snapshot(level, definition.bodyB()).orElse(null);
        if (bodyA == null || bodyB == null || bodyA.isEmpty() || bodyB.isEmpty()) {
            return false;
        }

        final Vector3d anchorWorld = bodyA.modelToWorldPosition(definition.anchorA(), new Vector3d());
        final Quaterniond jointFrame = new Quaterniond(bodyA.orientation()).mul(definition.frameA()).normalize();
        final Quaterniond targetOrientation = new Quaterniond(jointFrame)
                .mul(new Quaterniond(definition.frameB()).conjugate()).normalize();
        if (definition.mode() == WeldConstraintMode.HINGE) {
            final double angle = open ? definition.angularLimit().orElseThrow().nativeMax()
                    : definition.angularLimit().orElseThrow().nativeMin();
            targetOrientation.set(jointFrame).rotateX(angle)
                    .mul(new Quaterniond(definition.frameB()).conjugate()).normalize();
        } else if (definition.mode() == WeldConstraintMode.SLIDER) {
            final double distance = open ? definition.linearLimit().orElseThrow().maxDistance()
                    : definition.linearLimit().orElseThrow().minDistance();
            anchorWorld.add(jointFrame.transform(new Vector3d(distance, 0.0D, 0.0D)));
        }
        final Vector3d anchorOffsetModel = new Vector3d(definition.anchorB()).sub(bodyB.centerOfMassModel());
        targetOrientation.transform(anchorOffsetModel);
        return SynaxisPhysics.editor().teleport(level, definition.bodyB(),
                anchorWorld.sub(anchorOffsetModel), targetOrientation, true);
    }

    private static boolean supportsDoorMode(final WeldConstraintApplyPayload payload) {
        return payload != null && ((payload.mode() == WeldConstraintMode.HINGE && payload.angularLimit().isPresent())
                || (payload.mode() == WeldConstraintMode.SLIDER && payload.linearLimit().isPresent()));
    }

    private static boolean supportsDoorMode(final WeldConstraintDefinition definition) {
        return definition != null && ((definition.mode() == WeldConstraintMode.HINGE && definition.angularLimit().isPresent())
                || (definition.mode() == WeldConstraintMode.SLIDER && definition.linearLimit().isPresent()));
    }

    static boolean supportsDoorModeForBlueprint(final WeldConstraintDefinition definition) {
        return supportsDoorMode(definition);
    }

    private static void onServerStopped(final ServerStoppedEvent event) {
        PENDING_MODE.clear();
        PENDING_SETTINGS.clear();
        PENDING_BLUEPRINT_DOORS.clear();
        CURRENT_APPLY.remove();
    }

    private record PendingSettings(WeldDoorCurve curve, double curveX1, double curveY1,
                                   double curveX2, double curveY2) {
        private static final PendingSettings DEFAULT = new PendingSettings(
                WeldDoorCurve.LINEAR, 0.25D, 0.10D, 0.25D, 1.00D
        );
    }

    private record ApplyContext(UUID playerId, BlockPos controlPos) {
        private ApplyContext withControlPos(final BlockPos controlPos) {
            return new ApplyContext(this.playerId, controlPos == null ? null : controlPos.immutable());
        }
    }

    private static void restoreBlueprintDoors(final ServerLevel level) {
        if (PENDING_BLUEPRINT_DOORS.isEmpty()) {
            return;
        }
        final Map<UUID, WeldConstraintDefinition> definitions = new HashMap<>();
        for (final WeldConstraintDefinition definition : WeldConstraintService.definitions(level)) {
            definitions.put(definition.weldId(), definition);
        }
        for (final Map.Entry<UUID, PendingBlueprintDoor> mapEntry : PENDING_BLUEPRINT_DOORS.entrySet()) {
            final PendingBlueprintDoor pending = mapEntry.getValue();
            if (!pending.dimension().equals(level.dimension())) {
                continue;
            }
            final WeldConstraintDefinition definition = definitions.get(pending.weldId());
            if (definition != null && supportsDoorMode(definition)) {
                final boolean powered = level.hasNeighborSignal(pending.controlPos());
                final boolean open = powered || pending.open();
                final WeldDoorSavedData.Entry entry = new WeldDoorSavedData.Entry(
                        pending.weldId(), pending.controlPos(), powered, open,
                        pending.curve(), pending.curveX1(), pending.curveY1(), pending.curveX2(), pending.curveY2()
                );
                WeldDoorSavedData.get(level).put(entry);
                moveToEndpoint(level, definition, entry.open());
                PENDING_BLUEPRINT_DOORS.remove(mapEntry.getKey(), pending);
            } else if (pending.remainingTicks() <= 1) {
                SableSchematicApi.LOGGER.warn("Skipped weld-door blueprint restore for {}: Synaxis weld was not restored.",
                        pending.weldId());
                PENDING_BLUEPRINT_DOORS.remove(mapEntry.getKey(), pending);
            } else {
                PENDING_BLUEPRINT_DOORS.replace(mapEntry.getKey(), pending, pending.nextTick());
            }
        }
    }

    private record PendingBlueprintDoor(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension,
                                        UUID weldId, BlockPos controlPos, boolean open, WeldDoorCurve curve,
                                        double curveX1, double curveY1, double curveX2, double curveY2,
                                        int remainingTicks) {
        private PendingBlueprintDoor {
            controlPos = controlPos.immutable();
            curve = curve == null ? WeldDoorCurve.LINEAR : curve;
        }

        private PendingBlueprintDoor nextTick() {
            return new PendingBlueprintDoor(this.dimension, this.weldId, this.controlPos, this.open, this.curve,
                    this.curveX1, this.curveY1, this.curveX2, this.curveY2, this.remainingTicks - 1);
        }
    }
}
