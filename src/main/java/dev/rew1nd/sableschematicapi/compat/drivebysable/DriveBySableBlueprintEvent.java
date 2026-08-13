package dev.rew1nd.sableschematicapi.compat.drivebysable;

import dev.rew1nd.sableschematicapi.SableSchematicApi;
import dev.rew1nd.sableschematicapi.api.blueprint.BlueprintBlockRef;
import dev.rew1nd.sableschematicapi.api.blueprint.BlueprintPlaceSession;
import dev.rew1nd.sableschematicapi.api.blueprint.BlueprintSaveSession;
import dev.rew1nd.sableschematicapi.api.blueprint.BlueprintSavedBlock;
import dev.rew1nd.sableschematicapi.api.blueprint.SableBlueprintEvent;
import dev.rew1nd.sableschematicapi.compat.BlueprintRefTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Optional reflection bridge for Drive-By-Sable. Reflection keeps the API
 * loadable when the optional mod is absent and avoids a hard dependency.
 */
final class DriveBySableBlueprintEvent implements SableBlueprintEvent {
    private static final ResourceLocation ID = SableSchematicApi.id("drivebysable/cables");
    private static final String CONNECTIONS = "connections";
    private static final String SOURCE_REF = "source_ref";
    private static final String SINK_REF = "sink_ref";
    private static final String DIRECTION = "direction";
    private static final String CHANNEL = "channel";
    private static final String SINK_CHANNEL = "sink_channel";
    private static final String SKIPPED_CONNECTIONS = "skipped_connections";
    private static final String MANAGER = "edn.lakeopossmc.drivebysable.cable.CableNetworkManager";

    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public void onSaveAfterBlocks(final BlueprintSaveSession session, final CompoundTag data) {
        try {
            final Class<?> managerClass = Class.forName(MANAGER);
            final Object manager = managerClass.getMethod("get", net.minecraft.world.level.Level.class)
                    .invoke(null, session.level());
            final Set<BlueprintBlockRef> savedRefs = new HashSet<>();
            for (final BlueprintSavedBlock block : session.savedBlocks().blocks()) {
                savedRefs.add(block.ref());
            }

            final ListTag connections = new ListTag();
            int scanned = 0;
            int skipped = 0;
            final Map<?, ?> network = (Map<?, ?>) manager.getClass().getMethod("getNetwork").invoke(manager);
            for (final Map.Entry<?, ?> sourceEntry : network.entrySet()) {
                final BlockPos sourcePos = BlockPos.of(((Number) sourceEntry.getKey()).longValue());
                final Optional<BlueprintBlockRef> sourceRef = session.blockRef(sourcePos);
                final Map<?, ?> channels = (Map<?, ?>) sourceEntry.getValue();
                for (final Map.Entry<?, ?> channelEntry : channels.entrySet()) {
                    for (final Object sink : (Set<?>) channelEntry.getValue()) {
                        scanned++;
                        final BlockPos sinkPos = BlockPos.of(((Number) invoke(sink, "position")).longValue());
                        final Optional<BlueprintBlockRef> sinkRef = session.blockRef(sinkPos);
                        if (sourceRef.isEmpty() && sinkRef.isEmpty()) {
                            continue;
                        }
                        if (sourceRef.isEmpty() || sinkRef.isEmpty()
                                || !savedRefs.contains(sourceRef.get()) || !savedRefs.contains(sinkRef.get())) {
                            skipped++;
                            continue;
                        }

                        final CompoundTag connection = new CompoundTag();
                        connection.put(SOURCE_REF, BlueprintRefTags.write(sourceRef.get()));
                        connection.put(SINK_REF, BlueprintRefTags.write(sinkRef.get()));
                        connection.putByte(DIRECTION, ((Number) invoke(sink, "direction")).byteValue());
                        connection.putString(CHANNEL, String.valueOf(channelEntry.getKey()));
                        final String sinkChannel = String.valueOf(invoke(sink, "sinkChannel"));
                        if (!sinkChannel.isEmpty()) {
                            connection.putString(SINK_CHANNEL, sinkChannel);
                        }
                        connections.add(connection);
                    }
                }
            }
            if (!connections.isEmpty()) {
                data.put(CONNECTIONS, connections);
            }
            if (skipped > 0) {
                data.putInt(SKIPPED_CONNECTIONS, skipped);
            }
            SableSchematicApi.LOGGER.info(
                    "Drive-By-Sable blueprint save: {} scanned, {} captured, {} skipped across {} saved blocks.",
                    scanned, connections.size(), skipped, savedRefs.size()
            );
        } catch (ReflectiveOperationException | RuntimeException e) {
            SableSchematicApi.LOGGER.warn("Drive-By-Sable blueprint save bridge failed.", e);
        }
    }

