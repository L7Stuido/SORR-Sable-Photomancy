package dev.rew1nd.sableschematicapi.compat.synaxis.welddoor;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Persistent, per-dimension state for Synaxis weld door controls. */
public final class WeldDoorSavedData extends SavedData {
    private static final String DATA_NAME = "sable_photomancy_weld_doors";
    private static final String ENTRIES_TAG = "entries";
    private static final String WELD_ID_TAG = "weld_id";
    private static final String CONTROL_POS_TAG = "control_pos";
    private static final String POWERED_TAG = "powered";
    private static final String OPEN_TAG = "open";
    private static final String CURVE_TAG = "curve";
    private static final String CURVE_X1_TAG = "curve_x1";
    private static final String CURVE_Y1_TAG = "curve_y1";
    private static final String CURVE_X2_TAG = "curve_x2";
    private static final String CURVE_Y2_TAG = "curve_y2";
    private static final SavedData.Factory<WeldDoorSavedData> FACTORY =
            new SavedData.Factory<>(WeldDoorSavedData::new, WeldDoorSavedData::load);

    private final Map<UUID, Entry> entries = new LinkedHashMap<>();

    public static WeldDoorSavedData get(final ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, DATA_NAME);
    }

    public List<Entry> entries() {
        return List.copyOf(this.entries.values());
    }

    public Entry get(final UUID weldId) {
        return weldId == null ? null : this.entries.get(weldId);
    }

    public void put(final Entry entry) {
        if (entry == null) {
            return;
        }
        this.entries.put(entry.weldId(), entry);
        this.setDirty();
    }

    public void remove(final UUID weldId) {
        if (weldId != null && this.entries.remove(weldId) != null) {
            this.setDirty();
        }
    }

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider registries) {
        final ListTag serialized = new ListTag();
        for (final Entry entry : this.entries.values()) {
            final CompoundTag value = new CompoundTag();
            value.putUUID(WELD_ID_TAG, entry.weldId());
            value.putLong(CONTROL_POS_TAG, entry.controlPos().asLong());
            value.putBoolean(POWERED_TAG, entry.powered());
            value.putBoolean(OPEN_TAG, entry.open());
            value.putInt(CURVE_TAG, entry.curve().ordinal());
            value.putDouble(CURVE_X1_TAG, entry.curveX1());
            value.putDouble(CURVE_Y1_TAG, entry.curveY1());
            value.putDouble(CURVE_X2_TAG, entry.curveX2());
            value.putDouble(CURVE_Y2_TAG, entry.curveY2());
            serialized.add(value);
        }
        tag.put(ENTRIES_TAG, serialized);
        return tag;
    }

    private static WeldDoorSavedData load(final CompoundTag tag, final HolderLookup.Provider registries) {
        final WeldDoorSavedData result = new WeldDoorSavedData();
        final ListTag serialized = tag.getList(ENTRIES_TAG, CompoundTag.TAG_COMPOUND);
        for (int index = 0; index < serialized.size(); index++) {
            final CompoundTag value = serialized.getCompound(index);
            if (!value.hasUUID(WELD_ID_TAG) || !value.contains(CONTROL_POS_TAG)) {
                continue;
            }
            final UUID weldId = value.getUUID(WELD_ID_TAG);
            result.entries.put(weldId, new Entry(
                    weldId,
                    BlockPos.of(value.getLong(CONTROL_POS_TAG)),
                    value.getBoolean(POWERED_TAG),
                    value.getBoolean(OPEN_TAG),
                    WeldDoorCurve.fromOrdinal(value.getInt(CURVE_TAG)),
                    value.contains(CURVE_X1_TAG) ? value.getDouble(CURVE_X1_TAG) : 0.25D,
                    value.contains(CURVE_Y1_TAG) ? value.getDouble(CURVE_Y1_TAG) : 0.10D,
                    value.contains(CURVE_X2_TAG) ? value.getDouble(CURVE_X2_TAG) : 0.25D,
                    value.contains(CURVE_Y2_TAG) ? value.getDouble(CURVE_Y2_TAG) : 1.00D
            ));
        }
        return result;
    }

    public record Entry(UUID weldId, BlockPos controlPos, boolean powered, boolean open,
                        WeldDoorCurve curve, double curveX1, double curveY1,
                        double curveX2, double curveY2) {
        public Entry {
            if (weldId == null) {
                throw new IllegalArgumentException("weldId");
            }
            controlPos = controlPos == null ? BlockPos.ZERO : controlPos.immutable();
            curve = curve == null ? WeldDoorCurve.LINEAR : curve;
            curveX1 = finiteOr(curveX1, 0.25D);
            curveY1 = finiteOr(curveY1, 0.10D);
            curveX2 = finiteOr(curveX2, 0.25D);
            curveY2 = finiteOr(curveY2, 1.00D);
        }

        public Entry(final UUID weldId, final BlockPos controlPos,
                     final boolean powered, final boolean open) {
            this(weldId, controlPos, powered, open, WeldDoorCurve.LINEAR,
                    0.25D, 0.10D, 0.25D, 1.00D);
        }

        public Entry withState(final boolean powered, final boolean open) {
            return new Entry(this.weldId, this.controlPos, powered, open,
                    this.curve, this.curveX1, this.curveY1, this.curveX2, this.curveY2);
        }

        private static double finiteOr(final double value, final double fallback) {
            return Double.isFinite(value) ? value : fallback;
        }
    }
}
