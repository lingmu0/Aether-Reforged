package net.xuwu.aetherreforged;

import com.google.gson.JsonObject;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.IOException;
import java.util.List;

/** Read class files without loading the client, applying mixins or creating a graphics context. */
final class MixinVerification {
    private MixinVerification() {}

    static void verify(JsonObject config) throws IOException {
        String prefix = config.get("package").getAsString().replace('.', '/') + "/";
        for (String side : List.of("client", "mixins", "server")) {
            if (!config.has(side)) continue;
            for (var name : config.getAsJsonArray(side)) {
                verifyMixin(readClass(prefix + name.getAsString().replace('.', '/')), side);
            }
        }
    }

    private static void verifyMixin(ClassNode mixin, String side) throws IOException {
        AnnotationNode declaration = annotation(mixin.invisibleAnnotations, "Mixin");
        List<?> targets = (List<?>) value(declaration, "value");
        if (targets == null) targets = ((List<?>) value(declaration, "targets")).stream()
                .map(n -> Type.getObjectType(n.toString().replace('.', '/'))).toList();
        boolean optional = annotation(mixin.invisibleAnnotations, "Pseudo") != null
                || annotation(mixin.visibleAnnotations, "Pseudo") != null;
        for (Object type : targets) {
            String targetName = ((Type) type).getInternalName();
            // Check optional targets whenever their dependency is on the test classpath.
            if (optional && MixinVerification.class.getResource("/" + targetName + ".class") == null) continue;
            ClassNode target = readClass(targetName);
            if (target.name.startsWith("net/minecraft/client/") && !side.equals("client")) {
                throw new AssertionError("Client mixin registered on server: " + target.name);
            }
            for (var field : mixin.fields) {
                if (annotation(field.visibleAnnotations, "Shadow") != null) {
                    checkField(target, field.name, field.desc);
                }
            }
            for (MethodNode method : mixin.methods) {
                var accessor = annotation(method.visibleAnnotations, "Accessor");
                if (accessor != null) {
                    Type result = Type.getReturnType(method.desc);
                    Type fieldType = result == Type.VOID_TYPE ? Type.getArgumentTypes(method.desc)[0] : result;
                    checkField(target, (String) value(accessor, "value"), fieldType.getDescriptor());
                }
                var invoker = annotation(method.visibleAnnotations, "Invoker");
                if (invoker != null) checkMethod(target, value(invoker, "value") + method.desc);
                if (annotation(method.visibleAnnotations, "Shadow") != null) checkMethod(target, method.name + method.desc);
                checkInjectors(target, method.visibleAnnotations);
                checkInjectors(target, method.invisibleAnnotations);
            }
        }
    }

    private static void checkInjectors(ClassNode owner, List<AnnotationNode> annotations) {
        if (annotations == null) return;
        for (var injector : annotations) {
            if (!(value(injector, "method") instanceof List<?> methods)) continue;
            Object at = value(injector, "at");
            for (var selector : methods) {
                MethodNode method = checkMethod(owner, (String) selector);
                // @Inject has an array of @At, MixinExtras wrappers have a single @At.
                for (Object entry : at instanceof List<?> list ? list : List.of(at)) {
                    var point = (AnnotationNode) entry;
                    Object kind = value(point, "value");
                    if (!"INVOKE".equals(kind) && !"FIELD".equals(kind)) continue;
                    String expected = (String) value(point, "target");
                    int count = 0;
                    for (var insn : method.instructions) {
                        if ("INVOKE".equals(kind) && insn instanceof MethodInsnNode call
                                && ("L" + call.owner + ";" + call.name + call.desc).equals(expected)) count++;
                        if ("FIELD".equals(kind) && insn instanceof FieldInsnNode field
                                && ("L" + field.owner + ";" + field.name + ":" + field.desc).equals(expected)) count++;
                    }
                    int ordinal = value(point, "ordinal") instanceof Integer index ? index : -1;
                    if (count == 0 || ordinal >= count) {
                        throw new AssertionError("Missing " + kind + " " + expected + " in " + owner.name + "." + selector);
                    }
                }
            }
        }
    }

    private static ClassNode readClass(String name) throws IOException {
        try (var stream = MixinVerification.class.getResourceAsStream("/" + name + ".class")) {
            if (stream == null) throw new AssertionError("Missing class " + name);
            ClassNode node = new ClassNode();
            new ClassReader(stream).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            return node;
        }
    }

    private static AnnotationNode annotation(List<AnnotationNode> annotations, String name) {
        if (annotations == null) return null;
        for (var node : annotations) if (node.desc.endsWith("/" + name + ";")) return node;
        return null;
    }

    private static Object value(AnnotationNode annotation, String key) {
        if (annotation.values == null) return null;
        for (int i = 0; i < annotation.values.size(); i += 2) {
            if (annotation.values.get(i).equals(key)) return annotation.values.get(i + 1);
        }
        return null;
    }

    private static MethodNode checkMethod(ClassNode owner, String selector) {
        return owner.methods.stream().filter(m -> (m.name + m.desc).equals(selector)).findFirst()
                .orElseThrow(() -> new AssertionError("Missing method " + owner.name + "." + selector));
    }

    private static void checkField(ClassNode owner, String name, String descriptor) {
        if (owner.fields.stream().noneMatch(f -> f.name.equals(name) && f.desc.equals(descriptor))) {
            throw new AssertionError("Missing field " + owner.name + "." + name + " " + descriptor);
        }
    }
}
