package com.fxk.orbit.index;

import com.fxk.orbit.bridge.Routes;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.ZipFile;

/** Build an explicit allowlist from the verified release, including non-ASCII class names. */
public final class IndexVisual {
    private static final String SHA256 = "bb2e9cdadea4c38ed5bffa62459d2fce6c86b23d33c78ee2a3b38b02a5ac8966";
    private final Set<String> targets = new TreeSet<>();
    private final Set<String> hooks = new TreeSet<>();
    private final Map<String, Integer> counts = new TreeMap<>();

    public static void main(String[] args) throws Exception {
        var index = new IndexVisual();
        if (args.length == 2) {
            index.scan(Path.of(args[0]));
            index.verify(Path.of(args[1]));
        } else {
            Path original = Path.of(args[1]);
            Files.createDirectories(original.getParent());
            MessageDigest hash = MessageDigest.getInstance("SHA-256");
            try (var out = new DigestOutputStream(Files.newOutputStream(original), hash)) {
                for (int i = 2; i < args.length; i++) Files.copy(Path.of(args[i]), out);
            }
            if (!SHA256.equals(HexFormat.of().formatHex(hash.digest()))) throw new IOException("Wrong FXKVisual build");
            index.scan(original);
            index.generate(Path.of(args[0]));
        }
    }

    private static ClassNode read(ZipFile jar, String file) throws IOException {
        try (var in = jar.getInputStream(Objects.requireNonNull(jar.getEntry(file), file))) {
            var node = new ClassNode();
            new ClassReader(in).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            return node;
        }
    }

    private void scan(Path path) throws IOException {
        try (var jar = new ZipFile(path.toFile())) {
            for (var entry : Collections.list(jar.entries())) {
                if (!entry.getName().endsWith(".class")) continue;
                var node = read(jar, entry.getName());
                for (var method : node.methods) {
                    if (Routes.route(method) == 0) continue;
                    // FXK mixins are already merged into Minecraft when Orbit sees them.
                    if (!node.name.startsWith("com/fxkvisual/mixin/client/")) {
                        targets.add(node.name.replace('/', '.'));
                    }
                    for (var insn : method.instructions) {
                        if (insn instanceof MethodInsnNode call && call.owner.equals(Routes.HOOKS)) {
                            hooks.add(call.name + call.desc);
                            counts.merge(call.name, 1, Integer::sum);
                        }
                    }
                }
            }
        }
        if (counts.getOrDefault("draw", 0) != 64 || counts.getOrDefault("begin", 0) != 64) {
            throw new IOException("Incomplete FXKVisual index: " + counts);
        }
        System.out.println("FXKVisual: " + targets.size() + " render classes, calls: " + counts);
    }

    private void generate(Path dir) throws IOException {
        Path source = dir.resolve("com/fxk/orbit/mixin/RenderTargets.java");
        Files.createDirectories(source.getParent());
        Files.writeString(source, """
                package com.fxk.orbit.mixin;
                import org.spongepowered.asm.mixin.*;
                @Pseudo
                @Mixin(remap = false, targets = {"%s"})
                abstract class RenderTargets {}
                """.formatted(String.join("\",\n\"", targets)));
    }

    private void verify(Path remapped) throws IOException {
        try (var jar = new ZipFile(remapped.toFile())) {
            var node = read(jar, Routes.HOOKS + ".class");
            int flags = Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC;
            for (var method : node.methods) {
                if ((method.access & flags) == flags) hooks.remove(method.name + method.desc);
            }
            if (!hooks.isEmpty()) throw new IOException("Missing remapped render hooks: " + hooks);
            var mixin = read(jar, "com/fxk/orbit/mixin/RenderTargets.class");
            var annotation = mixin.invisibleAnnotations.stream().filter(a -> a.desc.endsWith("/Mixin;")).findFirst().orElseThrow();
            // Tiny Remapper normalizes the dotted names in @Mixin to internal names.
            var actual = (List<?>)annotation.values.get(annotation.values.indexOf("targets") + 1);
            if (!actual.stream().map(value -> value.toString().replace('/', '.')).toList().equals(List.copyOf(targets))) {
                throw new IOException("Render target list changed");
            }
        }
    }
}
