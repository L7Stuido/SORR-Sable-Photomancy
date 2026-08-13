package dev.rew1nd.sableschematicapi.compat.universalJoint;

import dev.rew1nd.sableschematicapi.api.blueprint.BlueprintBlockPlaceContext;
import dev.rew1nd.sableschematicapi.api.blueprint.BlueprintBlockRef;
import dev.rew1nd.sableschematicapi.api.blueprint.BlueprintBlockSaveContext;
import dev.rew1nd.sableschematicapi.api.blueprint.SableBlueprintBlockMapper;
import dev.rew1nd.sableschematicapi.compat.BlueprintRefTags;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.UUID;

final class HydraulicBlueprintMapper implements SableBlueprintBlockMapper {
    private static final String LINKED_POS = "LinkedPos";
    private static final String LINKED_SUB_LEVEL = "LinkedSubLevel";
    private static final String BLUEPRINT_LINK_REF = "sable_schematic_api:hydraulic_link_ref";

    @Override
    public @Nullable CompoundTag save(final BlueprintBlockSaveContext context, @Nullable final CompoundTag defaultTag) {
        if (defaultTag == null || context.blockEntity() == null) {
            return defaultTag;
        }
        final CompoundTag tag = defaultTag.copy();
        final BlockPos linkedPos = readLinkedPos(tag);
        if (linkedPos == null) {
            return tag;
        }
        final Optional<BlueprintBlockRef> ref = context.blockRef(linkedPos);
        if (ref.isEmpty()) {
            clearNativeLink(tag);
            return tag;
        }
        if (tag.hasUUID(LINKED_SUB_LEVEL) && context.subLevelRef(tag.getUUID(LINKED_SUB_LEVEL)).isEmpty()) {
            clearNativeLink(tag);
            return tag;
        }
        tag.put(BLUEPRINT_LINK_REF, BlueprintRefTags.write(ref.get()));
        clearNativeLink(tag);
        return tag;
    }

    @Override
    public void beforeLoadBlockEntity(final BlueprintBlockPlaceContext context, final CompoundTag tag) {
        final Optional<BlueprintBlockRef> ref = BlueprintRefTags.read(tag, BLUEPRINT_LINK_REF);
        tag.remove(BLUEPRINT_LINK_REF);
        clearNativeLink(tag);
        if (ref.isEmpty()) {
            return;
        }
        final BlockPos pos = context.mapBlock(ref.get());
        final ServerSubLevel subLevel = context.session().placedSubLevel(ref.get().subLevelId());
        if (pos != null && subLevel != null) {
            tag.put(LINKED_POS, NbtUtils.writeBlockPos(pos));
            tag.putUUID(LINKED_SUB_LEVEL, subLevel.getUniqueId());
        }
    }

    @Override
    public void afterLoadBlockEntity(final BlueprintBlockPlaceContext context, final BlockEntity blockEntity, final CompoundTag loadedTag) {
        final BlockPos linkedPos = readLinkedPos(loadedTag);
        if (linkedPos == null) {
            return;
        }
        final BlockEntity linked = context.level().getBlockEntity(linkedPos);
        if (linked == null) {
            return;
        }
        try {
            final java.lang.reflect.Method update = blockEntity.getClass().getMethod("updateReferenceTo", BlockPos.class, UUID.class);
            final UUID linkedUuid = loadedTag.hasUUID(LINKED_SUB_LEVEL) ? loadedTag.getUUID(LINKED_SUB_LEVEL) : null;
            if (linkedUuid != null) {
                update.invoke(blockEntity, linkedPos, linkedUuid);
            }
        } catch (ReflectiveOperationException ignored) {
            // The native NBT reference is already mapped; newer builds may resolve it on tick.
        }
    }

    private static @Nullable BlockPos readLinkedPos(final CompoundTag tag) {
        if (!tag.contains(LINKED_POS, Tag.TAG_INT_ARRAY)) {
            return null;
        }
        return NbtUtils.readBlockPos(tag, LINKED_POS).orElse(null);
    }

    private static void clearNativeLink(final CompoundTag tag) {
        tag.remove(LINKED_POS);
        tag.remove(LINKED_SUB_LEVEL);
    }
}
