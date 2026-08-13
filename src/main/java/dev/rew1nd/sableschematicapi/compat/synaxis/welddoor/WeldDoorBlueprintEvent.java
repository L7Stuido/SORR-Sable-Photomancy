package dev.rew1nd.sableschematicapi.compat.synaxis.welddoor;

import com.verr1.synaxis.compat.sableblueprint.weld.WeldConstraintDefinition;
import com.verr1.synaxis.compat.sableblueprint.weld.WeldConstraintService;
import dev.rew1nd.sableschematicapi.SableSchematicApi;
import dev.rew1nd.sableschematicapi.api.blueprint.BlueprintBlockRef;
import dev.rew1nd.sableschematicapi.api.blueprint.BlueprintPlaceSession;
import dev.rew1nd.sableschematicapi.api.blueprint.BlueprintSaveSession;
import dev.rew1nd.sableschematicapi.api.blueprint.SableBlueprintEvent;
import dev.rew1nd.sableschematicapi.compat.BlueprintRefTags;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

/** Persists Photomancy's door-mode state beside Synaxis' weld blueprint data. */
final class WeldDoorBlueprintEvent implements SableBlueprintEvent {
    private static final ResourceLocation ID = SableSchematicApi.id("synaxis/weld_doors");
    private static final String DOORS = "doors";
    private static final String WELD_ID = "weld_id";
    private static final String CONTROL_REF = "control_ref";
    private static final String OPEN = "open";
    private static final String CURVE = "curve";
    private static final String CURVE_X1 = "curve_x1";
    private static final String CURVE_Y1 = "curve_y1";
    private static final String CURVE_X2 = "curve_x2";
    private static final String CURVE_Y2 = "curve_y2";

    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public void onSaveAfterBlocks(final BlueprintSaveSession session, final CompoundTag data) {
        if (session == null || data == null) {
            return;
        }

        final ListTag doors = new ListTag();
        for (final WeldConstraintDefinition definition : WeldConstraintService.definitions(session.level())) {
            final WeldDoorSavedData.Entry entry = WeldDoorSavedData.get(session.level()).get(definition.weldId());
            if (entry == null || !WeldDoorService.supportsDoorModeForBlueprint(definition)) {
                continue;
            }

            final BlueprintBlockRef controlRef = session.blockRef(entry.controlPos()).orElse(null);
            if (controlRef == null) {
                continue;
            }

            final CompoundTag door = new CompoundTag();
            door.putUUID(WELD_ID, definition.weldId());
            door.put(CONTROL_REF, BlueprintRefTags.write(controlRef));
            door.putBoolean(OPEN, entry.open());
            door.putInt(CURVE, entry.curve().ordinal());
            door.putDouble(CURVE_X1, entry.curveX1());
            door.putDouble(CURVE_Y1, entry.curveY1());
            door.putDouble(CURVE_X2, entry.curveX2());
            door.putDouble(CURVE_Y2, entry.curveY2());
            doors.add(door);
        }

        if (!doors.isEmpty()) {
            data.put(DOORS, doors);
        }
    }

    @Override
    public void onPlaceAfterBlockEntities(final BlueprintPlaceSession session, final CompoundTag data) {
        if (session == null || data == null) {
            return;
        }

        final ListTag doors = data.getList(DOORS, Tag.TAG_COMPOUND);
        for (int index = 0; index < doors.size(); index++) {
            final CompoundTag door = doors.getCompound(index);
            if (!door.hasUUID(WELD_ID) || !door.contains(CONTROL_REF, Tag.TAG_COMPOUND)) {
                continue;
            }

            final BlockPos controlPos = BlueprintRefTags.read(door, CONTROL_REF)
                    .map(session::mapBlock)
                    .orElse(null);
            if (controlPos == null) {
                continue;
            }

            WeldDoorService.queueBlueprintRestore(
                    session,
                    door.getUUID(WELD_ID),
                    controlPos,
                    door.getBoolean(OPEN),
                    WeldDoorCurve.fromOrdinal(door.getInt(CURVE)),
                    finiteOr(door, CURVE_X1, 0.25D),
                    finiteOr(door, CURVE_Y1, 0.10D),
                    finiteOr(door, CURVE_X2, 0.25D),
                    finiteOr(door, CURVE_Y2, 1.00D)
            );
        }
    }

    private static double finiteOr(final CompoundTag tag, final String key, final double fallback) {
        final double value = tag.contains(key, Tag.TAG_DOUBLE) ? tag.getDouble(key) : fallback;
        return Double.isFinite(value) ? value : fallback;
    }
}
