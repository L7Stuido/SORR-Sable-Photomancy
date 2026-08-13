package dev.rew1nd.sableschematicapi.compat.gunwood;

import dev.rew1nd.sableschematicapi.SableSchematicApi;
import dev.rew1nd.sableschematicapi.api.blueprint.BlueprintBlockRef;
import dev.rew1nd.sableschematicapi.api.blueprint.BlueprintPlaceSession;
import dev.rew1nd.sableschematicapi.api.blueprint.BlueprintSaveSession;
import dev.rew1nd.sableschematicapi.api.blueprint.BlueprintSavedBlock;
import dev.rew1nd.sableschematicapi.api.blueprint.SableBlueprintEvent;
import dev.rew1nd.sableschematicapi.compat.BlueprintRefTags;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Set;

final class GunwoodBlueprintEvent implements SableBlueprintEvent {
    private static final ResourceLocation ID = SableSchematicApi.id("gunwood/painted_blocks");
    private static final String POSITIONS = "positions";
    private static final String REF = "ref";
    private static final String PAINTED_MANAGER = "io.github.stevezhang123.gunwood.paint.PaintedBlockManager";

    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public void onSaveAfterBlocks(final BlueprintSaveSession session, final CompoundTag data) {
        try {
            final Class<?> manager = Class.forName(PAINTED_MANAGER);
            final Method contains = manager.getMethod("contains", ServerLevel.class, BlockPos.class);
            final Set<BlueprintBlockRef> saved = new HashSet<>();
            final ListTag positions = new ListTag();
            for (final BlueprintSavedBlock block : session.savedBlocks().blocks()) {
                saved.add(block.ref());
                if ((Boolean) contains.invoke(null, session.level(), block.storagePos())) {
                    final CompoundTag entry = new CompoundTag();
                    entry.put(REF, BlueprintRefTags.write(block.ref()));
                    positions.add(entry);
                }
            }
            if (!positions.isEmpty()) {
                data.put(POSITIONS, positions);
            }
            SableSchematicApi.LOGGER.info(
                    "Gunwood blueprint save: {} painted blocks captured from {} saved blocks.",
                    positions.size(), saved.size()
            );
        } catch (ReflectiveOperationException | RuntimeException e) {
            SableSchematicApi.LOGGER.warn("Gunwood blueprint save bridge failed.", e);
        }
    }

    @Override
    public void onPlaceAfterBlockEntities(final BlueprintPlaceSession session, final CompoundTag data) {
        final ListTag positions = data.getList(POSITIONS, Tag.TAG_COMPOUND);
        if (positions.isEmpty()) {
            return;
        }
        try {
            final Class<?> manager = Class.forName(PAINTED_MANAGER);
            final Method addAllLongs = manager.getMethod("addAllLongs", ServerLevel.class, it.unimi.dsi.fastutil.longs.LongCollection.class);
            final it.unimi.dsi.fastutil.longs.LongArrayList mapped = new it.unimi.dsi.fastutil.longs.LongArrayList();
            for (int i = 0; i < positions.size(); i++) {
                BlueprintRefTags.read(positions.getCompound(i), REF)
                        .map(session::mapBlock)
                        .ifPresent(pos -> mapped.add(pos.asLong()));
            }
            if (!mapped.isEmpty()) {
                final Object changed = addAllLongs.invoke(null, session.level(), mapped);
                syncNearby(session.level(), mapped);
                SableSchematicApi.LOGGER.info("Gunwood blueprint restore: {} painted blocks restored ({} changed).", mapped.size(), changed);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            SableSchematicApi.LOGGER.warn("Gunwood blueprint restore bridge failed.", e);
        }
    }

    private static void syncNearby(final ServerLevel level, final it.unimi.dsi.fastutil.longs.LongArrayList positions)
            throws ReflectiveOperationException {
        final Class<?> networking = Class.forName("io.github.stevezhang123.gunwood.network.ModNetworking");
        final Method sync = networking.getMethod("syncAddedToNearby", ServerLevel.class, BlockPos.class, long[].class);
        sync.invoke(null, level, BlockPos.of(positions.getLong(0)), positions.toLongArray());
    }
}
