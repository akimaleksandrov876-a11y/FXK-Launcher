package com.fxk.orbit.ui;

import java.util.ArrayDeque;
import java.util.Arrays;

/** A drag is a single undo operation, even if the pointer skips cells between frames. */
final class PixelGrid {
    final int[] pixels=new int[256];
    private final ArrayDeque<int[]> undo=new ArrayDeque<>(),redo=new ArrayDeque<>();
    private int[] before;
    private int last=-1;

    void begin(){before=pixels.clone();last=-1;}
    void end(){
        if(before!=null && !Arrays.equals(before,pixels)) {
            redo.clear();undo.addLast(before);
            if(undo.size()>64)undo.removeFirst();
        }
        before=null;last=-1;
    }
    void undo(boolean forward){
        end();
        var source=forward?redo:undo;
        if(source.isEmpty())return;
        (forward?undo:redo).addLast(pixels.clone());
        System.arraycopy(source.removeLast(),0,pixels,0,256);
    }
    void line(int cell,int color,boolean mirror){
        if(cell<0 || cell>=256){last=-1;return;}
        if(last<0)last=cell;
        int x=last%16,y=last/16,dx=cell%16-x,dy=cell/16-y;
        int n=Math.max(1,Math.max(Math.abs(dx),Math.abs(dy)));
        for(int i=0;i<=n;i++){
            int u=x+Math.round(dx*(float)i/n),v=y+Math.round(dy*(float)i/n);
            pixels[v*16+u]=color;
            if(mirror)pixels[v*16+15-u]=color;
        }
        last=cell;
    }
    void fill(int cell,int color){
        int from=pixels[cell];if(from==color)return;
        var queue=new ArrayDeque<Integer>();queue.add(cell);
        while(!queue.isEmpty()) {
            int i=queue.removeFirst();if(pixels[i]!=from)continue;
            pixels[i]=color;
            if(i%16!=0)queue.add(i-1);if(i%16!=15)queue.add(i+1);
            if(i>=16)queue.add(i-16);if(i<240)queue.add(i+16);
        }
    }
}
