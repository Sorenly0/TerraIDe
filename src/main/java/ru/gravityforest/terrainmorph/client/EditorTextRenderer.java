package ru.gravityforest.terrainmorph.client;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
/** Shared native-height, pixel-width-aware editor labels. */
final class EditorTextRenderer {
    private EditorTextRenderer(){}
    static void drawReadableText(DrawContext context, net.minecraft.client.font.TextRenderer font,
                                  Text text, int x, int y, int color) {
        context.drawText(font,EditorFont.body(text),x,y,color,false);
    }
    static void drawReadableText(DrawContext context, net.minecraft.client.font.TextRenderer font,
                                  String text, int x, int y, int color) {
        context.drawText(font,EditorFont.body(text),x,y,color,false);
    }
    static void drawScaledReadableText(DrawContext context,TextRenderer textRenderer,String text,int x,int y,int color,float scale){
        // Density is controlled by layout spacing and clipping, not subpixel
        // scaling of individual glyphs. Fractional scales blur thin Cyrillic.
        context.drawText(textRenderer,EditorFont.body(text),x,y,color,false);
    }
    static void drawFittedReadableText(DrawContext context,TextRenderer textRenderer,String text,int x,int y,int maxWidth,int color,float maxScale){
        int w=Math.max(8,maxWidth);
        int natural=textRenderer.getWidth(EditorFont.body(text));
        if(natural<=w){
            drawReadableText(context,textRenderer,text,x,y,color);
            return;
        }
        float scaleX=w/(float)Math.max(1,natural);
        if(scaleX>=0.73f){
            // Compression is horizontal only: keep Minecraft's sharp nine-pixel glyph height.
            context.getMatrices().pushMatrix();
            context.getMatrices().translate(x,y);
            context.getMatrices().scale(scaleX,1.0f);
            context.drawText(textRenderer,EditorFont.body(text),0,0,color,false);
            context.getMatrices().popMatrix();
            return;
        }
        int ellipsis=textRenderer.getWidth(EditorFont.body("…"));
        String visible=textRenderer.trimToWidth(text,Math.max(1,w-ellipsis))+"…";
        drawReadableText(context,textRenderer,visible,x,y,color);
    }

}
