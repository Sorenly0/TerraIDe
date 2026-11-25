package ru.gravityforest.terrainmorph.client;

import java.awt.image.BufferedImage;

public final class TextureVariation {
    private TextureVariation() { }
    public static double variation(BufferedImage image) {
        if(image==null)return 0;
        int h=image.getHeight();
        if(h>image.getWidth() && h%image.getWidth()==0)h=image.getWidth();
        double sum=0,sumSq=0,total=0;
        for(int y=0;y<h;y++)for(int x=0;x<image.getWidth();x++) {
            int pixel=image.getRGB(x,y),a=pixel>>>24;
            if(a<32)continue;
            double l=(0.2126*((pixel>>>16)&255)+0.7152*((pixel>>>8)&255)+0.0722*(pixel&255))/255.0;
            double w=a/255.0;
            sum+=l*w;sumSq+=l*l*w;total+=w;
        }
        if(total==0)return 0;
        return Math.clamp(Math.sqrt(Math.max(0,sumSq/total-Math.pow(sum/total,2)))*2,0,1);
    }
}
