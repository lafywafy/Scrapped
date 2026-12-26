// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.fml;

import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.net.URL;
import java.net.URLClassLoader;
import java.security.ProtectionDomain;
import org.objectweb.asm.*;
import static org.objectweb.asm.Opcodes.*;

/** Recover event types erased from precompiled Consumer method references at their creation sites. */
public final class ListenerInference implements ClassFileTransformer {
    public static void install(Instrumentation agent) {
        agent.addTransformer(new ListenerInference());
    }

    static final class ModClasses extends URLClassLoader {
        ModClasses(URL[] urls, ClassLoader parent) { super(urls, parent); }
    }

    @Override public byte[] transform(ClassLoader loader, String name, Class<?> previous,
                                      ProtectionDomain domain, byte[] bytes) {
        if (!(loader instanceof ModClasses) || previous != null) return null;
        ClassReader reader = new ClassReader(bytes);
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        boolean[] changed = {false};
        reader.accept(new ClassVisitor(ASM9, writer) {
            @Override public MethodVisitor visitMethod(int flags, String name, String desc, String sig, String[] errors) {
                return new MethodVisitor(ASM9, super.visitMethod(flags, name, desc, sig, errors)) {
                    @Override public void visitInvokeDynamicInsn(String method, String descriptor,
                                                                  Handle bootstrap, Object... args) {
                        super.visitInvokeDynamicInsn(method, descriptor, bootstrap, args);
                        if (!"accept".equals(method) || !descriptor.endsWith(")Ljava/util/function/Consumer;")
                                || !"java/lang/invoke/LambdaMetafactory".equals(bootstrap.getOwner())
                                || args.length < 3 || !(args[2] instanceof Type)) return;
                        Type[] params = ((Type) args[2]).getArgumentTypes();
                        if (params.length != 1 || params[0].getSort() != Type.OBJECT) return;
                        super.visitInsn(DUP);
                        super.visitLdcInsn(params[0]);
                        super.visitMethodInsn(INVOKESTATIC, "net/neoforged/bus/api/ListenerTypes", "remember",
                                "(Ljava/lang/Object;Ljava/lang/Class;)V", false);
                        changed[0] = true;
                    }
                };
            }
        }, 0);
        return changed[0] ? writer.toByteArray() : null;
    }
}