    @Override
    public void onPlaceAfterBlockEntities(final BlueprintPlaceSession session, final CompoundTag data) {
        final ListTag connections = data.getList(CONNECTIONS, Tag.TAG_COMPOUND);
        if (connections.isEmpty()) {
            return;
        }
        int restored = 0;
        int existing = 0;
        int skipped = 0;
        int failed = 0;
        try {
            final Class<?> managerClass = Class.forName(MANAGER);
            final Method hasConnection = managerClass.getMethod(
                    "hasConnection", net.minecraft.world.level.Level.class, BlockPos.class, BlockPos.class,
                    Direction.class, String.class, String.class);
            final Method createBlueprintConnection = managerClass.getMethod(
                    "createBlueprintConnection", net.minecraft.world.level.Level.class, BlockPos.class, BlockPos.class,
                    Direction.class, String.class, String.class);
            for (int i = 0; i < connections.size(); i++) {
                final CompoundTag connection = connections.getCompound(i);
                final @Nullable BlockPos source = BlueprintRefTags.read(connection, SOURCE_REF)
                        .map(session::mapBlock).orElse(null);
                final @Nullable BlockPos sink = BlueprintRefTags.read(connection, SINK_REF)
                        .map(session::mapBlock).orElse(null);
                if (source == null || sink == null || !connection.contains(DIRECTION, Tag.TAG_BYTE)
                        || !connection.contains(CHANNEL, Tag.TAG_STRING)) {
                    skipped++;
                    continue;
                }
                final Direction direction = Direction.from3DDataValue(connection.getByte(DIRECTION));
                final String channel = connection.getString(CHANNEL);
                final String sinkChannel = connection.getString(SINK_CHANNEL);
                if ((Boolean) hasConnection.invoke(null, session.level(), source, sink, direction, channel, sinkChannel)) {
                    existing++;
                } else if (((Enum<?>) createBlueprintConnection.invoke(
                        null, session.level(), source, sink, direction, channel, sinkChannel)).name().equals("OK")) {
                    restored++;
                } else {
                    failed++;
                }
            }
            if (restored > 0 || existing > 0) {
                syncPlayers(session);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            failed++;
            SableSchematicApi.LOGGER.warn("Drive-By-Sable blueprint restore bridge failed.", e);
        }
        if (restored > 0 || existing > 0 || skipped > 0 || failed > 0) {
            SableSchematicApi.LOGGER.info(
                    "Drive-By-Sable blueprint restore: {} restored, {} existing, {} skipped, {} failed.",
                    restored, existing, skipped, failed
            );
        }
    }

    private static Object invoke(final Object target, final String method) throws ReflectiveOperationException {
        return target.getClass().getMethod(method).invoke(target);
    }

    private static void syncPlayers(final BlueprintPlaceSession session) {
        try {
            final Class<?> packet = Class.forName(
                    "edn.lakeopossmc.drivebysable.network.CableNetworkFullSyncPacket");
            final Method sendTo = packet.getMethod("sendTo", ServerPlayer.class);
            for (final ServerPlayer player : session.level().players()) {
                sendTo.invoke(null, player);
            }
        } catch (ReflectiveOperationException e) {
            SableSchematicApi.LOGGER.debug("Drive-By-Sable network sync packet is unavailable.", e);
        }
    }
}
