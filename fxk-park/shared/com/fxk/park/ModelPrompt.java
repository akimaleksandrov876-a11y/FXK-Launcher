package com.fxk.park;

import java.util.List;

/** ChatML on both platforms. The generator only receives conversation text, never a tool or command channel. */
public final class ModelPrompt {
    public static final int INPUT_LIMIT = 640;
    private static final String SYSTEM = "Ты Парк, дружелюбный помощник игрока в Minecraft Java 1.21.4. "
            + "Отвечай по-русски, на ты. Дай конкретный, полезный ответ в 2–4 предложениях. "
            + "Честно говори, если не знаешь. Ты только общаешься, настройки меняет игрок в интерфейсе.";

    public static final class Pair {
        public final String question, answer;
        public Pair(String question, String answer) { this.question = question; this.answer = answer; }
    }

    private ModelPrompt() {}

    private static String clean(String raw, int max) {
        String s = raw.trim().replace("<|", "‹|").replace("|>", "|›").replace("<think>", "")
                .replace("</think>", "").replace("/think", "").replace('\0', ' ');
        return s.length() <= max ? s : s.substring(0, max);
    }

    public static String compose(String input, List<Pair> memory) {
        StringBuilder out = new StringBuilder("<|im_start|>system\n").append(SYSTEM).append("<|im_end|>\n");
        for (int i = Math.max(0, memory.size() - 2); i < memory.size(); i++) {
            Pair pair = memory.get(i);
            out.append("<|im_start|>user\n").append(clean(pair.question, 160)).append("<|im_end|>\n")
                    .append("<|im_start|>assistant\n").append(clean(pair.answer, 260)).append("<|im_end|>\n");
        }
        return out.append("<|im_start|>user\n").append(clean(input, INPUT_LIMIT)).append(" /no_think<|im_end|>\n")
                .append("<|im_start|>assistant\n<think>\n\n</think>\n\n").toString();
    }

    public static String answer(String raw) {
        int endThought = raw.lastIndexOf("</think>");
        if (endThought >= 0) raw = raw.substring(endThought + 8);
        for (String stop : new String[]{"<think>", "<|", "[end of text]"}) {
            int index = raw.indexOf(stop);
            if (index >= 0) raw = raw.substring(0, index);
        }
        return raw.replace("**", "").trim();
    }
}
