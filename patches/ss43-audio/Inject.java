import java.nio.file.*;
import java.util.jar.JarFile;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import static org.objectweb.asm.Opcodes.*;

public class Inject {
    static final String ROOT = "dev/rew1nd/sableschematicapi/";
    static final String BRIDGE = ROOT+"audio/BlueprintAudio";
    static final String PLAYER = "Lnet/minecraft/server/level/ServerPlayer;";
    static final String MANUSCRIPT = "survival/manuscript/";

    // All targets are pinned to the SS43 v3.2 bytecode by build.py.
    private static void after(JarFile jar, Path out, String owner, String method,
                              String target, String hook, String desc, int... locals) throws Exception {
        var path = ROOT+owner+".class";
        var type = new ClassNode();
        new ClassReader(jar.getInputStream(jar.getJarEntry(path))).accept(type,0);
        int matches = 0;
        for (var m : type.methods) {
            if (!m.name.equals(method)) continue;
            for (var node : m.instructions.toArray()) {
                if (!(node instanceof MethodInsnNode call) || !call.name.equals(target)) continue;
                var added = new InsnList();
                for (int slot : locals) added.add(new VarInsnNode(ALOAD,slot));
                added.add(new MethodInsnNode(INVOKESTATIC, BRIDGE, hook, desc, false));
                m.instructions.insert(node,added);
                matches++;
            }
        }
        if (matches!=1) throw new IllegalStateException(path+" "+target+" matches="+matches);
        var writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        type.accept(writer);
        Files.createDirectories(out.resolve(path).getParent());
        Files.write(out.resolve(path),writer.toByteArray());
    }

    public static void main(String[] args) throws Exception {
        var out = Path.of(args[1]);
        try (var jar = new JarFile(args[0])) {
            after(jar,out,"network/SableSchematicApiPackets","sendAction","sendToServer","sent",
                    "(Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/nbt/CompoundTag;)V",0,1);
            // Keep the original boolean on the stack. Local 4 is the accepted, preview-stripped NBT.
            after(jar,out,"survival/BlueprintTableUploadHandler","handleUpload","uploadBlueprint",
                    "table","(Z"+PLAYER+"[B)Z",0,4);
            after(jar,out,MANUSCRIPT+"client/ManuscriptClientSession","upload","send","offer","([B)V",1);
            after(jar,out,MANUSCRIPT+"ManuscriptServerSessions","fill","setState","filled",
                    "("+PLAYER+"L"+ROOT+MANUSCRIPT+"BlueprintAlias;)V",0,2);
        }
    }
}
