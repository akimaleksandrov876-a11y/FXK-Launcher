package com.fxk.orbit.bridge;

import com.fxk.orbit.OrbitClient;
import com.fxk.orbit.voxel.SkinDeep;
import com.fxk.park.GameLink;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;

import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Locale;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** The client has no browser, model, generation thread or assistant UI. Only typed visual requests reach Minecraft. */
public final class ParkBridge {
    private static final Path GAME=FabricLoader.getInstance().getGameDir().toAbsolutePath().normalize();
    private static final Path SESSION=GAME.resolve(GameLink.FILE);
    private static final AtomicBoolean opening=new AtomicBoolean();
    private static volatile ServerSocket server;
    private static String marker;
    private static ParkCatalog catalog;
    private static net.minecraft.client.world.ClientWorld world;
    private static volatile String status="Парк";
    private static volatile long until;

    private ParkBridge(){}
    public static void register(){
        ClientPlayConnectionEvents.JOIN.register((net,send,mc)->invalidate());
        ClientPlayConnectionEvents.DISCONNECT.register((net,mc)->invalidate());
        if(Boolean.getBoolean("fxk.park.disabled"))return;
        try{
            byte[] bytes=new byte[32];new SecureRandom().nextBytes(bytes);
            String key=HexFormat.of().formatHex(bytes);
            ServerSocket socket=new ServerSocket(0,4,GameLink.local());
            server=socket;
            marker=socket.getLocalPort()+":"+key;
            Files.createDirectories(SESSION.getParent());
            Path temp=Files.createTempFile(SESSION.getParent(),"fxkpark-",".tmp");
            try{
                Files.writeString(temp,marker);
                Files.move(temp,SESSION,StandardCopyOption.REPLACE_EXISTING);
            }finally{Files.deleteIfExists(temp);}
            Thread.ofPlatform().daemon().name("FXK Park link").start(()->listen(socket,key));
        }catch(IOException|RuntimeException ex){
            shutdown();OrbitClient.LOG.warn("Park: local visual controls unavailable",ex);
        }
    }
    private static void invalidate(){catalog=null;world=null;}
    private static void listen(ServerSocket source,String key){
        while(!source.isClosed())try(Socket connection=source.accept()){
            if(!connection.getInetAddress().isLoopbackAddress())continue;
            connection.setSoTimeout(1200);
            var in=new DataInputStream(new BufferedInputStream(connection.getInputStream()));
            if(!key.equals(in.readUTF()))continue;
            String request=in.readUTF();
            if(request.length()>GameLink.LIMIT)continue;
            var data=JsonParser.parseString(request).getAsJsonObject();
            var task=new FutureTask<>(()->onClient(data));
            MinecraftClient.getInstance().execute(task);
            String reply;
            try{reply=task.get(2600,TimeUnit.MILLISECONDS);}
            catch(TimeoutException e){task.cancel(false);reply="{\"error\":\"Игра занята. Повторите запрос.\"}";}
            new DataOutputStream(connection.getOutputStream()).writeUTF(reply);
        }catch(InterruptedException ex){Thread.currentThread().interrupt();return;}
        catch(ExecutionException ex){OrbitClient.LOG.warn("Park: could not read visual preferences",ex.getCause());}
        catch(IOException|RuntimeException ex){if(!source.isClosed())OrbitClient.LOG.debug("Park: dropped local connection");}
    }
    private static String onClient(JsonObject data){
        if(server==null)return "{}";
        var mc=MinecraftClient.getInstance();
        if(catalog==null || world!=mc.world){
            var entries=VisualCatalog.forAssistant();
            catalog=new ParkCatalog(entries,entries::save);world=mc.world;
        }
        var result=catalog.reply(data,SkinDeep.available());
        result.addProperty("world",mc.world!=null);
        result.addProperty("fps",mc.getCurrentFps());
        return result.toString();
    }
    public static String button(){return System.nanoTime()<until?status:"Парк";}
    public static void open(){
        if(!opening.compareAndSet(false,true))return;
        status="Запуск";until=System.nanoTime()+2_000_000_000L;
        Thread.ofPlatform().daemon().name("FXK Park window").start(()->{
            try{launch();}
            catch(Exception ex){
                status="Ошибка";until=System.nanoTime()+4_000_000_000L;
                OrbitClient.LOG.warn("Park: companion did not start",ex);
                var mc=MinecraftClient.getInstance();
                String tip=mobile()?"Парк: откройте боковое меню игры в обновлённом FXK Launcher."
                        :"Парк: запустите FXKlauncher и выберите папку этой игры.";
                mc.execute(()->{if(mc.player!=null)mc.player.sendMessage(Text.literal(tip),false);});
            }finally{opening.set(false);}
        });
    }
    private static boolean mobile(){return System.getProperty("pojav.path.minecraft")!=null;}
    private static void launch()throws IOException{
        if(mobile()){
            // Only FXK Launcher's Android GLFW shim has this no-argument callback.
            // The WebView, history and language model all stay outside Minecraft's JVM.
            try{
                var bridge=Class.forName("org.lwjgl.glfw.CallbackBridge");
                if(!Boolean.TRUE.equals(bridge.getMethod("nativeOpenPark").invoke(null)))
                    throw new IOException("Android activity unavailable");
            }catch(ReflectiveOperationException|LinkageError e){throw new IOException("FXK Android bridge unavailable",e);}
            return;
        }
        String java=System.getProperty("os.name","").toLowerCase(Locale.ROOT).startsWith("windows")?"javaw.exe":"java";
        Path executable=Path.of(System.getProperty("java.home"),"bin",java);
        try(var asset=ParkBridge.class.getResourceAsStream("/META-INF/fxk/FXKlauncher.jar")){
            if(asset==null || !Files.isExecutable(executable))throw new IOException("Missing Java or FXKlauncher");
            var companion=Files.createTempFile("fxkpark-",".jar");
            Files.copy(asset,companion,StandardCopyOption.REPLACE_EXISTING);
            var process=new ProcessBuilder(executable.toString(),"-Xmx160m","-Duser.home="+System.getProperty("user.home"),"-jar",companion.toString(),"--agent","--game",GAME.toString())
                    .directory(GAME.toFile()).redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            process.onExit().thenRun(()->{try{Files.deleteIfExists(companion);}catch(IOException ignored){}});
            try{if(process.waitFor(1250,TimeUnit.MILLISECONDS) && process.exitValue()!=0)throw new IOException("Park failed to start");}
            catch(InterruptedException e){Thread.currentThread().interrupt();}
        }
    }
    public static void shutdown(){
        var current=server;server=null;invalidate();
        if(current==null)return;
        try{current.close();
            if(Files.isRegularFile(SESSION) && Files.size(SESSION)<128 && marker.equals(Files.readString(SESSION)))Files.deleteIfExists(SESSION);
        }catch(IOException ex){OrbitClient.LOG.debug("Park: session closed",ex);}
    }
}
