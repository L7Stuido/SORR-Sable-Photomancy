package cn.v16diesel.client;

import com.shanhaii.omiyadashpanels.audio.AudioFiles;
import java.nio.file.*;
import java.util.*;

public class CacheProbe {
    public static String exercise(String json, Map<String,Path> sources) throws Exception {
        var profile=RunningProfile.parse(json);
        var expected=new HashSet<String>();
        for (var layer : profile.layers()) expected.add(layer.hash());
        assert !expected.isEmpty();
        var requests=new ArrayList<String>();
        var cacheDir=Path.of("sound-recovery");
        var cache=new RunningAssets(cacheDir,requests::add);
        var clips=new RunningClip[profile.layers().size()];
        try {
            for (int i=0; i<300 && requests.size()<expected.size(); i++) {
                assert !cache.ready(profile,clips,1);
                Thread.sleep(5);
                cache.tick(1);
            }
            assert requests.size()==expected.size() && expected.equals(Set.copyOf(requests)) : requests;
            for (var hash : requests) AudioFiles.store(cacheDir,hash,Files.readAllBytes(sources.get(hash)));
            for (int i=0; i<400 && !cache.ready(profile,clips,22); i++) {
                Thread.sleep(5);
                cache.tick(22);
            }
            assert cache.ready(profile,clips,22) : "cache did not recover";
            for (var clip : clips) assert clip.samples().length>0;
            return "PASS loco-sound missing -> "+requests.size()+" requests -> "+clips.length+" decoded layers";
        } finally {
            cache.clear();
        }
    }
}
