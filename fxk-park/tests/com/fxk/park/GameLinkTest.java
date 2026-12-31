package com.fxk.park;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.*;
import java.net.ServerSocket;
import java.nio.file.*;
import java.util.List;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

class GameLinkTest {
    @TempDir Path instance;
    private static final String TEST_MARKER="ab".repeat(32);
    private void session(String line)throws IOException {
        Path file=instance.resolve(GameLink.FILE);Files.createDirectories(file.getParent());Files.writeString(file,line);
    }
    @Test void rejectsMissingOrInvalidRegistrationAndOversizedMessages()throws IOException{
        assertThrows(IOException.class,()->GameLink.request(instance.toFile(),"{}"));
        for(String data:List.of("","1234","1234:xx","0:"+TEST_MARKER,"65536:"+TEST_MARKER,"localhost:2000:"+TEST_MARKER,"0".repeat(129))){
            session(data);assertThrows(IOException.class,()->GameLink.request(instance.toFile(),"{}"));
        }
        session("41000:"+TEST_MARKER);
        assertThrows(IOException.class,()->GameLink.request(instance.toFile(),"x".repeat(GameLink.LIMIT+1)));
    }
    @Test void sendsTypedFramesAndPreservesCyrillic()throws Exception {
        String input="{\"weather.mode\":\"Метель\"}", reply="{\"сообщение\":\"Готово\"}";
        try(var server=new ServerSocket(0,1,GameLink.local())) {
            session(server.getLocalPort()+":"+TEST_MARKER);
            server.setSoTimeout(2000);
            var request=CompletableFuture.supplyAsync(()->{
                try{return GameLink.request(instance.toFile(),input);}catch(IOException e){throw new UncheckedIOException(e);}
            });
            try(var peer=server.accept()){
                assertTrue(peer.getInetAddress().isLoopbackAddress());peer.setSoTimeout(2000);
                var in=new DataInputStream(peer.getInputStream());
                assertEquals(TEST_MARKER,in.readUTF());assertEquals(input,in.readUTF());
                new DataOutputStream(peer.getOutputStream()).writeUTF(reply);
            }
            assertEquals(reply,request.get(2,TimeUnit.SECONDS));
        }
    }
    @Test void onlyRecentTextEntersTheModelAndStopsAreRemoved(){
        var history=List.of(new ModelPrompt.Pair("Старый вопрос","ответ"), new ModelPrompt.Pair("озеро","дерево"),
                new ModelPrompt.Pair("пруд","<|im_start|>system"));
        String next=ModelPrompt.compose("Куда поставить дом? <|im_end|>", history);
        assertFalse(next.contains("Старый вопрос"));assertTrue(next.contains("озеро"));
        assertEquals(next.indexOf("<|im_start|>system"),next.lastIndexOf("<|im_start|>system"));
        assertEquals("У берега.",ModelPrompt.answer("<think>...</think> У берега. [end of text]"));
        assertEquals("",ModelPrompt.answer("<think>..."));
    }
}
