package ru.gravityforest.terrainmorph.client;
import java.util.*;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import ru.gravityforest.terrainmorph.core.*;
import static ru.gravityforest.terrainmorph.client.ToolCatalog.*;
import static ru.gravityforest.terrainmorph.client.EditorShortcuts.*;
import ru.gravityforest.terrainmorph.client.ToolCatalog.Tool;
import static ru.gravityforest.terrainmorph.client.EditorTextRenderer.*;
/** Draws only the visible catalog rows, using a single layout and result snapshot. */
final class BlockPickerRenderer {
    private static final int WHITE=EditorPalette.TEXT,MUTED=EditorPalette.MUTED,ACCENT=EditorPalette.ACCENT,
            PANEL=EditorPalette.PANEL,PANEL_ALT=EditorPalette.PANEL_ALT,BOOK_GOLD=EditorPalette.BORDER;
    static void draw(DrawContext context,TextRenderer textRenderer,int width,int height,EditorSettings settings,BlockPickerState picker,String query,String toolName,java.util.function.Function<String,ItemStack> itemIcon) {
        var layout=picker.layout(width,height);
        int x=layout.x(),y=layout.y(),w=layout.width(),h=layout.height();
        context.fill(0,0,width,height,0xC600090B);
        context.fill(x,y,x+w,y+h,PANEL);
        context.fill(x,y,x+w,y+3,ACCENT);
        boolean sourceSide="source".equals(picker.mode);
        Set<String> chosen=sourceSide?settings.sourceBlocks:settings.targetBlocks;
        drawReadableText(context,textRenderer,"paint".equals(picker.mode)?"ВЫБОР БЛОКА ДЛЯ КИСТИ":"gradient".equals(picker.mode)?"ДОБАВИТЬ БЛОК В ГРАДИЕНТ":sourceSide?"МАСКА ПО БЛОКУ":"МАТЕРИАЛЫ: "+toolName,x+12,y+13,WHITE);
        drawReadableText(context,textRenderer,"×",x+w-27,y+12,ACCENT);
        int optionWidth=(w-34)/3;
        String[] captions={sourceSide?"Все ист.":"Семейство","Все","Очистить"};
        if("paint".equals(picker.mode)||"gradient".equals(picker.mode))drawReadableText(context,textRenderer,"Только полные блоки · поиск и прокрутка",x+12,y+78,MUTED);
        else if(sourceSide) {
            int half=(w-28)/2;
            context.fill(x+12,y+71,x+12+half,y+93,PANEL_ALT);
            context.fill(x+16+half,y+71,x+16+half*2,y+93,PANEL_ALT);
            drawScaledReadableText(context,textRenderer,(settings.sourceMask.equals(SourceBlockMask.ONLY)?"● ":"")+"Только на них",x+16,y+77,ACCENT,0.80f);
            drawScaledReadableText(context,textRenderer,(settings.sourceMask.equals(SourceBlockMask.EXCLUDE)?"● ":"")+"Не трогать",x+20+half,y+77,ACCENT,0.80f);
            context.fill(x+12,y+101,x+w-12,y+123,PANEL_ALT);
            drawReadableText(context,textRenderer,"Очистить список блоков",x+18,y+107,WHITE);
        } else for(int i=0;i<3;i++) {
            int bx=x+12+i*(optionWidth+4);
            context.fill(bx,y+71,bx+optionWidth,y+93,PANEL_ALT);
            String caption=captions[i];
            int textX=bx+Math.max(3,(optionWidth-textRenderer.getWidth(caption))/2);
            drawReadableText(context,textRenderer,caption,textX,y+77,WHITE);
        }
        if(picker.groupMode()) {
            int groupW=(w-28)/2;
            context.fill(x+12,y+101,x+w-12,y+123,PANEL_ALT);
            drawReadableText(context,textRenderer,"‹",x+18,y+107,ACCENT);
            drawReadableText(context,textRenderer,"›",x+w-30,y+107,ACCENT);
            String groupLabel=MaskBlockCategories.label(picker.category);
            drawReadableText(context,textRenderer,groupLabel,
                    x+Math.max(40,(w-textRenderer.getWidth(groupLabel))/2),y+107,WHITE);
            context.fill(x+12,y+128,x+12+groupW,y+150,PANEL_ALT);
            context.fill(x+16+groupW,y+128,x+16+groupW*2,y+150,PANEL_ALT);
            drawReadableText(context,textRenderer,"+ Вся категория",x+18,y+134,ACCENT);
            drawReadableText(context,textRenderer,"− Вся категория",x+22+groupW,y+134,WHITE);
        }
        int cols=layout.columns(),cellW=layout.cellWidth();
        List<String> entries=picker.entries(query,settings.showGlazed);
        var metrics=layout.metrics(entries.size(),picker.scroll);
        picker.scroll=Math.clamp(picker.scroll,0,metrics.maxScroll());
        int first=picker.scroll*cols;
        for(int index=first;index<Math.min(entries.size(),first+layout.rows()*cols);index++){
            int k=index-first,bx=x+12+(k%cols)*cellW,by=y+layout.listTop()+(k/cols)*49;
            String id=entries.get(index);
            context.fill(bx,by,bx+cellW-4,by+46,("paint".equals(picker.mode)?settings.paintBlock.equals(id):"gradient".equals(picker.mode)?settings.gradientStops.contains(id):chosen.contains(id))?EditorPalette.ACTIVE:PANEL_ALT);
            context.drawItem(itemIcon.apply(id),bx+5,by+5);
            if("paint".equals(picker.mode)?settings.paintBlock.equals(id):"gradient".equals(picker.mode)?settings.gradientStops.contains(id):chosen.contains(id))drawReadableText(context,textRenderer,"✓",bx+cellW-17,by+5,ACCENT);
            String label=picker.catalog.label(id,settings.showGlazed);
            int maxText=cellW-10;
            if(textRenderer.getWidth(label)>maxText)label=textRenderer.trimToWidth(label,Math.max(2,maxText-textRenderer.getWidth("…")))+"…";
            drawReadableText(context,textRenderer,label,bx+5,by+29,WHITE);
        }
        var bar=layout.metrics(entries.size(),picker.scroll);
        int tx=layout.trackX(),ty=layout.trackY();
        context.fill(tx,ty,tx+8,ty+bar.trackHeight(),EditorPalette.RAISED);
        int thumbY=ty+bar.thumbTop();
        context.fill(tx,thumbY,tx+8,thumbY+bar.thumbHeight(),bar.maxScroll()>0?ACCENT:MUTED);
        String range=entries.isEmpty()?"0 / 0":
                (first+1)+"–"+Math.min(entries.size(),first+layout.rows()*cols)+" / "+entries.size();
        if("paint".equals(picker.mode)) {
            drawScaledReadableText(context,textRenderer,range,x+12,y+h-23,MUTED,0.88f);
            context.fill(x+w-161,y+h-32,x+w-12,y+h-9,PANEL_ALT);
            context.fill(x+w-161,y+h-32,x+w-12,y+h-31,BOOK_GOLD);
            drawScaledReadableText(context,textRenderer,"Очистить недавние",x+w-153,y+h-25,WHITE,0.88f);
        }
        if(!"paint".equals(picker.mode)) {
            String footer="gradient".equals(picker.mode)?"В градиенте: "+settings.gradientStops.size()+" блока(ов)":
                    "Выбрано: "+chosen.size()+"/128 · "+(picker.scroll+1)+"/"+(metrics.maxScroll()+1);
            if(picker.groupMode() && !picker.notice.isBlank())footer=picker.notice+" · "+chosen.size()+"/128";
            drawReadableText(context,textRenderer,footer,x+12,y+h-20,MUTED);
            int rangeW=textRenderer.getWidth(range);
            if(rangeW+textRenderer.getWidth(footer)+34<w)
                drawReadableText(context,textRenderer,range,x+w-12-rangeW,y+h-20,MUTED);
        }
    }


}
