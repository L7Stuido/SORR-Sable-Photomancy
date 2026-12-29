import com.shanhaii.omiyadashpanels.audio.AudioFiles;
import com.shanhaii.omiyadashpanels.audio.AudioReferences;
import dev.rew1nd.sableschematicapi.blueprint.preview.SableBlueprintPreviewNbt;
import dev.rew1nd.sableschematicapi.network.BlueprintToolActionPayload;
import dev.rew1nd.sableschematicapi.network.SableSchematicApiPackets;
import net.minecraft.nbt.*;
import net.neoforged.neoforge.network.PacketDistributor;
import java.nio.file.*;
import java.util.*;
import java.io.IOException;

public class Samples {
    public static void main(String[] args) throws Exception {
        var folder=Path.of(args[0]);
        var sources=new HashMap<String,Path>();
        try (var files=Files.walk(folder)) {
            for (var p : files.filter(f -> f.toString().endsWith(".ogg")).toList()) {
                sources.put(AudioFiles.sha(Files.readAllBytes(p)),p);
            }
        }
        assert AudioReferences.scan(Files.readAllBytes(Path.of(args[1]))).isEmpty();
        var all=new TreeSet<String>();
        var report=new ArrayList<String>();
        var api=Class.forName("com.shanhaii.omiyadashpanels.api.VehicleAudioAssets",false,Samples.class.getClassLoader());
        assert api.getMethod("offerBlueprint",byte[].class).getReturnType()==void.class;
        assert api.getMethod("register",net.minecraft.server.level.ServerPlayer.class,byte[].class).getReturnType()==void.class;
        report.add("PASS linked DP offerBlueprint and register");
        try (var files=Files.walk(folder)) {
            for (var p : files.filter(f -> f.toString().endsWith(".nbt") &&
                    f.getParent().getFileName().toString().equals("Sable-Schematics")).sorted().toList()) {
                var bytes=Files.readAllBytes(p);
                var original=AudioReferences.scan(bytes);
                var data=SableBlueprintPreviewNbt.stripPreview(bytes);
                SableSchematicApiPackets.sendLoadRequest(p.getFileName().toString(),net.minecraft.world.phys.Vec3.ZERO,data);
                var received=((BlueprintToolActionPayload)PacketDistributor.last).data().getByteArray("data");
                assert Arrays.equals(data,received);
                var refs=AudioReferences.scan(received);
                assert original.equals(refs);
                var extra=Verify.extra(SableBlueprintPreviewNbt.read(received));
                assert extra.equals(Verify.extra(SableBlueprintPreviewNbt.read(bytes)));
                if (p.getFileName().toString().equals("BP101-R.nbt")) {
                    report.add(cn.v16diesel.client.CacheProbe.exercise(extra.getString("omiya_audio_profile"),sources));
                }
                all.addAll(refs);
                report.add(p.getFileName()+" sha256="+AudioFiles.sha(bytes)+" size="+bytes.length+" refs="+refs.size());
            }
        }
        assert !all.isEmpty();
        Path cache=Path.of("empty-world-cache");
        long total=0;
        for (String hash : all) {
            try {
                AudioFiles.read(cache,hash);
                throw new AssertionError("unexpected cache hit");
            } catch (IOException missing) {
                assert !Files.exists(AudioFiles.path(cache,hash));
            }
            if (!sources.containsKey(hash)) throw new IOException("Missing sample "+hash);
            var content=Files.readAllBytes(sources.get(hash));
            AudioFiles.store(cache,hash,content);
            assert Arrays.equals(AudioFiles.read(cache,hash),content);
            total+=content.length;
        }
        report.add("PASS original and stripped references match, old blueprint 0 refs, "+
            all.size()+" missing -> verified cached OGG objects, "+total+" separate bytes");
        Files.write(Path.of(args[2]),report);
    }
}
