package com.fxk.orbit.voxel;

import com.fxk.orbit.OrbitClient;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.DyedColorComponent;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import org.joml.Vector3f;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/** Samples the local skin and resources once per transformation. No network lookups or GL readback. */
final class VoxelModel {
    record Pixel(float x,float y,float z,int color,int part) {}
    private final List<Pixel> cells=new ArrayList<>(1728);
    private static final int MAX=4096;
    private static final EquipmentSlot[] SLOTS={EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET};
    private final Sheet[] armor=new Sheet[4];
    private final int[] tints=new int[4];
    private final boolean[] shine=new boolean[4];
    private Sheet skin;

    private record Sheet(int w,int h,int[] pixels) {
        private static Sheet copy(NativeImage image){return new Sheet(image.getWidth(),image.getHeight(),image.copyPixelsArgb());}
        static Sheet read(Identifier id,boolean dynamic){
            var mc=MinecraftClient.getInstance();
            if(dynamic && mc.getTextureManager().getTexture(id) instanceof NativeImageBackedTexture texture && texture.getImage()!=null)
                return copy(texture.getImage());
            try(var stream=mc.getResourceManager().open(id);var image=NativeImage.read(stream)){
                return copy(image);
            }catch(IOException | RuntimeException ex){return null;}
        }
        int at(float u,float v){
            return pixels[Math.clamp((int)(v*h),0,h-1)*w+Math.clamp((int)(u*w),0,w-1)];
        }
    }

    static int gear(ClientPlayerEntity p){
        int h=1;
        for(var slot:SLOTS)h=h*31+net.minecraft.item.ItemStack.hashCode(p.getEquippedStack(slot));
        return h;
    }

    static Pixel[] body(ClientPlayerEntity p){
        var m=new VoxelModel();
        var textures=p.getSkinTextures();
        m.skin=Sheet.read(textures.texture(),true);
        if(m.skin==null)m.skin=Sheet.read(DefaultSkinHelper.getSkinTextures(p.getUuid()).texture(),false);
        if(m.skin==null)throw new IllegalStateException("Player skin unavailable");
        for(int i=0;i<SLOTS.length;i++){
            var item=p.getEquippedStack(SLOTS[i]);var equip=item.get(DataComponentTypes.EQUIPPABLE);
            if(equip==null || equip.assetId().isEmpty())continue;
            var id=equip.assetId().get().getValue();
            String dir=i==2?"humanoid_leggings":"humanoid";
            m.armor[i]=Sheet.read(id.withPath("textures/entity/equipment/"+dir+"/"+id.getPath()+".png"),false);
            m.tints[i]=DyedColorComponent.getColor(item,id.getPath().equals("leather")?0xa06540:0xffffff);
            m.shine[i]=item.hasGlint();
        }
        int arm=textures.model()==SkinTextures.Model.SLIM?3:4;
        m.part(0,0,24,8,8,8,0,0,32,0);
        m.part(1,0,12,8,12,4,16,16,16,32);
        m.part(2,-4-arm/2f,12,arm,12,4,40,16,40,32);
        m.part(3, 4+arm/2f,12,arm,12,4,32,48,48,48);
        m.part(4,-2,0,4,12,4,0,16,0,32);
        m.part(5, 2,0,4,12,4,16,48,0,48);
        return m.finish();
    }

    private static int multiply(int rgb,int tint){
        return (rgb&0xff000000)|((rgb>>16&255)*(tint>>16&255)/255<<16)
                |((rgb>>8&255)*(tint>>8&255)/255<<8)|(rgb&255)*(tint&255)/255;
    }

    private void part(int part,float cx,int bottom,int w,int h,int depth,int u,int v,int outerU,int outerV){
        for(int face=0;face<6;face++){
            int sx=face==1 || face==3?depth:w,sy=face<4?h:depth;
            int du=switch(face){case 1->depth+w;case 2->2*depth+w;case 3->0;case 5->depth+w;default->depth;};
            for(int j=0;j<sy;j++)for(int i=0;i<sx;i++){
                float a=(i+0.5f)-sx/2f,b=(j+0.5f)-sy/2f;
                float x=switch(face){case 1->(w-1)*0.5f;case 3->(1-w)*0.5f;case 2->-a;default->a;};
                float z=switch(face){case 0->(depth-1)*0.5f;case 1->-a;case 2->(1-depth)*0.5f;case 3->a;default->b;};
                float y=face==4?h-0.5f:face==5?0.5f:h-j-0.5f;
                int s=du+i,t=(face<4?depth:0)+j;
                int color=skin.at((u+s+0.5f)/64,(v+t+0.5f)/64);
                int layer=skin.at((outerU+s+0.5f)/64,(outerV+t+0.5f)/64);
                if((layer>>>24)>100)color=layer;
                int slot=part==0?0:part<4?1:y<5 && armor[3]!=null?3:2;
                boolean glint=false;
                if(armor[slot]!=null){
                    int au=part==0 || part>=4?0:part==1?16:40,av=part==0?0:16;
                    int gear=armor[slot].at((au+s+0.5f)/64,(av+t+0.5f)/32);
                    if((gear>>>24)>100){color=multiply(gear,tints[slot]);glint=shine[slot];x*=1.08f;z*=1.14f;}
                }
                if((color>>>24)>32)cells.add(new Pixel((cx+x)*0.0586f,(bottom+y)*0.0586f,z*0.0586f,color|0xff000000,part|(glint?8:0)));
            }
        }
    }

