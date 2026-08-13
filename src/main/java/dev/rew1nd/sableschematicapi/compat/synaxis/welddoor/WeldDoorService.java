package dev.rew1nd.sableschematicapi.compat.synaxis.welddoor;

import com.verr1.synaxis.compat.sableblueprint.weld.WeldConstraintDefinition;
import com.verr1.synaxis.compat.sableblueprint.weld.WeldConstraintMode;
import com.verr1.synaxis.compat.sableblueprint.weld.WeldConstraintService;
import com.verr1.synaxis.compat.sableblueprint.weld.WeldSelectionPoint;
import com.verr1.synaxis.foundation.network.WeldConstraintApplyPayload;
import com.verr1.synaxis.foundation.physics.BodyId;
import com.verr1.synaxis.foundation.physics.PhysicsBodyView;
import com.verr1.synaxis.foundation.physics.PhysicsSnapshot;
import com.verr1.synaxis.foundation.physics.SynaxisPhysics;
import com.verr1.synaxis.foundation.physics.event.PhysicsSubstepContext;
import com.verr1.synaxis.foundation.physics.event.PhysicsSubstepPhase;
import dev.rew1nd.sableschematicapi.SableSchematicApi;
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
    private static final int TRAVEL_TICKS = 20;
    // Rates are intentionally below a one-step velocity correction. This keeps
    // the correction stable at Synaxis' low physics rates while holding B tightly.
    private static final double LINEAR_DAMPING = 18.0D;
    private static final double ANGULAR_DAMPING = 18.0D;
    private static final Map<UUID, Boolean> PENDING_MODE = new HashMap<>();
    private static final Map<UUID, PendingSettings> PENDING_SETTINGS = new HashMap<>();
    private static final Map<UUID, DoorMotion> ACTIVE_MOTIONS = new ConcurrentHashMap<>();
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
        SynaxisPhysics.substepEvents().register(
                SableSchematicApi.id("weld_door_lock"),
                PhysicsSubstepPhase.AFTER_CONTROLS,
                Integer.MAX_VALUE,
                WeldDoorService::onPhysicsSubstep
        );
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
        ACTIVE_MOTIONS.put(definition.weldId(), DoorMotion.locked(definition, entry.open()));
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
            data.put(entry.withState(false, open));
            startMotion(level, definition, entry, open);
        }
    }

    private static void onServerTick(final ServerTickEvent.Post event) {
        for (final ServerLevel level : event.getServer().getAllLevels()) {
            tickLevel(level);
        }
    }

    private static void tickLevel(final ServerLevel level) {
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
                ACTIVE_MOTIONS.remove(entry.weldId());
                continue;
            }

            final boolean powered = level.hasNeighborSignal(entry.controlPos());
            if (powered != entry.powered()) {
                data.put(entry.withState(powered, powered));
                startMotion(level, definition, entry, powered);
            } else {
                final DoorMotion motion = ACTIVE_MOTIONS.computeIfAbsent(
                        entry.weldId(), ignored -> DoorMotion.locked(definition, entry.open())
                );
                if (!motion.moving()) {
                    moveToEndpoint(level, definition, entry.open());
                }
            }
        }
    }

    private static void onPhysicsSubstep(final PhysicsSubstepContext context) {
        if (context.phase() != PhysicsSubstepPhase.AFTER_CONTROLS || ACTIVE_MOTIONS.isEmpty()) {
            return;
        }

        for (final DoorMotion motion : ACTIVE_MOTIONS.values()) {
            if (!motion.definition().bodyB().dimension().equals(context.dimension())) {
                continue;
            }
            final PhysicsBodyView bodyA = context.body(motion.definition().bodyA()).orElse(null);
            final PhysicsBodyView bodyB = context.body(motion.definition().bodyB()).orElse(null);
            if (bodyA == null || bodyB == null || bodyA.isEmpty() || bodyB.isEmpty()) {
                continue;
            }
            final DoorMotion active = motion.advance(context.timeStep());
            ACTIVE_MOTIONS.replace(motion.definition().weldId(), motion, active);
            if (active.moving()) {
                final var pose = context.pose(motion.bodyB()).orElse(null);
                if (pose != null) {
                    applyTargetPose(pose, motion.definition(), bodyA, bodyB, active.currentProgress());
                }
            } else {
                dampBody(context, motion.definition(), bodyA, bodyB, active.currentProgress());
            }
        }
    }

    private static void dampBody(final PhysicsSubstepContext context,
                                 final WeldConstraintDefinition definition,
                                 final PhysicsBodyView bodyA,
                                 final PhysicsBodyView bodyB,
                                 final double progress) {
        if (!context.canApplyForces() || bodyB.mass() <= 1.0E-9D) {
            return;
        }
        final TargetPose target = poseFor(definition, bodyA, bodyB, progress);
        final Vector3d targetVelocity = new Vector3d(bodyA.omega())
                .cross(new Vector3d(target.position()).sub(bodyA.positionWorld()))
                .add(bodyA.velocity());
        final Vector3d linearForce = targetVelocity.sub(bodyB.velocity())
                .mul(bodyB.mass() * LINEAR_DAMPING);
        context.forces(bodyB.bodyId()).ifPresent(force -> force.applyWorldForce(linearForce));
        final Vector3d angularTorque = new Vector3d(bodyA.omega()).sub(bodyB.omega())
                .mul(bodyB.mass() * ANGULAR_DAMPING);
        context.forces(bodyB.bodyId()).ifPresent(force -> force.applyWorldTorque(angularTorque));
    }

    private static void applyTargetPose(final com.verr1.synaxis.foundation.physics.PhysicsPoseSink pose,
                                        final WeldConstraintDefinition definition,
                                        final PhysicsBodyView bodyA,
                                        final PhysicsBodyView bodyB,
                                        final double progress) {
        final TargetPose target = poseFor(definition, bodyA, bodyB, progress);
        pose.setWorldPose(target.position(), target.orientation());
        pose.resetVelocity();
        pose.wakeUp();
    }

    private static void startMotion(final ServerLevel level,
                                    final WeldConstraintDefinition definition,
                                    final WeldDoorSavedData.Entry entry,
                                    final boolean open) {
        final DoorMotion existing = ACTIVE_MOTIONS.get(definition.weldId());
        if (existing != null) {
            ACTIVE_MOTIONS.put(definition.weldId(), existing.retarget(open ? 1.0D : 0.0D));
            return;
        }
        final PhysicsSnapshot bodyA = SynaxisPhysics.editor().snapshot(level, definition.bodyA()).orElse(null);
        final PhysicsSnapshot bodyB = SynaxisPhysics.editor().snapshot(level, definition.bodyB()).orElse(null);
        if (bodyA == null || bodyB == null || bodyA.isEmpty() || bodyB.isEmpty()) {
            ACTIVE_MOTIONS.put(definition.weldId(), DoorMotion.locked(definition, open));
            return;
        }
        final double startProgress = progressForPose(definition, bodyA, bodyB);
        ACTIVE_MOTIONS.put(definition.weldId(), new DoorMotion(
                definition, startProgress, open ? 1.0D : 0.0D, 0.0D,
                entry.curve(), entry.curveX1(), entry.curveY1(), entry.curveX2(), entry.curveY2()
        ));
    }

    private static boolean moveToEndpoint(final ServerLevel level,
                                          final WeldConstraintDefinition definition,
                                          final boolean open) {
        final PhysicsSnapshot bodyA = SynaxisPhysics.editor().snapshot(level, definition.bodyA()).orElse(null);
        final PhysicsSnapshot bodyB = SynaxisPhysics.editor().snapshot(level, definition.bodyB()).orElse(null);
        if (bodyA == null || bodyB == null || bodyA.isEmpty() || bodyB.isEmpty()) {
            return false;
        }

        final TargetPose target = poseFor(definition, bodyA, bodyB, open ? 1.0D : 0.0D);
        return SynaxisPhysics.editor().teleport(level, definition.bodyB(), target.position(), target.orientation(), true);
    }

    private static TargetPose poseFor(final WeldConstraintDefinition definition,
                                      final PhysicsBodyView bodyA,
                                      final PhysicsBodyView bodyB,
                                      final double progress) {
        final double value = clamp(progress);
        final Vector3d anchorWorld = bodyA.modelToWorldPosition(definition.anchorA(), new Vector3d());
        final Quaterniond jointFrame = new Quaterniond(bodyA.orientation()).mul(definition.frameA()).normalize();
        final Quaterniond targetOrientation = new Quaterniond(jointFrame)
                .mul(new Quaterniond(definition.frameB()).conjugate()).normalize();
        if (definition.mode() == WeldConstraintMode.HINGE) {
            final double min = definition.angularLimit().orElseThrow().nativeMin();
            final double max = definition.angularLimit().orElseThrow().nativeMax();
            targetOrientation.set(jointFrame).rotateX(min + (max - min) * value)
                    .mul(new Quaterniond(definition.frameB()).conjugate()).normalize();
        } else if (definition.mode() == WeldConstraintMode.SLIDER) {
            final double min = definition.linearLimit().orElseThrow().minDistance();
            final double max = definition.linearLimit().orElseThrow().maxDistance();
            anchorWorld.add(jointFrame.transform(new Vector3d(min + (max - min) * value, 0.0D, 0.0D)));
        }
        final Vector3d anchorOffsetModel = new Vector3d(definition.anchorB()).sub(bodyB.centerOfMassModel());
        targetOrientation.transform(anchorOffsetModel);
        return new TargetPose(anchorWorld.sub(anchorOffsetModel), targetOrientation);
    }

    private static double progressForPose(final WeldConstraintDefinition definition,
                                          final PhysicsBodyView bodyA,
                                          final PhysicsBodyView bodyB) {
        final Quaterniond jointFrame = new Quaterniond(bodyA.orientation()).mul(definition.frameA()).normalize();
        if (definition.mode() == WeldConstraintMode.SLIDER) {
            final Vector3d anchorA = bodyA.modelToWorldPosition(definition.anchorA(), new Vector3d());
            final Vector3d anchorB = bodyB.modelToWorldPosition(definition.anchorB(), new Vector3d());
            final double min = definition.linearLimit().orElseThrow().minDistance();
            final double max = definition.linearLimit().orElseThrow().maxDistance();
            final double range = max - min;
            return Math.abs(range) < 1.0E-9D ? 0.0D : clamp(jointFrame.transformInverse(anchorB.sub(anchorA)).x - min) / range;
        }
        return closestEndpoint(definition, bodyA, bodyB);
    }

    private static double closestEndpoint(final WeldConstraintDefinition definition,
                                          final PhysicsBodyView bodyA,
                                          final PhysicsBodyView bodyB) {
        final TargetPose lower = poseFor(definition, bodyA, bodyB, 0.0D);
        final TargetPose upper = poseFor(definition, bodyA, bodyB, 1.0D);
        return orientationDistance(bodyB.orientation(), upper.orientation())
                < orientationDistance(bodyB.orientation(), lower.orientation()) ? 1.0D : 0.0D;
    }

    private static double orientationDistance(final Quaterniondc first, final Quaterniondc second) {
        return Math.abs(first.x() * second.x() + first.y() * second.y()
                + first.z() * second.z() + first.w() * second.w());
    }

    private static double clamp(final double value) {
        return Math.max(0.0D, Math.min(1.0D, Double.isFinite(value) ? value : 0.0D));
    }

    private static boolean supportsDoorMode(final WeldConstraintApplyPayload payload) {
        return payload != null && ((payload.mode() == WeldConstraintMode.HINGE && payload.angularLimit().isPresent())
                || (payload.mode() == WeldConstraintMode.SLIDER && payload.linearLimit().isPresent()));
    }

    private static boolean supportsDoorMode(final WeldConstraintDefinition definition) {
        return definition != null && ((definition.mode() == WeldConstraintMode.HINGE && definition.angularLimit().isPresent())
                || (definition.mode() == WeldConstraintMode.SLIDER && definition.linearLimit().isPresent()));
    }

    private static void onServerStopped(final ServerStoppedEvent event) {
        PENDING_MODE.clear();
        PENDING_SETTINGS.clear();
        ACTIVE_MOTIONS.clear();
        CURRENT_APPLY.remove();
    }

    private record PendingSettings(WeldDoorCurve curve, double curveX1, double curveY1,
                                   double curveX2, double curveY2) {
        private static final PendingSettings DEFAULT = new PendingSettings(
                WeldDoorCurve.LINEAR, 0.25D, 0.10D, 0.25D, 1.00D
        );
    }

    private record DoorMotion(WeldConstraintDefinition definition, double start, double end,
                              double elapsed, WeldDoorCurve curve, double curveX1, double curveY1,
                              double curveX2, double curveY2) {
        private static DoorMotion locked(final WeldConstraintDefinition definition, final boolean open) {
            final double progress = open ? 1.0D : 0.0D;
            return new DoorMotion(definition, progress, progress, TRAVEL_TICKS,
                    WeldDoorCurve.LINEAR, 0.25D, 0.10D, 0.25D, 1.00D);
        }

        private BodyId bodyB() {
            return this.definition.bodyB();
        }

        private DoorMotion retarget(final double nextEnd) {
            return new DoorMotion(this.definition, this.currentProgress(), nextEnd, 0.0D,
                    this.curve, this.curveX1, this.curveY1, this.curveX2, this.curveY2);
        }

        private DoorMotion advance(final double substepSeconds) {
            return new DoorMotion(this.definition, this.start, this.end,
                    Math.min(TRAVEL_TICKS, this.elapsed + Math.max(0.0D, substepSeconds) * 20.0D),
                    this.curve, this.curveX1, this.curveY1, this.curveX2, this.curveY2);
        }

        private double currentProgress() {
            final double time = this.elapsed / TRAVEL_TICKS;
            final double eased = this.curve.apply(time, this.curveX1, this.curveY1, this.curveX2, this.curveY2);
            return this.start + (this.end - this.start) * eased;
        }

        private boolean moving() {
            return this.start != this.end && this.elapsed < TRAVEL_TICKS;
        }
    }

    private record TargetPose(Vector3dc position, Quaterniondc orientation) {
    }

    private record ApplyContext(UUID playerId, BlockPos controlPos) {
        private ApplyContext withControlPos(final BlockPos controlPos) {
            return new ApplyContext(this.playerId, controlPos == null ? null : controlPos.immutable());
        }
    }
}
