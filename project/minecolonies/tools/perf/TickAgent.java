package probe;

import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.security.ProtectionDomain;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** Test JVM only. Count work inside the remapped JAR without changing it on disk. */
public final class TickAgent implements ClassFileTransformer
{
    private static final String BUS = "com/minecolonies/fabric/common/MinecraftForge$EventBus";
    private static final String SERVER = "net/minecraft/server/MinecraftServer";
    private static final String CHANNEL = "com/minecolonies/fabric/network/simple/SimpleChannel";
    private static final String STUCK = "com/minecolonies/api/entity/pathfinding/PathingStuckHandler";
    private static final String NAV = "Lcom/minecolonies/api/entity/pathfinding/AbstractAdvancedPathNavigate;";
    private static final String RESULT = "com/minecolonies/api/entity/pathfinding/PathResult";
    private static final String PREVIEW = "com/ldtteam/structurize/client/BlueprintRenderer";
    private static final String CLIENT = "net/minecraft/class_310";

    public static void premain(String args, Instrumentation instrumentation)
    {
        instrumentation.addTransformer(new TickAgent());
    }

    @Override
    public byte[] transform(ClassLoader loader, String name, Class<?> type, ProtectionDomain domain, byte[] original)
    {
        if (!BUS.equals(name) && !SERVER.equals(name) && !CLIENT.equals(name) && !CHANNEL.equals(name) && !RESULT.equals(name)
            && !(PREVIEW.equals(name) && Boolean.getBoolean("probe.scenario"))
            && !(STUCK.equals(name) && Boolean.getBoolean("probe.colony"))) return null;
        ClassReader reader = new ClassReader(original);
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer)
        {
            @Override
            public MethodVisitor visitMethod(int access, String method, String descriptor, String signature, String[] exceptions)
            {
                MethodVisitor out = super.visitMethod(access, method, descriptor, signature, exceptions);
                boolean post = name.equals(BUS) && method.equals("post") && descriptor.equals("(Ljava/lang/Object;)Z");
                boolean prepare = name.equals(BUS) && method.equals("prepare");
                boolean tick = name.equals(SERVER) && method.equals("method_3748") && descriptor.equals("(Ljava/util/function/BooleanSupplier;)V");
                boolean frame = name.equals(CLIENT) && method.equals("method_1523") && descriptor.equals("(Z)V");
                boolean changes = name.equals(BUS) && !method.equals("<init>") && !method.equals("<clinit>");
                boolean channel = name.equals(CHANNEL);
                boolean encode = channel && method.equals("encode") && descriptor.equals("(Ljava/lang/Object;)[B");
                boolean path = name.equals(RESULT) && method.equals("startJob");
                boolean recovery = STUCK.equals(name) && descriptor.equals("(" + NAV + ")V");
                final boolean preview = PREVIEW.equals(name) && method.equals("draw");
                if (preview) return new MethodVisitor(Opcodes.ASM9, out)
                {
                    @Override public void visitCode()
                    {
                        super.visitCode();
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, "probe/ColonyClientProbe", "beginPreview", "()V", false);
                    }
                    @Override public void visitInsn(final int opcode)
                    {
                        if (opcode == Opcodes.RETURN)
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, "probe/ColonyClientProbe", "endPreview", "()V", false);
                        super.visitInsn(opcode);
                    }
                };
                if (!post && !tick && !frame && !prepare && !changes && !channel && !path && !recovery) return out;
                if (post || tick || frame || prepare || encode || path)
                    System.out.println("Probe attached to " + name + "." + method);
                return new MethodVisitor(Opcodes.ASM9, out)
                {
                    private void hook(String action)
                    {
                        if (post) super.visitVarInsn(Opcodes.ALOAD, 1);
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, "probe/TickRecorder", action,
                          post ? "(Ljava/lang/Object;)V" : "()V", false);
                    }

                    @Override public void visitCode()
                    {
                        super.visitCode();
                        if (post || tick || frame || prepare)
                            hook(post ? "postStart" : prepare ? "miss" : frame ? "frameStart" : "tickStart");
                    }
                    @Override public void visitFieldInsn(int op, String owner, String field, String desc)
                    {
                        super.visitFieldInsn(op, owner, field, desc);
                        if (changes && op == Opcodes.PUTFIELD && owner.equals(BUS) && field.equals("plans")) hook("invalidate");
                    }
                    @Override public void visitMethodInsn(int op, String owner, String action, String desc, boolean itf)
                    {
                        if (channel && action.equals("send") && owner.endsWith("/ServerPlayNetworking") && desc.endsWith("Lnet/minecraft/class_2540;)V"))
                        {
                            super.visitInsn(Opcodes.DUP);
                            super.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "io/netty/buffer/ByteBuf", "readableBytes", "()I", false);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, "probe/TickRecorder", "sent", "(I)V", false);
                        }
                        if (recovery && owner.endsWith("/MinecoloniesAIMetrics") && action.startsWith("recordStuck"))
                        {
                            super.visitVarInsn(Opcodes.ALOAD, 1);
                            super.visitVarInsn(Opcodes.ALOAD, 0);
                            super.visitFieldInsn(Opcodes.GETFIELD, STUCK, "stuckLevel", "I");
                            super.visitInsn(action.equals("recordStuckEvent") ? Opcodes.ICONST_0 : Opcodes.ICONST_1);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, "probe/ColonyLoadProbe", "stuck", "(" + NAV + "IZ)V", false);
                        }
                        if (path && action.equals("submit")) hook("submitted");
                        super.visitMethodInsn(op, owner, action, desc, itf);
                        if (prepare && action.equals("put") && owner.equals("java/util/concurrent/ConcurrentHashMap"))
                        {
                            super.visitVarInsn(Opcodes.ALOAD, 0);
                            super.visitFieldInsn(Opcodes.GETFIELD, BUS, "plans", "Ljava/util/concurrent/ConcurrentHashMap;");
                            super.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/util/concurrent/ConcurrentHashMap", "size", "()I", false);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, "probe/TickRecorder", "plan", "(I)V", false);
                        }
                    }

                    @Override public void visitInsn(int opcode)
                    {
                        if (encode && opcode == Opcodes.ARETURN)
                        {
                            super.visitInsn(Opcodes.DUP);
                            super.visitVarInsn(Opcodes.ALOAD, (access & Opcodes.ACC_STATIC) == 0 ? 1 : 0);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, "probe/TickRecorder", "encoded", "([BLjava/lang/Object;)V", false);
                        }
                        if (post && opcode == Opcodes.IRETURN) hook("postEnd");
                        if (tick && opcode == Opcodes.RETURN) hook("tickEnd");
                        if (frame && opcode == Opcodes.RETURN) hook("frameEnd");
                        super.visitInsn(opcode);
                    }
                };
            }
        }, 0);
        return writer.toByteArray();
    }
}