    private Pixel[] finish(){return cells.toArray(Pixel[]::new);}

    /** Sample the baked faces, including tinted blocks and non-cubic shapes. */
    static Pixel[] block(ClientPlayerEntity p,BlockState state){
        var mc=MinecraftClient.getInstance();var model=mc.getBlockRenderManager().getModel(state);
        var sheets=new HashMap<Identifier,Sheet>();var sampler=new Sampler();
        for(int f=0;f<7;f++)for(var quad:model.getQuads(state,f==6?null:Direction.values()[f],Random.create(7))){
            var sprite=quad.getSprite();var id=sprite.getContents().getId();
            sampler.sheet=sheets.computeIfAbsent(id,s->Sheet.read(s.withPath("textures/"+s.getPath()+".png"),false));
            if(sampler.sheet==null)continue;
            sampler.tint=quad.hasTint()?mc.getBlockColors().getColor(state,p.getWorld(),p.getBlockPos(),quad.getTintIndex()):0xffffff;
            var data=quad.getVertexData();int stride=data.length/4;
            if(stride<6)continue;
            for(int i=0;i<4;i++){
                int k=i*stride;
                sampler.vertex(Float.intBitsToFloat(data[k])-0.5f,Float.intBitsToFloat(data[k+1]),Float.intBitsToFloat(data[k+2])-0.5f);
                sampler.texture((Float.intBitsToFloat(data[k+4])-sprite.getMinU())/(sprite.getMaxU()-sprite.getMinU()),
                        (Float.intBitsToFloat(data[k+5])-sprite.getMinV())/(sprite.getMaxV()-sprite.getMinV()));
                var dir=quad.getFace();sampler.normal(dir.getOffsetX(),dir.getOffsetY(),dir.getOffsetZ());
            }
        }
        return sampler.result.finish();
    }

    /** Take a snapshot of the selected living model without spawning or changing any entity. */
    @SuppressWarnings({"rawtypes","unchecked"})
    static Pixel[] mob(MobEntity mob){
        var mc=MinecraftClient.getInstance();
        if(!(mc.getEntityRenderDispatcher().getRenderer(mob) instanceof LivingEntityRenderer renderer))return new Pixel[0];
        var sampler=new Sampler();
        try{
            var state=(LivingEntityRenderState)renderer.getAndUpdateRenderState(mob,1f);
            sampler.sheet=Sheet.read(renderer.getTexture(state),true);
            if(sampler.sheet==null)return new Pixel[0];
            var model=renderer.getModel();model.setAngles(state);
            var matrices=new MatrixStack();
            matrices.scale(state.baseScale,state.baseScale,state.baseScale);
            matrices.translate(0,1.501f,0);matrices.scale(1,-1,-1);
            model.render(matrices,sampler,0xf000f0,0);
        }catch(RuntimeException | LinkageError ex){
            OrbitClient.LOG.warn("Orbit: unsupported model {}",mob.getType(),ex);return new Pixel[0];
        }
        return sampler.result.finish();
    }

    private static final class Sampler implements VertexConsumer {
        final VoxelModel result=new VoxelModel();
        final Vector3f[] pos={new Vector3f(),new Vector3f(),new Vector3f(),new Vector3f()};
        final float[] u=new float[4],v=new float[4];
        private int index,tint=0xffffff;
        private Sheet sheet;
        @Override public VertexConsumer vertex(float x,float y,float z){pos[index].set(x,y,z);return this;}
        @Override public VertexConsumer color(int r,int g,int b,int a){return this;}
        @Override public VertexConsumer texture(float x,float y){u[index]=x;v[index]=y;return this;}
        @Override public VertexConsumer overlay(int u,int v){return this;}
        @Override public VertexConsumer light(int u,int v){return this;}
        @Override public VertexConsumer normal(float nx,float ny,float nz){
            if(++index!=4)return this;
            index=0;
            int w=Math.clamp(Math.round(pos[0].distance(pos[1])*16),1,48);
            int h=Math.clamp(Math.round(pos[0].distance(pos[3])*16),1,48);
            for(int j=0;j<h && result.cells.size()<MAX;j++)for(int i=0;i<w && result.cells.size()<MAX;i++){
                float x=(i+0.5f)/w,y=(j+0.5f)/h;
                int rgba=sheet.at(sample(u,x,y),sample(v,x,y));if((rgba>>>24)<64)continue;
                var a=pos[0];var b=pos[1];var d=pos[3];
                result.cells.add(new Pixel(a.x+(b.x-a.x)*x+(d.x-a.x)*y-nx/32,
                        a.y+(b.y-a.y)*x+(d.y-a.y)*y-ny/32,a.z+(b.z-a.z)*x+(d.z-a.z)*y-nz/32,
                        multiply(rgba,tint)|0xff000000,0));
            }
            return this;
        }
        private static float sample(float[] a,float x,float y){return a[0]+(a[1]-a[0])*x+(a[3]-a[0])*y;}
    }
}
