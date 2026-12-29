import dev.rew1nd.sableschematicapi.audio.BlueprintAudio;
import dev.rew1nd.sableschematicapi.blueprint.preview.SableBlueprintPreviewNbt;
import dev.rew1nd.sableschematicapi.network.BlueprintToolServerActions;
import dev.rew1nd.sableschematicapi.network.BlueprintToolActionPayload;
import dev.rew1nd.sableschematicapi.network.SableSchematicApiPackets;
import dev.rew1nd.sableschematicapi.survival.manuscript.BlueprintWorldStore;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.nbt.*;
import java.nio.file.*;
import java.util.*;

public class Verify {
    static CompoundTag extra(CompoundTag root) {
        for (var body : root.getList("sub_levels",Tag.TAG_COMPOUND)) {
            for (var t : ((CompoundTag)body).getList("block_entities",Tag.TAG_COMPOUND)) {
                var be = (CompoundTag)t;
                if (be.getString("id").equals("simurail:physics_bogey")) {
                    return be.getCompound("options").getCompound("type").getCompound("extra");
                }
            }
        }
        throw new AssertionError("missing bogey");
    }

    public static void main(String[] args) throws Exception {
        String base="dev.rew1nd.sableschematicapi.";
        for (var type : List.of("network.SableSchematicApiPackets","survival.BlueprintTableUploadHandler",
                "survival.manuscript.client.ManuscriptClientSession","survival.manuscript.ManuscriptServerSessions",
                "consist.SingleRegistration")) {
            Class.forName(base+type,false,Verify.class.getClassLoader()).getDeclaredMethods();
        }
        var old = SableBlueprintPreviewNbt.read(Files.readAllBytes(Path.of(args[1])));
        var legacy = extra(old).copy();
        var root = old.copy();
        String profile = """
            {"version":1,"mode":"sample","layers":[{"kind":"gear","state":"always","file":"%s","curve":[[0,0,1],[20,1,1]]}]}
            """.formatted("ab".repeat(32)).trim();
        extra(root).putString("omiya_audio_profile",profile);
        root.put("preview",new CompoundTag());
        byte[] oldData=SableBlueprintPreviewNbt.write(old);
        byte[] sent=SableBlueprintPreviewNbt.stripPreview(SableBlueprintPreviewNbt.write(root));
        var restored=extra(SableBlueprintPreviewNbt.read(sent));
        assert restored.getString("omiya_audio_profile").equals(profile);
        restored.remove("omiya_audio_profile");
        assert legacy.equals(restored);
        assert SableBlueprintPreviewNbt.stripPreview(sent)==sent;
        int growth=sent.length-SableBlueprintPreviewNbt.stripPreview(oldData).length;
        assert growth<1024;
        var data=new CompoundTag();
        data.putByteArray("data",sent);
        SableSchematicApiPackets.sendLoadRequest("BP101",net.minecraft.world.phys.Vec3.ZERO,sent);
        var actual = (BlueprintToolActionPayload)PacketDistributor.last;
        assert actual.action().equals(BlueprintToolServerActions.LOAD_BLUEPRINT);
        byte[] received = actual.data().getByteArray("data");
        assert Arrays.equals(received,sent);
        var target = Files.createDirectories(Path.of("worldB")).resolve("transfer.nbt");
        Files.write(target,received);
        var defaults = com.electronwill.nightconfig.core.CommentedConfig.inMemory();
        var spec = dev.rew1nd.sableschematicapi.survival.SableServerConfig.SPEC;
        spec.correct(defaults);
        var constructor = Class.forName("net.neoforged.fml.config.LoadedConfig").getDeclaredConstructors()[0];
        constructor.setAccessible(true);
        spec.acceptConfig((net.neoforged.fml.config.IConfigSpec.ILoadedConfig)
            constructor.newInstance(defaults, null, null));
        var worldB=BlueprintWorldStore.readRoot(target);
        assert extra(worldB).getString("omiya_audio_profile").equals(profile);
        if (args[0].equals("absent")) {
            BlueprintAudio.offer(oldData);
            BlueprintAudio.offer(sent);
            assert BlueprintAudio.table(true,null,sent);
            BlueprintAudio.filled(null,null);
        } else {
            var api=Class.forName("com.shanhaii.omiyadashpanels.api.VehicleAudioAssets");
            assert api.getField("calls").getInt(null)==1;
            assert api.getField("offered").get(null)==sent;
            SableSchematicApiPackets.sendAction(BlueprintToolServerActions.SAVE_SELECTION,data);
            SableSchematicApiPackets.sendAction(BlueprintToolServerActions.CAMERA_PLACE_CACHED,data);
            BlueprintAudio.offer(new byte[0]);
            assert !BlueprintAudio.table(false,null,sent);
            assert api.getField("calls").getInt(null)==1;
            for (var id : List.of(
                    BlueprintToolServerActions.CAMERA_PLACE_LOCAL, BlueprintToolServerActions.BLUEPRINT_TABLE_UPLOAD)) {
                SableSchematicApiPackets.sendAction(id,data);
            }
            BlueprintAudio.offer(sent);
            assert BlueprintAudio.table(true,null,sent);
            assert api.getField("calls").getInt(null)==5;
            assert api.getField("offered").get(null)==sent && api.getField("stored").get(null)==sent;
        }
        Files.writeString(Path.of(args[2]),args[0]+" PASS: verified hooks, BP101-P compressed "+sent.length+
            " bytes, delta "+growth+" bytes, profile "+profile.length()+" bytes, original keys "+legacy.getAllKeys());
    }
}
