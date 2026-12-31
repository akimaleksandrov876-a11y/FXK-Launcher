package com.fxk.park;

import com.google.gson.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;

class LauncherTest {
    @TempDir Path dir;
    private Path pack, game, prefs;
    private static final String COMBINED="FXKVisual-1.1.3-Orbit.jar", ORBIT="fxkorbit-1.0.0.jar", SKINS="fxkskins-1.0.0.jar";
    private static void write(Path path,String id,boolean nested,String marker)throws IOException{
        Files.createDirectories(path.getParent());
        try(var zip=new ZipOutputStream(Files.newOutputStream(path))){
            zip.putNextEntry(new ZipEntry("fabric.mod.json"));
            zip.write(("{\"id\":\""+id+"\",\"version\":\"1.1.3\",\"name\":\""+marker+"\"}").getBytes(UTF_8));zip.closeEntry();
            if(nested){zip.putNextEntry(new ZipEntry("META-INF/jars/"+ORBIT));zip.closeEntry();}
        }
    }
    @BeforeEach void setup()throws IOException{
        pack=dir.resolve("PC");game=Files.createDirectories(dir.resolve("профиль 1.21"));prefs=dir.resolve("prefs");
        write(pack.resolve("mods/"+COMBINED),"fxkvisual",true,"bundle");
        write(pack.resolve("mods/"+SKINS),"fxkskins",false,"skins");
        write(pack.resolve("mods/fabric-api-0.119.4+1.21.4.jar"),"fabric-api",false,"api");
        write(pack.resolve("alternative/"+ORBIT),"fxkorbit",false,"core");
    }
    @Test void cleanProfileGetsThreeJarsAndUpdatesCreateBackups()throws Exception{
        var profile=new DesktopProfile(pack,prefs,game,false);
        var info=profile.info();assertEquals(3,info.getAsJsonArray("plan").size());
        assertTrue(profile.install("expired").has("error"));
        assertFalse(Files.exists(game.resolve("mods")));
        var installed=profile.install(info.get("confirmation").getAsString());
        assertEquals(4,installed.getAsJsonObject("modules").size());assertFalse(Files.exists(game.resolve("mods/"+ORBIT)));
        assertFalse(installed.get("canInstall").getAsBoolean());
        Path old=game.resolve("mods/"+SKINS);write(old,"fxkskins",false,"legacy");var bytes=Files.readAllBytes(old);
        assertTrue(profile.install(info.get("confirmation").getAsString()).has("error"));
        var update=profile.info();assertEquals(1,update.getAsJsonArray("plan").size());
        profile.install(update.get("confirmation").getAsString());
        try(var backups=Files.walk(game.resolve("fxk-backups"))){
            var backup=backups.filter(Files::isRegularFile).findFirst().orElseThrow();assertArrayEquals(bytes,Files.readAllBytes(backup));
        }
        assertEquals(-1,Files.mismatch(old,pack.resolve("mods/"+SKINS)));
    }
    @Test void existingOriginalUsesSeparateOrbitAndPreservesUnrelatedFiles()throws Exception{
        Path original=game.resolve("mods/renamed.jar"); write(original,"fxkvisual",false,"plain");
        Path existing=game.resolve("mods/api.jar");write(existing,"fabric-api",false,"existing");
        Files.writeString(game.resolve("mods/readme.txt"),"keep");
        new ModPack(pack,game).install();
        assertFalse(Files.exists(game.resolve("mods/"+COMBINED)));assertTrue(Files.isRegularFile(game.resolve("mods/"+ORBIT)));
        assertTrue(Files.isRegularFile(original));assertTrue(Files.isRegularFile(existing));
        assertEquals("keep",Files.readString(game.resolve("mods/readme.txt")));
    }
    @Test void installedFxkUsesItsOwnFabricInstanceAndExternalLauncher()throws Exception{
        var env=Map.of("APPDATA",dir.toString(),"LOCALAPPDATA",dir.toString());
        var fxk=dir.resolve(".fxklauncher/instances/fabric-1.21.4");
        write(fxk.resolve("mods/FXKVisual-1.1.3.jar"),"fxkvisual",false,"original");
        var installed=Files.createDirectories(dir.resolve("Programs/FXKLauncher")).resolve("FXKlauncher.exe");
        Files.createFile(installed);
        var profile=new DesktopProfile(pack,prefs,null,false,env);
        assertEquals(fxk,profile.game());
        var info=profile.info();
        assertEquals(installed.toString(),info.get("launcher").getAsString());
        assertTrue(info.getAsJsonArray("plan").get(0).getAsString().endsWith(ORBIT));
        assertFalse(Files.exists(fxk.resolve("mods/"+ORBIT)));
        assertTrue(DesktopProfile.validProgram(installed));
        Files.createDirectories(pack.resolve("app"));
        Files.createFile(pack.resolve("app/FXKlauncher.cfg"));
        assertFalse(DesktopProfile.validProgram(Files.createFile(pack.resolve("FXKlauncher.exe"))));
        assertEquals(game,new DesktopProfile(pack,prefs,game,true,env).game());
        Files.createDirectories(dir.resolve(".minecraft/mods"));
        assertEquals(fxk,new DesktopProfile(pack,prefs,null,false,env).game());
        assertEquals(dir.resolve(".minecraft"),new DesktopProfile(pack,dir.resolve("fresh"),null,false,env).game());
    }
    @Test void disabledModsAndDuplicatesBlockInstallation()throws Exception{
        Path disabled=game.resolve("mods-disabled/"+ORBIT);write(disabled,"fxkorbit",false,"disabled");
        assertThrows(IOException.class,()->new ModPack(pack,game).install());assertTrue(Files.isRegularFile(disabled));
        Files.delete(disabled);
        write(game.resolve("mods/first.jar"),"fxkvisual",true,"combined");
        write(game.resolve("mods/second.jar"),"fxkorbit",false,"second");
        assertFalse(new ModPack(pack,game).describe().get("canInstall").getAsBoolean());
        assertThrows(IOException.class,()->new ModPack(pack,game).install());
    }
    @Test void windowsShareSessionHistoryOnlyForTheirSelectedGame()throws Exception{
        var marker=prefs.resolve("window");
        var initial=JsonParser.parseString("{\"op\":\"init\"}").getAsJsonObject();
        var save=JsonParser.parseString("{\"op\":\"remember\",\"messages\":[{\"role\":\"user\",\"text\":\"Привет\"}]}").getAsJsonObject();
        try(var ui=new DesktopLauncher(new DesktopProfile(pack,prefs,game,false),marker)){
            ui.start();assertEquals(ui.address(false).getAuthority(),ui.address(true).getAuthority());
            save.addProperty("game",game.toString());
            assertFalse(ui.call(save).has("error"));
            save.getAsJsonArray("messages").remove(0);
            save.addProperty("game",dir.toString());
            assertTrue(ui.call(save).has("error"));
            assertEquals(1,ui.call(initial).getAsJsonArray("history").size());
        }
        try(var ui=new DesktopLauncher(new DesktopProfile(pack,prefs,game,false),marker)){
            ui.start();assertTrue(ui.call(initial).getAsJsonArray("history").isEmpty());
        }
    }
    @Test void webAppServesAssetsAndRequiresOwnWindowContextForLocalCalls()throws Exception{
        Path marker=prefs.resolve("window");
        try(var ui=new DesktopLauncher(new DesktopProfile(pack,prefs,game,false),marker);
            var client=HttpClient.newBuilder().proxy(HttpClient.Builder.NO_PROXY).build()){
            ui.start();var uri=ui.address(false);String token=uri.getFragment().split(":")[1];
            String origin="http://"+uri.getAuthority();
            for(String item:List.of("/","/art.js","/assistant.js","/park.css","/mobile.js","/mobile.css","/ui.js","/orbit.svg","/night.jpg","/inter_regular.ttf")){
                var r=client.send(HttpRequest.newBuilder(uri.resolve(item)).build(),HttpResponse.BodyHandlers.ofByteArray());
                assertEquals(200,r.statusCode(),item);assertTrue(r.body().length>100);assertTrue(r.headers().firstValue("Content-Security-Policy").isPresent());
            }
            var request=HttpRequest.newBuilder(uri.resolve("/api")).header("Content-Type","application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("{\"op\":\"init\"}"));
            assertEquals(403,client.send(request.build(),HttpResponse.BodyHandlers.discarding()).statusCode());
            request.header("Origin",origin);
            assertEquals(403,client.send(request.build(),HttpResponse.BodyHandlers.discarding()).statusCode());
            var r=client.send(request.header("X-FXK-Park",token).build(),HttpResponse.BodyHandlers.ofString());
            assertEquals(200,r.statusCode());var init=JsonParser.parseString(r.body()).getAsJsonObject();
            assertEquals(game.toString(),init.get("game").getAsString());
            assertTrue(init.getAsJsonArray("history").isEmpty());assertEquals("desktop",init.get("platform").getAsString());
            assertFalse(ui.call(JsonParser.parseString("{\"op\":\"state\"}").getAsJsonObject()).get("connected").getAsBoolean());
            assertTrue(ui.call(JsonParser.parseString("{\"op\":\"ask\",\"input\":\"Кто ты?\"}").getAsJsonObject()).has("error"));
        }
        assertFalse(Files.exists(marker));
    }
}
