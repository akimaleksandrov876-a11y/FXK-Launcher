package com.fxk.orbit.bridge;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** The 1.21.4 intermediary ABI. Shared by the build-time indexer and the Mixin plugin. */
public final class Routes {
    public static final String HOOKS = "com/fxk/orbit/bridge/DrawHooks";
    private static final String MC = "net/minecraft/";
    private static final String IMMEDIATE = MC + "class_4597$class_4598";
    private static final String PROVIDER = MC + "class_4597";

    private Routes() {}

    private static String hook(MethodInsnNode call) {
        return switch (call.owner) {
            case MC + "class_289" -> switch (call.name) {
                case "method_60827" -> "begin";
                case "method_60828" -> "clear";
                default -> null;
            };
            case MC + "class_286" -> call.name.equals("method_43433") ? "draw" : null;
            case MC + "class_327" -> switch (call.name) {
                case "method_27521", "method_27522" -> "text";
                default -> null;
            };
            case MC + "class_898" -> call.name.equals("method_62424") ? "entity" : null;
            case PROVIDER, IMMEDIATE -> switch (call.name) {
                case "getBuffer" -> "buffer";
                case "method_22994" -> "flush";
                default -> null;
            };
            case MC + "class_332" -> switch (call.name) {
                case "method_25294" -> "fill";
                case "method_25296" -> "gradient";
                case "method_49601" -> "border";
                case "method_25291", "method_25302" -> "texture";
                case "method_52710" -> "sprite";
                case "method_27534" -> "centered";
                case "method_51433" -> "text";
                case "method_51427" -> "item";
                case "method_51432" -> "overlay";
                default -> null;
            };
            default -> null;
        };
    }

    // Keep each call's stack effect identical, including the receiver of instance calls.
    public static int route(MethodNode method) {
        int count = 0;
        for (var insn : method.instructions) {
            if (!(insn instanceof MethodInsnNode call)) continue;
            String name = hook(call);
            if (name == null) continue;
            if (call.getOpcode() != Opcodes.INVOKESTATIC) {
                String receiver = name.equals("buffer") ? PROVIDER : call.owner;
                call.desc = "(L" + receiver + ";" + call.desc.substring(1);
            }
            call.itf = false;
            call.setOpcode(Opcodes.INVOKESTATIC);
            call.name = name;
            call.owner = HOOKS;
            count++;
        }
        return count;
    }
}
